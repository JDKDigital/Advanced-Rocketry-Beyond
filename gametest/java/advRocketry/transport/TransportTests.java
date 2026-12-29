package advRocketry.transport;

import advRocketry.processing.MachinePorts;
import advRocketry.processing.PortBlockEntity;
import advRocketry.testing.GameTest;
import advRocketry.testing.GameTestHolder;
import advRocketry.util.TagIo;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

@GameTestHolder("adv_rocketry")
public final class TransportTests {

    @GameTest(template = "empty")
    public static void chunkBoundaryScanNeverLoadsMissingChunk(GameTestHelper h) {
        var level = h.getLevel();
        BlockPos pos = new BlockPos(9100000, 100, 9100000);
        level.getChunkAt(pos);
        pos = new BlockPos(pos.getX() + 15, pos.getY(), pos.getZ() + 8);
        var unloaded = pos.east();
        h.assertTrue(!level.hasChunkAt(unloaded), "Fixture needs an unloaded adjacent chunk");
        for (BlockPos fixture : List.of(pos, pos.west(), pos.north()))
            level.setBlock(fixture, Blocks.AIR.defaultBlockState(), 18);
        level.setBlock(
                pos,
                TransportRegistry.ALL.get(TransportRegistry.Kind.ENERGY).get().defaultBlockState(),
                18);
        var pipe = (TransportBlockEntity) level.getBlockEntity(pos);
        h.assertTrue(!level.hasChunkAt(unloaded), "Fixture placement must not load neighbors");
        level.setBlock(pos.west(), MachinePorts.BLOCK_ENERGY_OUTPUT_BLOCK.get().defaultBlockState(), 18);
        level.setBlock(pos.north(), MachinePorts.BLOCK_ENERGY_INPUT_BLOCK.get().defaultBlockState(), 18);
        ((PortBlockEntity) level.getBlockEntity(pos.west())).injectGeneratedEnergy(5000);
        pipe.modes[Direction.WEST.ordinal()] = TransportBlockEntity.EXTRACT;
        pipe.changed();
        pipe.refreshConnections();
        TransportNetworks.network(pipe);
        TransportNetworks.tick(pipe);
        pipe.redstone = 1;
        h.assertTrue(!pipe.extracting(), "Unpowered boundary endpoint remains off");
        h.assertTrue(
                ((PortBlockEntity) level.getBlockEntity(pos.north())).energyStorage.getEnergyStored() == 5000,
                "Boundary fixture must actually transfer and activate its texture");
        h.assertTrue(!level.hasChunkAt(unloaded), "Capability checks and topology scans must not load adjacent chunks");
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
        level.setBlock(pos.west(), Blocks.AIR.defaultBlockState(), 18);
        level.setBlock(pos.north(), Blocks.AIR.defaultBlockState(), 18);
        h.succeed();
    }

    private static TransportBlockEntity pipe(GameTestHelper h, TransportRegistry.Kind kind, int x) {
        var pos = h.absolutePos(new BlockPos(x, 2, 3));
        h.getLevel().setBlock(pos, TransportRegistry.ALL.get(kind).get().defaultBlockState(), 3);
        return (TransportBlockEntity) h.getLevel().getBlockEntity(pos);
    }

    @GameTest(template = "empty")
    public static void savedBuffersSettingsAndGhostFilterRemainIntact(GameTestHelper h) {
        var pipe = pipe(h, TransportRegistry.Kind.ITEM, 2);
        pipe.filter = new ItemStack(Items.DIAMOND);
        pipe.pendingItem = new ItemStack(Items.IRON_INGOT, 7);
        pipe.roundRobin = true;
        pipe.cursor = 3;
        pipe.redstone = 2;
        pipe.modes[0] = 1;
        var tag = pipe.saveWithoutMetadata(h.getLevel().registryAccess());
        var restored = new TransportBlockEntity(pipe.getBlockPos(), pipe.getBlockState());
        TagIo.load(restored, tag, h.getLevel().registryAccess());
        h.assertTrue(
                restored.filter.is(Items.DIAMOND)
                        && restored.pendingItem.getCount() == 7
                        && restored.roundRobin
                        && restored.cursor == 3
                        && restored.redstone == 2
                        && restored.modes[0] == 1,
                "Configuration and retained payload survive NBT");
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(Vec3.atCenterOf(pipe.getBlockPos()));
        var menu = new TransportMenu(0, player.getInventory(), pipe);
        menu.setCarried(new ItemStack(Items.GOLD_INGOT, 12));
        menu.clicked(0, 0, ContainerInput.PICKUP, player);
        h.assertTrue(
                pipe.filter.is(Items.GOLD_INGOT)
                        && pipe.filter.getCount() == 1
                        && menu.getCarried().getCount() == 12,
                "Ghost filter copies without consuming or duplicating cursor stack");
        menu.clicked(0, 0, ContainerInput.QUICK_MOVE, player);
        h.assertTrue(menu.getCarried().getCount() == 12, "Shift click cannot extract ghost items");
        player.setPos(100000, 200, 100000);
        h.assertTrue(!menu.clickMenuButton(player, 0), "Remote menu action rejected");
        h.succeed();
    }
}
