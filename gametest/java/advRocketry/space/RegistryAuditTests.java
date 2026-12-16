package advRocketry.space;

import advRocketry.ModComponents;
import advRocketry.orbit.FluidTankBlockEntity;
import advRocketry.orbit.OrbitalBlockEntity;
import advRocketry.orbit.OrbitalInventory;
import advRocketry.orbit.OrbitalRegistry;
import advRocketry.orbit.SatelliteItem;
import advRocketry.rocket.RocketPartBlock;
import advRocketry.testing.GameTest;
import advRocketry.testing.GameTestHolder;
import advRocketry.transport.TransportBlockEntity;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.items.ItemStackHandler;

@GameTestHolder("audit_review")
public final class RegistryAuditTests {
    @GameTest(template = "empty")
    public static void satelliteRemovalKeepsModulesInsideChassis(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(3, 3, 3));
        level.setBlock(pos, OrbitalRegistry.BUILDER.get().defaultBlockState(), 2);
        var builder = (OrbitalBlockEntity) level.getBlockEntity(pos);
        var chassis = new ItemStack(OrbitalRegistry.SATELLITE.get());
        var modules = SatelliteItem.modules(chassis);
        for (int slot = 0; slot < 7; slot++) {
            for (var item : BuiltInRegistries.ITEM) {
                var candidate = new ItemStack(item);
                if (!candidate.isEmpty() && modules.isItemValid(slot, candidate)) {
                    modules.setStackInSlot(slot, candidate);
                    break;
                }
            }
            h.assertTrue(!modules.getStackInSlot(slot).isEmpty(), "Missing module fixture");
        }
        var expected = chassis.copy();
        builder.inventory.setStackInSlot(7, chassis);
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
        var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(3));
        h.assertTrue(drops.size() == 1, "Embedded modules dropped separately");
        h.assertTrue(ItemStack.matches(expected, drops.getFirst().getItem()), "Chassis module components changed");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void physicalInventoriesSurviveRemoval(GameTestHelper h) throws Exception {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(3, 3, 3));
        List<String> checked = new ArrayList<>();
        var bounds = new AABB(pos).inflate(3);
        for (var block : BuiltInRegistries.BLOCK) {
            var id = BuiltInRegistries.BLOCK.getKey(block);
            if (!id.getNamespace().equals("adv_rocketry")) continue;
            level.setBlock(pos, block.defaultBlockState(), 2);
            var entity = level.getBlockEntity(pos);
            if (entity == null) continue;
            int expected = 0;
            for (var field : entity.getClass().getFields()) {
                if (!ItemStackHandler.class.isAssignableFrom(field.getType())) continue;
                if (block instanceof RocketPartBlock rocket
                        && !(rocket.kind == RocketPartBlock.Kind.GUIDANCE
                                && field.getName().equals("guidanceInventory"))
                        && !(rocket.kind == RocketPartBlock.Kind.STATION_BUILDER
                                && field.getName().equals("stationInventory"))) continue;
                var handler = (ItemStackHandler) field.get(entity);
                for (int slot = 0; slot < handler.getSlots(); slot++) {
                    // Fill physical storage, including output slots that reject automated insertion.
                    handler.setStackInSlot(slot, new ItemStack(Items.DIAMOND, Math.min(7, handler.getSlotLimit(slot))));
                    var stack = handler instanceof OrbitalInventory orbital
                            ? orbital.storedStackInSlot(slot)
                            : handler.getStackInSlot(slot);
                    if (stack.is(Items.DIAMOND)) expected += stack.getCount();
                }
            }
            if (entity instanceof TransportBlockEntity pipe) {
                pipe.pendingItem = new ItemStack(Items.DIAMOND, 13);
                expected += 13;
            }
            if (expected == 0) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                continue;
            }
            for (var drop : level.getEntitiesOfClass(ItemEntity.class, bounds)) drop.discard();
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
            int actual = level.getEntitiesOfClass(ItemEntity.class, bounds).stream()
                    .filter(e -> e.getItem().is(Items.DIAMOND))
                    .mapToInt(e -> e.getItem().getCount())
                    .sum();
            h.assertTrue(
                    actual == expected,
                    id + " lost or duplicated stored items: expected " + expected + ", got " + actual);
            checked.add(id + ": " + actual);
            for (var drop : level.getEntitiesOfClass(ItemEntity.class, bounds)) drop.discard();
        }
        Files.write(Path.of("inventory-removal-audit.txt"), checked);
        h.assertTrue(!checked.isEmpty(), "No inventories exercised");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void specialLootPreservesTanksAndAvoidsDoorDuplication(GameTestHelper h) {
        var level = h.getLevel();
        BlockPos pos = h.absolutePos(new BlockPos(3, 3, 3));
        var pick = new ItemStack(Items.DIAMOND_PICKAXE);
        var door = BuiltInRegistries.BLOCK.getValue(Identifier.parse("adv_rocketry:airlock_door"));
        for (var half : DoubleBlockHalf.values()) {
            var state = door.defaultBlockState().setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, half);
            var drops = Block.getDrops(state, level, pos, null, null, pick);
            h.assertTrue(
                    half == DoubleBlockHalf.UPPER
                            ? drops.isEmpty()
                            : drops.size() == 1 && drops.getFirst().getCount() == 1,
                    "Door duplicates or loses drops");
        }
        for (String name : new String[] {"alien_leaves", "rootwood_leaves"}) {
            var block = BuiltInRegistries.BLOCK.getValue(BiomeMaterials.id(name));
            var drops = Block.getDrops(block.defaultBlockState(), level, pos, null, null, new ItemStack(Items.SHEARS));
            h.assertTrue(drops.size() == 1 && drops.getFirst().is(block.asItem()), "Shears lost leaves");
        }
        var tankBlock = BuiltInRegistries.BLOCK.getValue(BiomeMaterials.id("liquid_tank"));
        level.setBlock(pos, tankBlock.defaultBlockState(), 2);
        var tank = (FluidTankBlockEntity) level.getBlockEntity(pos);
        tank.tank.setFluid(new FluidStack(Fluids.WATER, 1234));
        var drops = Block.getDrops(tankBlock.defaultBlockState(), level, pos, tank, null, pick);
        h.assertTrue(drops.size() == 1, "Tank drop count");
        var contents = drops.getFirst().get(ModComponents.TANK_CONTENT.get());
        h.assertTrue(
                contents != null
                        && contents.copy().getAmount() == 1234
                        && contents.copy().is(Fluids.WATER),
                "Tank contents lost");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void exportRegistryAndEvaluateEveryBlockLoot(GameTestHelper h) throws Exception {
        var report = new JsonObject();
        var items = new JsonArray();
        var blocks = new JsonArray();
        var level = h.getLevel();
        BlockPos pos = h.absolutePos(new BlockPos(3, 3, 3));
        for (var item : BuiltInRegistries.ITEM) {
            var id = BuiltInRegistries.ITEM.getKey(item);
            if (!id.getNamespace().equals("adv_rocketry")) continue;
            var entry = new JsonObject();
            entry.addProperty("id", id.toString());
            entry.addProperty("class", item.getClass().getName());
            items.add(entry);
        }
        for (var block : BuiltInRegistries.BLOCK) {
            var id = BuiltInRegistries.BLOCK.getKey(block);
            if (!id.getNamespace().equals("adv_rocketry")) continue;
            var state = block.defaultBlockState();
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
            level.setBlock(pos, state, 2);
            var entry = new JsonObject();
            entry.addProperty("id", id.toString());
            entry.addProperty("class", block.getClass().getName());
            entry.addProperty(
                    "item", BuiltInRegistries.ITEM.getKey(block.asItem()).toString());
            entry.addProperty(
                    "loot",
                    block.getLootTable().map(key -> key.identifier().toString()).orElse("minecraft:empty"));
            entry.addProperty("correct_tool_required", state.requiresCorrectToolForDrops());
            entry.addProperty("hardness", state.getDestroySpeed(level, pos));
            var tools = new JsonObject();
            boolean harvestable = false;
            for (var tool : new ItemStack[] {
                ItemStack.EMPTY,
                new ItemStack(Items.DIAMOND_PICKAXE),
                new ItemStack(Items.DIAMOND_AXE),
                new ItemStack(Items.DIAMOND_SHOVEL),
                new ItemStack(Items.SHEARS)
            }) {
                var results = new JsonArray();
                for (var stack : Block.getDrops(state, level, pos, level.getBlockEntity(pos), null, tool))
                    results.add(BuiltInRegistries.ITEM.getKey(stack.getItem()) + " x" + stack.getCount());
                String name = tool.isEmpty()
                        ? "hand"
                        : BuiltInRegistries.ITEM.getKey(tool.getItem()).getPath();
                var outcome = new JsonObject();
                outcome.add("drops", results);
                outcome.addProperty(
                        "harvests", !state.requiresCorrectToolForDrops() || tool.isCorrectToolForDrops(state));
                tools.add(name, outcome);
                if (outcome.get("harvests").getAsBoolean() && !results.isEmpty()) harvestable = true;
            }
            if (block.asItem() != Items.AIR && state.getDestroySpeed(level, pos) >= 0)
                h.assertTrue(harvestable, "No valid tool/drop combination: " + id);
            entry.add("tools", tools);
            blocks.add(entry);
        }
        report.add("items", items);
        report.add("blocks", blocks);
        Files.writeString(
                Path.of("registry-audit.json"),
                new GsonBuilder().setPrettyPrinting().create().toJson(report));
        h.succeed();
    }
}
