package advRocketry.testing;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.config.PrepareSpawnTask;
import net.minecraft.server.players.NameAndId;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.network.payload.ConfigFilePayload;
import net.neoforged.neoforge.network.registration.ChannelAttributes;
import net.neoforged.neoforge.network.registration.NetworkChannel;
import net.neoforged.neoforge.network.registration.NetworkPayloadSetup;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

public final class TestPlayers {
    private TestPlayers() {}

    public record Visitor(ServerPlayer player, EmbeddedChannel channel) implements AutoCloseable {
        @Override
        public void close() {
            player.stopRiding();
            player.level().getServer().getPlayerList().remove(player);
            channel.finishAndReleaseAll();
        }
    }

    public static void mockConnection(Connection connection) {
        NetworkRegistry.configureMockConnection(connection);
        Map<ConnectionProtocol, Map<Identifier, NetworkChannel>> channels = new HashMap<>();
        ChannelAttributes.getPayloadSetup(connection).channels().forEach((protocol, entries) -> {
            Map<Identifier, NetworkChannel> kept = new HashMap<>(entries);
            kept.remove(ConfigFilePayload.TYPE.id());
            channels.put(protocol, kept);
        });
        ChannelAttributes.setPayloadSetup(connection, new NetworkPayloadSetup(channels));
    }

    public static ServerPlayer reconnect(MinecraftServer server, Connection connection, CommonListenerCookie cookie) {
        var task = new PrepareSpawnTask(server, new NameAndId(cookie.gameProfile()));
        task.start(packet -> {});
        server.managedBlock(task::tick);
        ServerPlayer player = task.spawnPlayer(connection, cookie);
        task.close();
        return player;
    }

    public static Visitor join(MinecraftServer server, ServerLevel level, String name) {
        var cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), name), false);
        var player = new ServerPlayer(server, level, cookie.gameProfile(), cookie.clientInformation());
        var connection = new Connection(PacketFlow.SERVERBOUND);
        var channel = new EmbeddedChannel(connection);
        mockConnection(connection);
        server.getPlayerList().placeNewPlayer(connection, player, cookie);
        player.setGameMode(GameType.CREATIVE);
        return new Visitor(player, channel);
    }
}
