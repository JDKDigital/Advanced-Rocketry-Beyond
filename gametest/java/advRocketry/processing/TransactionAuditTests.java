package advRocketry.processing;

import advRocketry.TestMultiblocks;
import advRocketry.testing.GameTest;
import advRocketry.testing.GameTestHolder;
import advRocketry.util.TagIo;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.ServerLevelData;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.fluids.FluidStack;

@GameTestHolder("transaction_audit")
public final class TransactionAuditTests {
    private static final BlockPos ANCHOR = new BlockPos(8, 6, 8);

    private static ProcessingBlockEntity build(GameTestHelper helper, String id, Direction facing) {
        var level = helper.getLevel();
        BlockPos anchor = helper.absolutePos(ANCHOR);
        level.setBlock(
                anchor,
                ProcessingRegistry.MACHINE_BLOCKS
                        .get(MachineType.byId(id))
                        .get()
                        .defaultBlockState()
                        .setValue(BlockStateProperties.HORIZONTAL_FACING, facing),
                2);
        var machine = (ProcessingBlockEntity) level.getBlockEntity(anchor);
        TestMultiblocks.build(level, id, anchor, facing);
        helper.assertTrue(machine.scanStructure(), id + " did not form facing " + facing);
        return machine;
    }

    private static CompoundTag saved(ProcessingBlockEntity machine) {
        return machine.saveWithFullMetadata(machine.getLevel().registryAccess());
    }

    private static void steps(ProcessingBlockEntity machine, int count) {
        for (int i = 0; i < count; i++) machine.tick();
    }

    private static int items(PortBlockEntity port) {
        int n = 0;
        for (int i = 0; i < port.inventory.getSlots(); i++)
            n += port.inventory.getStackInSlot(i).getCount();
        return n;
    }

    private static void power(ProcessingBlockEntity machine, int amount) {
        for (var port : machine.getEnergyInputTiles()) port.energyStorage.setEnergy(amount);
    }

