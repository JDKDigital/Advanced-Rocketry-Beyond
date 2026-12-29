package advRocketry.space;

import advRocketry.testing.GameTest;
import advRocketry.testing.GameTestHolder;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

@GameTestHolder("adv_rocketry")
public final class RegistryAuditTests {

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
