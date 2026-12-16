package advRocketry.util;

import advRocketry.orbit.Mission;
import advRocketry.processing.MachinePorts;
import advRocketry.processing.PortBlockEntity;
import advRocketry.testing.GameTest;
import advRocketry.testing.GameTestHolder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;

@GameTestHolder("adv_rocketry")
public final class LegacyStacksTests {
    private static final String SWORD = "id:\"minecraft:diamond_sword\",count:1,components:{"
            + "\"minecraft:enchantments\":{levels:{\"minecraft:sharpness\":3}},"
            + "\"minecraft:custom_name\":'\"Old blade\"'}";

    private static void assertSword(GameTestHelper helper, ItemStack stack, String where) {
        var sharpness = helper.getLevel()
                .registryAccess()
                .lookupOrThrow(Registries.ENCHANTMENT)
                .getOrThrow(Enchantments.SHARPNESS);
        helper.assertTrue(stack.is(Items.DIAMOND_SWORD), where + " lost its 1.21.1 sword, found " + stack);
        helper.assertTrue(
                stack.getOrDefault(DataComponents.ENCHANTMENTS, null).getLevel(sharpness) == 3,
                where + " lost the sword's enchantment");
        helper.assertTrue(
                "Old blade".equals(stack.getHoverName().getString()),
                where + " changed the sword's name to " + stack.getHoverName().getString());
    }

    @GameTest(template = "empty")
    public static void machineInventoriesKeepItemsSavedBy1211(GameTestHelper helper) throws CommandSyntaxException {
        var level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(3, 3, 3));
        level.setBlock(pos, MachinePorts.BLOCK_ITEM_INPUT_BLOCK.get().defaultBlockState(), 3);
        var port = (PortBlockEntity) level.getBlockEntity(pos);
        CompoundTag saved = TagParser.parseCompoundFully(
                "{inventory:{Size:4,Items:[{Slot:0," + SWORD + "},{Slot:1,id:\"minecraft:chain\",count:5}]}}");
        TagIo.load(port, saved, level.registryAccess());
        assertSword(helper, port.inventory.getStackInSlot(0), "Input hatch");
        ItemStack chain = port.inventory.getStackInSlot(1);
        helper.assertTrue(
                chain.is(Items.IRON_CHAIN) && chain.getCount() == 5, "Input hatch lost renamed chains, found " + chain);
        CompoundTag current = port.saveWithoutMetadata(level.registryAccess());
        CompoundTag again = current.copy();
        helper.assertTrue(!LegacyStacks.upgrade(again) && again.equals(current), "Current saves were converted again");
        TagIo.load(port, current, level.registryAccess());
        assertSword(helper, port.inventory.getStackInSlot(0), "Reloaded input hatch");
        CompoundTag unmarked = new CompoundTag();
        unmarked.put("inventory", current.getCompoundOrEmpty("inventory").copy());
        TagIo.load(port, unmarked, level.registryAccess());
        assertSword(helper, port.inventory.getStackInSlot(0), "Unmarked current input hatch");
        helper.assertTrue(
                port.saveWithoutMetadata(level.registryAccess()).equals(current),
                "Converting current items without a version changed them");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void unreadableItemsAreReportedAndSkipped(GameTestHelper helper) throws CommandSyntaxException {
        var level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(3, 3, 3));
        level.setBlock(pos, MachinePorts.BLOCK_ITEM_INPUT_BLOCK.get().defaultBlockState(), 3);
        var port = (PortBlockEntity) level.getBlockEntity(pos);
        CompoundTag saved = port.saveWithoutMetadata(level.registryAccess());
        saved.put(
                "inventory",
                TagParser.parseCompoundFully("{Size:4,Items:[{Slot:0,id:\"adv_rocketry:no_such_item\",count:1},"
                        + "{Slot:1,id:\"minecraft:iron_ingot\",count:7}]}"));
        TagIo.load(port, saved, level.registryAccess());
        helper.assertTrue(port.inventory.getStackInSlot(0).isEmpty(), "Unknown item was not skipped");
        helper.assertTrue(
                port.inventory.getStackInSlot(1).is(Items.IRON_INGOT)
                        && port.inventory.getStackInSlot(1).getCount() == 7,
                "Readable item next to an unreadable one was lost");
        helper.assertTrue(
                TagIo.item(level.registryAccess(), TagParser.parseCompoundFully("{id:\"adv_rocketry:no_such_item\"}"))
                        .isEmpty(),
                "Unknown single item was not skipped");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void rocketsAndMissionsKeepItemsSavedBy1211(GameTestHelper helper) throws CommandSyntaxException {
        var registries = helper.getLevel().registryAccess();
        CompoundTag rocket = TagParser.parseCompoundFully("{mission_cargo:[{" + SWORD + "}],ship:{block_entities:["
                + "{index:0,data:{inventory:{Size:1,Items:[{Slot:0," + SWORD + "}]}}}]}}");
        var mission = new Mission(Mission.Kind.ASTEROID, rocket);
        var cargo = mission.rocket.getListOrEmpty("mission_cargo").getCompoundOrEmpty(0);
        assertSword(helper, TagIo.item(registries, cargo), "Mission cargo");
        var cell = mission.rocket
                .getCompoundOrEmpty("ship")
                .getListOrEmpty("block_entities")
                .getCompoundOrEmpty(0)
                .getCompoundOrEmpty("data");
        var stored =
                cell.getCompoundOrEmpty("inventory").getListOrEmpty("Items").getCompoundOrEmpty(0);
        assertSword(helper, TagIo.item(registries, stored), "Rocket block inventory");
        CompoundTag before = mission.rocket.copy();
        var reloaded = new Mission(Mission.Kind.ASTEROID, mission.rocket.copy());
        helper.assertTrue(reloaded.rocket.equals(before), "Converted rocket data was converted a second time");
        CompoundTag cellAgain = cell.copy();
        helper.assertTrue(
                !LegacyStacks.upgrade(cellAgain), "Block data inside a converted rocket would be converted again");
        helper.succeed();
    }
}
