package advRocketry.processing;

import advRocketry.TestMultiblocks;
import advRocketry.testing.GameTest;
import advRocketry.testing.GameTestHolder;
import advRocketry.testing.TestMachines;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

@GameTestHolder("adv_rocketry")
public final class ProcessingTests {

    private static final BlockPos ANCHOR = new BlockPos(8, 6, 8);

    @GameTest(template = "empty")
    public static void processingRecipesResolve(GameTestHelper helper) {
        var recipes = ProcessingRecipes.all(helper.getLevel(), ProcessingRegistry.RECIPE_TYPE.get());
        helper.assertTrue(!recipes.isEmpty(), "Processing recipes did not load");
        for (var holder : recipes) {
            var recipe = holder.value();
            for (var ingredient : recipe.requiredItems())
                helper.assertTrue(
                        !ProcessingRecipes.stacks(ingredient).isEmpty()
                                && ProcessingRecipes.stacks(ingredient).stream().noneMatch(ItemStack::isEmpty),
                        "Unresolved item input in " + holder.id());
            for (var ingredient : recipe.fluidInputs())
                helper.assertTrue(
                        !ingredient.ingredient().fluids().isEmpty(), "Unresolved fluid input in " + holder.id());
            for (var result : recipe.outputs())
                helper.assertTrue(result.resolvable(), "Unregistered output in " + holder.id());
            for (var result : recipe.fluidOutputs())
                helper.assertTrue(!result.isEmpty(), "Unregistered fluid output in " + holder.id());
            for (var result : recipe.weightedOutputs())
                helper.assertTrue(
                        result.output().tag().isPresent() || result.output().resolvable(),
                        "Unregistered weighted output in " + holder.id());
        }
        helper.succeed();
    }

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

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void structuresRotateAndDisassemble(GameTestHelper helper) {
        for (String id : MachineType.MULTIBLOCKS.stream().map(MachineType::id).toList())
            for (Direction facing : Direction.Plane.HORIZONTAL) {
                var machine = build(helper, id, facing);
                for (var cell : machine.structure().cells()) helper.getLevel().removeBlock(cell.pos(), false);
                helper.assertTrue(
                        helper.getLevel().getBlockEntity(helper.absolutePos(ANCHOR)) == null,
                        "Removed controller was restored");
            }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void latheConsumesInputAndEnergy(GameTestHelper helper) {
        var machine = build(helper, "lathe", Direction.NORTH);
        var input = machine.getItemInTiles().getFirst();
        var output = machine.getItemOutTiles().getFirst();
        var power = machine.getEnergyInputTiles().getFirst();
        input.inventory.setStackInSlot(0, new ItemStack(Items.IRON_INGOT));
        power.energyStorage.receiveEnergy(10000, false);
        helper.succeedWhen(() -> {
            helper.assertTrue(output.inventory.getStackInSlot(0).getCount() == 2, "No rods yet");
            helper.assertTrue(
                    output.inventory
                            .getStackInSlot(0)
                            .is(ProcessingRegistry.PART_ITEMS.get("iron_rod").get()),
                    "Wrong result");
            helper.assertTrue(input.inventory.getStackInSlot(0).isEmpty(), "Input not consumed");
            helper.assertTrue(power.energyStorage.getEnergyStored() == 4000, "Wrong energy consumption");
        });
    }

    @GameTest(template = "empty")
    public static void recipesNameTheirMachine(GameTestHelper helper) {
        for (String id : new String[] {"lathe", "plate_press", "machine_type_test:star_forge"}) {
            var machine = MachineType.ID_CODEC
                    .parse(JsonOps.INSTANCE, new JsonPrimitive(id))
                    .getOrThrow();
            helper.assertTrue(machine.toString().equals(id.contains(":") ? id : "adv_rocketry:" + id), "Misread " + id);
            var written =
                    MachineType.ID_CODEC.encodeStart(JsonOps.INSTANCE, machine).getOrThrow();
            helper.assertTrue(written.getAsString().equals(id), id + " was written as " + written);
        }
        for (String id : new String[] {"star_forge", "minecraft:stone", "not an id"})
            helper.assertTrue(MachineType.parse(id).isError(), id + " is not a machine");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void machineFromAnotherModRunsAndReloads(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos anchor = helper.absolutePos(ANCHOR);
        var block = BuiltInRegistries.BLOCK.getValue(TestMachines.STAR_FORGE);
        level.setBlock(anchor, block.defaultBlockState(), 2);
        var machine = helper.<ProcessingBlockEntity>getBlockEntity(ANCHOR, ProcessingBlockEntity.class);
        for (var cell : machine.structure().cells())
            if (!cell.pos().equals(anchor))
                level.setBlock(cell.pos(), cell.key().blocks().getFirst().defaultBlockState(), 2);
        helper.assertTrue(machine.scanStructure(), "Did not form");
        var casing = level.getBlockState(machine.structure().first('S'));
        helper.assertTrue(!casing.getValue(MachinePartBlock.ASSEMBLED), "Casing is hidden without a renderer");

        var input = machine.getItemInTiles().getFirst();
        var fluid = machine.getFluidInTiles().getFirst();
        var output = machine.getItemOutTiles().getFirst();
        var power = machine.getEnergyInputTiles().getFirst();
        input.inventory.setStackInSlot(0, new ItemStack(Items.DIAMOND, 2));
        fluid.myTank.fill(new FluidStack(Fluids.WATER, 1000), IFluidHandler.FluidAction.EXECUTE);
        power.energyStorage.receiveEnergy(1000, false);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(machine.progressTicks() > 5, "Did not start"))
                .thenExecute(() -> {
                    int progress = machine.progressTicks();
                    var saved = machine.saveWithFullMetadata(level.registryAccess());
                    level.removeBlockEntity(anchor);
                    var loaded =
                            BlockEntity.loadStatic(anchor, level.getBlockState(anchor), saved, level.registryAccess());
                    helper.assertTrue(loaded instanceof ProcessingBlockEntity, "Did not load");
                    level.setBlockEntity(loaded);
                    var reloaded = helper.<ProcessingBlockEntity>getBlockEntity(ANCHOR, ProcessingBlockEntity.class);
                    helper.assertTrue(reloaded != machine && reloaded.progressTicks() == progress, "Lost its progress");
                })
                .thenWaitUntil(() ->
                        helper.assertTrue(output.inventory.getStackInSlot(0).is(Items.NETHER_STAR), "No result yet"))
                .thenExecute(() -> {
                    helper.assertTrue(input.inventory.getStackInSlot(0).isEmpty(), "Input not consumed");
                    helper.assertTrue(fluid.myTank.getFluidAmount() == 500, "Wrong fluid consumption");
                    helper.assertTrue(power.energyStorage.getEnergyStored() == 600, "Wrong energy consumption");
                })
                .thenSucceed();
    }
}