    private static ProcessingBlockEntity reload(GameTestHelper h, ProcessingBlockEntity machine) {
        var tag = saved(machine);
        var pos = machine.getBlockPos();
        var state = h.getLevel().getBlockState(pos);
        h.getLevel().removeBlock(pos, false);
        h.getLevel().setBlock(pos, state, 2);
        var next = (ProcessingBlockEntity) h.getLevel().getBlockEntity(pos);
        TagIo.load(next, tag, h.getLevel().registryAccess());
        h.assertTrue(next.scanStructure(), "Reload did not reform");
        return next;
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void itemTransactionPausesReloadsAndCommitsOnce(GameTestHelper h) {
        var level = h.getLevel();
        ((ServerLevelData) level.getLevelData()).setGameTime((level.getGameTime() / 20 + 1) * 20);
        var m = build(h, "lathe", Direction.NORTH);
        var in = m.getItemInTiles().getFirst();
        var out = m.getItemOutTiles().getFirst();
        in.inventory.setStackInSlot(0, new ItemStack(Items.IRON_INGOT));
        power(m, 100000);
        m.tick();
        h.assertTrue(m.progressTicks() == 1 && items(in) == 1 && items(out) == 0, "Inputs consumed before completion");
        var roll = saved(m).getCompoundOrEmpty("processing_outputs").copy();
        int duration = m.durationTicks();
        for (int i = 0; i < 4; i++) out.inventory.setStackInSlot(i, new ItemStack(Items.COBBLESTONE, 64));
        long energy = m.getTotalEnergyStored(m.getEnergyInputTiles());
        steps(m, 10);
        h.assertTrue(
                m.progressTicks() == 1 && items(in) == 1 && m.getTotalEnergyStored(m.getEnergyInputTiles()) == energy,
                "Full slots consumed inputs/energy or advanced");
        for (int i = 0; i < 4; i++) out.inventory.setStackInSlot(i, ItemStack.EMPTY);
        power(m, 0);
        steps(m, 10);
        h.assertTrue(m.progressTicks() == 1 && items(in) == 1, "Power loss changed transaction");
        m = reload(h, m);
        h.assertTrue(
                m.progressTicks() == 1 && roll.equals(saved(m).getCompoundOrEmpty("processing_outputs")),
                "Reload lost progress/output");
        var controller = m.getBlockPos();
        var part = m.structure().cells().stream()
                .filter(c -> !c.pos().equals(controller)
                        && !(level.getBlockEntity(c.pos()) instanceof PortBlockEntity)
                        && !level.getBlockState(c.pos()).isAir())
                .findFirst()
                .orElseThrow()
                .pos();
        var state = level.getBlockState(part);
        level.setBlock(part, Blocks.AIR.defaultBlockState(), 3);
        power(m, 100000);
        steps(m, 10);
        h.assertTrue(
                !m.getBlockState().getValue(ProcessingBlock.FORMED) && m.progressTicks() == 1 && items(in) == 1,
                "Broken multiblock lost inputs/progress");
        level.setBlock(part, state, 2);
        h.assertTrue(m.scanStructure(), "Repaired machine did not form");
        power(m, 100000);
        steps(m, duration - 2);
        h.assertTrue(items(in) == 1 && items(out) == 0, "Inputs consumed early near completion");
        m.tick();
        h.assertTrue(items(in) == 0 && items(out) == 2, "Completion did not consume once and produce two rods");
        steps(m, duration + 20);
        h.assertTrue(items(out) == 2, "Finished transaction duplicated output");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void fluidTransactionReservesBothTanks(GameTestHelper h) {
        var level = h.getLevel();
        ((ServerLevelData) level.getLevelData()).setGameTime((level.getGameTime() / 20 + 1) * 20);
        var m = build(h, "electrolyzer", Direction.SOUTH);
        var in = m.getFluidInTiles().getFirst();
        var outs = m.getFluidOutTiles();
        in.myTank.setFluid(new FluidStack(Fluids.WATER, 10));
        power(m, 100000);
        m.tick();
        int duration = m.durationTicks();
        for (var out : outs) out.myTank.setFluid(new FluidStack(Fluids.LAVA, 16000));
        long energy = m.getTotalEnergyStored(m.getEnergyInputTiles());
        steps(m, 10);
        h.assertTrue(
                m.progressTicks() == 1
                        && in.myTank.getFluidAmount() == 10
                        && m.getTotalEnergyStored(m.getEnergyInputTiles()) == energy,
                "Full tanks changed transaction");
        outs.getFirst().myTank.setFluid(FluidStack.EMPTY);
        steps(m, 10);
        h.assertTrue(
                m.progressTicks() == 1 && outs.getFirst().myTank.isEmpty(),
                "One free tank allowed partial fluid output");
        m = reload(h, m);
        for (var out : outs) out.myTank.setFluid(FluidStack.EMPTY);
        power(m, 100000);
        steps(m, duration - 2);
        h.assertTrue(in.myTank.getFluidAmount() == 10, "Fluid consumed early");
        m.tick();
        h.assertTrue(
                in.myTank.isEmpty() && outs.stream().allMatch(p -> p.myTank.getFluidAmount() == 100),
                "Fluid completion lost inputs/outputs");
        h.assertTrue(
                !FluidStack.isSameFluidSameComponents(
                        outs.get(0).myTank.getFluid(), outs.get(1).myTank.getFluid()),
                "Gases mixed");
        steps(m, duration + 20);
        h.assertTrue(outs.stream().allMatch(p -> p.myTank.getFluidAmount() == 100), "Fluid output duplicated");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void chanceRollSurvivesPowerReloadAndReforming(GameTestHelper h) {
        var level = h.getLevel();
        ((ServerLevelData) level.getLevelData()).setGameTime((level.getGameTime() / 20 + 1) * 20);
        var m = build(h, "centrifuge", Direction.EAST);
        var in = m.getFluidInTiles().getFirst();
        var out = m.getItemOutTiles().getFirst();
        in.myTank.setFluid(new FluidStack(
                ProcessingFluids.DEFINITIONS.get("enriched_lava").source.get(), 1000));
        power(m, 100000);
        m.tick();
        var rolled = saved(m).getCompoundOrEmpty("processing_outputs").copy();
        h.assertTrue(!rolled.isEmpty(), "Chance job never selected");
        int duration = m.durationTicks();
        for (int cycle = 0; cycle < 5; cycle++) {
            power(m, 0);
            steps(m, 10);
            m = reload(h, m);
            m.unform();
            h.assertTrue(m.scanStructure(), "Chance machine failed reform");
            for (int slot = 0; slot < 4; slot++)
                out.inventory.setStackInSlot(slot, new ItemStack(Items.COBBLESTONE, 64));
            power(m, 100000);
            steps(m, 10);
            h.assertTrue(
                    rolled.equals(saved(m).getCompoundOrEmpty("processing_outputs"))
                            && m.progressTicks() == 1
                            && in.myTank.getFluidAmount() == 1000,
                    "Restart rerolled outputs or consumed inputs");
            for (int slot = 0; slot < 4; slot++) out.inventory.setStackInSlot(slot, ItemStack.EMPTY);
        }
        var withdrawn = in.myTank.getFluid().copy();
        in.myTank.setFluid(FluidStack.EMPTY);
        steps(m, 10);
        h.assertTrue(
                m.progressTicks() == 1 && rolled.equals(saved(m).getCompoundOrEmpty("processing_outputs")),
                "Temporary input removal discarded the selected chance roll");
        in.myTank.setFluid(withdrawn);
        var expected = ProcessingRecipe.Rolled.CODEC
                .parse(level.registryAccess().createSerializationContext(NbtOps.INSTANCE), rolled)
                .getOrThrow();
        steps(m, duration - 1);
        h.assertTrue(in.myTank.isEmpty(), "Centrifuge did not finish");
        for (var stack : expected.items()) {
            int want = expected.items().stream()
                    .filter(s -> ItemStack.isSameItemSameComponents(s, stack))
                    .mapToInt(ItemStack::getCount)
                    .sum();
            int got = 0;
            for (int slot = 0; slot < 4; slot++)
                if (ItemStack.isSameItemSameComponents(stack, out.inventory.getStackInSlot(slot)))
                    got += out.inventory.getStackInSlot(slot).getCount();
            h.assertTrue(want == got, "Centrifuge result differs from persisted roll");
        }
        h.assertTrue(
                items(out)
                        == expected.items().stream()
                                .mapToInt(ItemStack::getCount)
                                .sum(),
                "Centrifuge output duplicated");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void catalystsSurviveExactlyOneCompletion(GameTestHelper h) {
        var level = h.getLevel();
        ((ServerLevelData) level.getLevelData()).setGameTime((level.getGameTime() / 20 + 1) * 20);
        var m = build(h, "precision_laser_etcher", Direction.NORTH);
        var in = m.getItemInTiles().getFirst();
        var out = m.getItemOutTiles().getFirst();
        in.inventory.setStackInSlot(
                0, new ItemStack(ProcessingRegistry.PART_ITEMS.get("basic_lens").get()));
        in.inventory.setStackInSlot(
                1, new ItemStack(ProcessingRegistry.PART_ITEMS.get("gold_plate").get()));
        in.inventory.setStackInSlot(2, new ItemStack(Items.REDSTONE));
        in.inventory.setStackInSlot(
                3,
                new ItemStack(ProcessingRegistry.PART_ITEMS.get("silicon_wafer").get(), 4));
        power(m, 100000);
        m.tick();
        int duration = m.durationTicks();
        for (int i = 0; i < duration - 2; i++) {
            power(m, 100000);
            m.tick();
        }
        h.assertTrue(items(in) == 7 && items(out) == 0, "Etcher consumed materials early");
        m = reload(h, m);
        m.tick();
        h.assertTrue(
                items(in) == 1
                        && in.inventory
                                .getStackInSlot(0)
                                .is(ProcessingRegistry.PART_ITEMS
                                        .get("basic_lens")
                                        .get())
                        && items(out) == 2,
                "Etcher consumed catalyst or mishandled consumables");
        steps(m, duration + 20);
        h.assertTrue(
                items(in) == 1 && items(out) == 2, "Etcher duplicated outputs or consumed catalyst after completion");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void overlappingCatalystIsReservedDuringConsumption(GameTestHelper h) {
        var level = h.getLevel();
        ((ServerLevelData) level.getLevelData()).setGameTime((level.getGameTime() / 20 + 1) * 20);
        var m = build(h, "lathe", Direction.NORTH);
        var in = m.getItemInTiles().getFirst();
        var out = m.getItemOutTiles().getFirst();
        in.inventory.setStackInSlot(0, new ItemStack(Items.IRON_INGOT));
        in.inventory.setStackInSlot(1, new ItemStack(Items.GOLD_INGOT));
        var recipe = new ProcessingRecipe(
                MachineType.LATHE,
                10,
                1,
                List.of(new SizedIngredient(Ingredient.of(Items.IRON_INGOT, Items.GOLD_INGOT), 1)),
                List.of(new SizedIngredient(Ingredient.of(Items.IRON_INGOT), 1)),
                List.of(),
                List.of(ProcessingOutput.of(Items.DIAMOND, 1)),
                List.of(),
                List.of(),
                0);
        var tag = saved(m);
        var ops = level.registryAccess().createSerializationContext(NbtOps.INSTANCE);
        tag.put(
                "dynamic_processing_recipe",
                ProcessingRecipe.CODEC.encodeStart(ops, recipe).getOrThrow());
        tag.put(
                "processing_outputs",
                ProcessingRecipe.Rolled.CODEC
                        .encodeStart(ops, recipe.roll(RandomSource.create(1)))
                        .getOrThrow());
        TagIo.load(m, tag, level.registryAccess());
        power(m, 100000);
        steps(m, 10);
        h.assertTrue(
                in.inventory.getStackInSlot(0).is(Items.IRON_INGOT)
                        && in.inventory.getStackInSlot(1).isEmpty()
                        && items(out) == 1,
                "Consumable matching ate the reserved catalyst");
        h.succeed();
    }
}
