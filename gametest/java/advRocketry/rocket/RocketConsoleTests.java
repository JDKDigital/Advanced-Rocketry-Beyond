package advRocketry.rocket;

import advRocketry.life.LifeSupportRegistry;
import advRocketry.life.OxygenBlockEntity;
import advRocketry.life.OxygenMenu;
import advRocketry.orbit.OrbitalBlockEntity;
import advRocketry.orbit.OrbitalMenu;
import advRocketry.orbit.OrbitalRegistry;
import advRocketry.processing.CoalGeneratorMenu;
import advRocketry.space.GalaxyData;
import advRocketry.testing.GameTest;
import advRocketry.testing.GameTestHolder;
import advRocketry.util.SplitIntData;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.level.GameType;

@GameTestHolder("adv_rocketry")
public final class RocketConsoleTests {

    @GameTest(template = "empty")
    public static void orbitalOxygenAndGeneratorMenusOpenBeforeTheirChunks(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        var pos = helper.absolutePos(new BlockPos(5, 4, 5));
        var orbital =
                new OrbitalBlockEntity(pos, OrbitalRegistry.OBSERVATORY.get().defaultBlockState());
        orbital.observation.seed = 123456789123L;
        orbital.dockingId = "Alpha";
        orbital.dockingTarget = "Beta";
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess());
        OrbitalMenu.writeOpeningData(buffer, orbital);
        var client = new OrbitalMenu(0, player.getInventory(), buffer);
        helper.assertTrue(
                client.entity.observatory()
                        && client.slots.size() == 42 + (client.artifactStrip() ? OrbitalMenu.ARTIFACT_WINDOW : 0)
                        && client.asteroidSeed() == 123456789123L
                        && client.entity.dockingId.equals("Alpha")
                        && client.entity.dockingTarget.equals("Beta"),
                "Orbital opening lost its role or initial fields");
        buffer.release();
        level.setBlock(pos, OrbitalRegistry.OBSERVATORY.get().defaultBlockState(), 3);
        var live = (OrbitalBlockEntity) level.getBlockEntity(pos);
        live.observation.seed = 987654321987L;
        helper.assertTrue(
                client.asteroidSeed() == 987654321987L, "Late chunk update did not refresh observatory survey seed");
        level.removeBlock(pos, false);
        var oxygen =
                new OxygenBlockEntity(pos, LifeSupportRegistry.CHARGER.get().defaultBlockState());
        buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess());
        OxygenMenu.writeOpeningData(buffer, oxygen);
        helper.assertTrue(
                new OxygenMenu(1, player.getInventory(), buffer).charger(),
                "Oxygen charger lost role before chunk arrival");
        buffer.release();
        buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess());
        buffer.writeBlockPos(pos);
        helper.assertTrue(
                new CoalGeneratorMenu(2, player.getInventory(), buffer).slots.size() == 37,
                "Coal generator requires client block entity to open");
        buffer.release();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void builderMenuOpensBeforeChunksAndPreservesLargeScanValues(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        var pos = helper.absolutePos(new BlockPos(5, 4, 5));
        for (String part :
                new String[] {"rocket_builder", "deployable_rocket_builder", "station_builder", "guidance_computer"}) {
            var entity = new RocketBlockEntity(
                    pos, RocketRegistry.PARTS.get(part).get().defaultBlockState());
            entity.setLevel(level);
            entity.destination = GalaxyData.SPACE_ID;
            entity.mass = 50000;
            entity.thrust = 200000;
            entity.fuel = 123456;
            entity.buildRemaining = 70000;
            entity.buildTotal = 90000;
            var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess());
            RocketMenu.writeOpeningData(buffer, entity);
            var client = new RocketMenu(1, player.getInventory(), buffer);
            var server = new RocketMenu(1, player.getInventory(), entity);
            helper.assertTrue(
                    client.entity.kind() == entity.kind(), "Opening packet depends on absent chunk block entity");
            var split = SplitIntData.server(7, server::value);
            for (int index = 0; index < split.getCount(); index++) client.setData(index, (short) split.get(index));
            helper.assertTrue(
                    client.value(0) == -2
                            && client.value(1) == 50000
                            && client.value(2) == 200000
                            && client.value(3) == 123456
                            && client.value(5) == 70000
                            && client.value(6) == 90000,
                    "Native short synchronization truncated builder values");
            buffer.release();
        }
        helper.succeed();
    }
}
