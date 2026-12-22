package advRocketry.orbit;

import advRocketry.rocket.RocketBlockEntity;
import advRocketry.rocket.RocketMenu;
import advRocketry.rocket.RocketRegistry;
import advRocketry.space.GalaxyData;
import advRocketry.space.PlanetRuntime;
import advRocketry.testing.GameTest;
import advRocketry.testing.GameTestHolder;
import advRocketry.testing.TestPlayers;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

@GameTestHolder("adv_rocketry")
public final class StationRecoveryTests {
    private static void withPlayer(GameTestHelper helper, Consumer<ServerPlayer> test) {
        var level = helper.getLevel();
        var cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "recovery-test"), false);
        var player = new ServerPlayer(level.getServer(), level, cookie.gameProfile(), cookie.clientInformation());
        var connection = new Connection(PacketFlow.SERVERBOUND);
        var channel = new EmbeddedChannel(connection);
        TestPlayers.mockConnection(connection);
        level.getServer().getPlayerList().placeNewPlayer(connection, player, cookie);
        try {
            test.accept(player);
        } finally {
            level.getServer().getPlayerList().remove(player);
            channel.finishAndReleaseAll();
        }
    }

    private static Station station(GalaxyData galaxy, BlockPos pos, UUID owner) {
        Station station = new Station();
        station.deployed = true;
        station.orbitPlanet = GalaxyData.EARTH_ID;
        station.x = pos.getX();
        station.y = pos.getY();
        station.z = pos.getZ();
        station.owner = owner;
        galaxy.newStation(station);
        return station;
    }

    private static ItemStack blank() {
        return new ItemStack(OrbitalRegistry.STATION_CHIP.get());
    }

    @GameTest(template = "empty")
    public static void stationBuilderRecoversOnlyAvailableStations(GameTestHelper helper) {
        var level = helper.getLevel();
        GalaxyData galaxy = GalaxyData.get(level.getServer());
        BlockPos pos = helper.absolutePos(new BlockPos(3, 3, 3));
        level.setBlock(pos, RocketRegistry.PARTS.get("station_builder").get().defaultBlockState(), 2);
        var builder = (RocketBlockEntity) level.getBlockEntity(pos);
        withPlayer(helper, player -> {
            player.setPos(Vec3.atCenterOf(pos));
            Station mine = station(galaxy, new BlockPos(5_000_000, 120, 5_000_000), player.getUUID());
            Station other = station(galaxy, new BlockPos(5_100_000, 120, 5_000_000), UUID.randomUUID());
            Station old = station(galaxy, new BlockPos(5_200_000, 120, 5_000_000), null);
            try {
                helper.assertTrue(
                        StationRecovery.next(galaxy, player.getUUID(), mine.id - 1) == mine.id
                                && StationRecovery.next(galaxy, player.getUUID(), mine.id) == old.id,
                        "Selection offered another player's station or skipped an available one");
                builder.stationInventory.setStackInSlot(1, blank());
                helper.assertTrue(
                        !StationRecovery.recover(builder, player, mine.id)
                                && !builder.stationInventory.getStackInSlot(1).isEmpty(),
                        "Recovery ran without power");
                builder.energy.receiveEnergy(3000, false);
                helper.assertTrue(
                        !StationRecovery.recover(builder, player, other.id) && builder.energy.getEnergyStored() == 3000,
                        "Recovery linked another player's station");
                var menu = new RocketMenu(7, player.getInventory(), builder);
                for (int step = 0; step < galaxy.stations.size() && menu.value(7) != mine.id; step++)
                    menu.clickMenuButton(player, 5);
                helper.assertTrue(menu.value(7) == mine.id, "Menu could not select the player's station");
                helper.assertTrue(menu.clickMenuButton(player, 6), "Recovery failed: " + builder.status);
                helper.assertTrue(
                        StationLink.read(builder.stationInventory.getStackInSlot(3)) == mine.id
                                && builder.stationInventory.getStackInSlot(1).isEmpty()
                                && builder.energy.getEnergyStored() == 2000,
                        "Recovery did not consume the blank chip and power for a linked chip");
                builder.stationInventory.setStackInSlot(1, blank());
                helper.assertTrue(
                        !StationRecovery.recover(builder, player, mine.id), "Recovery overwrote the chip output");
                builder.stationInventory.setStackInSlot(3, ItemStack.EMPTY);
                helper.assertTrue(
                        StationRecovery.recover(builder, player, old.id)
                                && player.getUUID().equals(old.owner),
                        "Station without an owner was not recovered and claimed");
                helper.assertTrue(
                        player.getUUID().equals(old.copy().owner)
                                && !old.snapshot().contains("owner"),
                        "Owner was not saved, or was sent to clients");
            } finally {
                for (Station station : new Station[] {mine, other, old}) galaxy.stations.remove(station.id);
                galaxy.setDirty();
            }
        });
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void blankChipLinksAtStationLandingPad(GameTestHelper helper) {
        var level = helper.getLevel();
        GalaxyData galaxy = GalaxyData.get(level.getServer());
        var space = PlanetRuntime.create(level.getServer(), galaxy.planets.get(GalaxyData.SPACE_ID));
        BlockPos pos = new BlockPos(6_000_000, 120, 6_000_000);
        BlockPos ground = helper.absolutePos(new BlockPos(3, 3, 3));
        space.getChunkAt(pos);
        space.setBlock(pos, OrbitalRegistry.LANDING_PAD.get().defaultBlockState(), 2);
        level.setBlock(ground, OrbitalRegistry.LANDING_PAD.get().defaultBlockState(), 2);
        Station station = station(galaxy, pos, null);
        withPlayer(helper, player -> {
            try {
                ItemStack chip = blank();
                player.setItemInHand(InteractionHand.MAIN_HAND, chip);
                var hit = new BlockHitResult(Vec3.atCenterOf(ground), Direction.UP, ground, false);
                helper.assertTrue(
                        chip.onItemUseFirst(new UseOnContext(level, player, InteractionHand.MAIN_HAND, chip, hit))
                                        == InteractionResult.FAIL
                                && StationLink.read(chip) == 0,
                        "A planet landing pad linked the chip");
                hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
                var context = new UseOnContext(space, player, InteractionHand.MAIN_HAND, chip, hit);
                helper.assertTrue(
                        chip.onItemUseFirst(context).consumesAction()
                                && StationLink.read(chip) == station.id
                                && player.getUUID().equals(station.owner),
                        "Station landing pad did not link the chip");
                station.id++;
                chip.onItemUseFirst(context);
                station.id--;
                helper.assertTrue(StationLink.read(chip) == station.id, "A linked chip was overwritten");
            } finally {
                space.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                galaxy.stations.remove(station.id);
                galaxy.setDirty();
            }
        });
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void stationCommandGivesLinkedChip(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        GalaxyData galaxy = GalaxyData.get(server);
        Station station = station(galaxy, new BlockPos(7_000_000, 120, 7_000_000), null);
        withPlayer(helper, player -> {
            try {
                var source = player.createCommandSourceStack().withSuppressedOutput();
                String command = "advancedrocketry station chip " + station.id;
                server.getCommands()
                        .performPrefixedCommand(source.withPermission(LevelBasedPermissionSet.ALL), command);
                helper.assertTrue(player.getInventory().isEmpty(), "Command ran without permission");
                server.getCommands()
                        .performPrefixedCommand(
                                source.withPermission(LevelBasedPermissionSet.GAMEMASTER),
                                "advancedrocketry station list");
                server.getCommands()
                        .performPrefixedCommand(
                                source.withPermission(LevelBasedPermissionSet.GAMEMASTER),
                                "advancedrocketry station chip " + (station.id + 100000));
                helper.assertTrue(player.getInventory().isEmpty(), "Command gave a chip for an unknown station");
                server.getCommands()
                        .performPrefixedCommand(source.withPermission(LevelBasedPermissionSet.GAMEMASTER), command);
                ItemStack chip = player.getInventory().getItem(0);
                helper.assertTrue(StationLink.read(chip) == station.id, "Command did not give a linked chip");
                chip.getItem().inventoryTick(chip, player.level(), player, null);
                helper.assertTrue(
                        player.tickCount % 20 != 0 || player.getUUID().equals(station.owner),
                        "Carrying the chip did not claim an unowned station");
            } finally {
                galaxy.stations.remove(station.id);
                galaxy.setDirty();
            }
        });
        helper.succeed();
    }
}
