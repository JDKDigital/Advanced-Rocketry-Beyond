package advRocketry.rocket;

import advRocketry.processing.MachinePorts;
import advRocketry.processing.ProcessingFluids;
import advRocketry.testing.GameTest;
import advRocketry.testing.GameTestHolder;
import advRocketry.testing.TestPlayers;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

@GameTestHolder("adv_rocketry")
public final class PadBreakTests {
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void creativePlayerBreaksPadAroundAssembledRocket(GameTestHelper helper)
            throws ReflectiveOperationException {
        var field = advRocketry.AdvancedRocketryConfig.class.getDeclaredField("DEBUG_BLOCK_BREAKS");
        field.setAccessible(true);
        var debug = (ModConfigSpec.BooleanValue) field.get(null);
        debug.set(true);
        var level = helper.getLevel();
        var server = level.getServer();
        BlockPos origin = helper.absolutePos(new BlockPos(5, 3, 5));
        for (int x = 0; x < 3; x++)
            for (int z = 0; z < 3; z++)
                level.setBlock(
                        origin.offset(x, -1, z),
                        RocketRegistry.PARTS.get("launch_pad").get().defaultBlockState(),
                        2);
        for (int y = 0; y < 10; y++)
            level.setBlock(
                    origin.offset(-1, y, 0), MachinePorts.STRUCTURE_TOWER.get().defaultBlockState(), 2);
        level.setBlock(
                origin, RocketRegistry.PARTS.get("advanced_rocket_motor").get().defaultBlockState(), 2);
        for (int y = 1; y <= 6; y++) {
            BlockPos tank = origin.above(y);
            level.setBlock(tank, RocketRegistry.PARTS.get("fuel_tank").get().defaultBlockState(), 2);
            ((RocketBlockEntity) level.getBlockEntity(tank))
                    .tank.fill(
                            new FluidStack(
                                    ProcessingFluids.DEFINITIONS
                                            .get("rocket_fuel")
                                            .source
                                            .get(),
                                    1000),
                            IFluidHandler.FluidAction.EXECUTE);
        }
        level.setBlock(
                origin.above(7),
                RocketRegistry.PARTS.get("guidance_computer").get().defaultBlockState(),
                2);
        BlockPos builderPos = origin.offset(-1, 0, 1);
        level.setBlock(
                builderPos, RocketRegistry.PARTS.get("rocket_builder").get().defaultBlockState(), 2);
        RocketBlockEntity builder = (RocketBlockEntity) level.getBlockEntity(builderPos);
        builder.energy.receiveEnergy(100000, false);
        var cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "pad-test"), false);
        var player = new ServerPlayer(server, level, cookie.gameProfile(), cookie.clientInformation());
        var connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        TestPlayers.mockConnection(connection);
        server.getPlayerList().placeNewPlayer(connection, player, cookie);
        player.setGameMode(GameType.CREATIVE);
        player.teleportTo(level, origin.getX() + 1.5, origin.getY(), origin.getZ() + 4.5, Set.of(), 180F, 60F, true);
        BlockPos before = origin.offset(2, -1, 2);
        player.gameMode.handleBlockBreakAction(
                before, ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK, Direction.UP, level.getMaxY() + 1, 1);
        helper.assertTrue(
                level.getBlockState(before).isAir(), "Creative player could not break the pad before assembly");
        level.setBlock(before, RocketRegistry.PARTS.get("launch_pad").get().defaultBlockState(), 2);
        builder.beginAssembly();
        for (int tick = 0; tick < builder.buildTotal; tick++) builder.tick();
        var rockets = level.getEntitiesOfClass(RocketEntity.class, new AABB(origin).inflate(16));
        helper.assertTrue(rockets.size() == 1, "Assembly failed: " + builder.status.getString());
        for (BlockPos pad :
                new BlockPos[] {origin.offset(1, -1, 2), origin.offset(0, -1, 0), origin.offset(2, -1, 1)}) {
            player.gameMode.handleBlockBreakAction(
                    pad,
                    ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK,
                    Direction.UP,
                    level.getMaxY() + 1,
                    2);
            helper.assertTrue(
                    level.getBlockState(pad).isAir(), "Pad at " + pad + " survived a creative break after assembly");
        }
        server.getPlayerList().remove(player);
        rockets.forEach(r -> r.discard());
        debug.set(false);
        helper.succeed();
    }
}
