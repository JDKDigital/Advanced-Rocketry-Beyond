package advRocketry.testing;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.config.PrepareSpawnTask;
import net.minecraft.server.players.NameAndId;
import net.neoforged.neoforge.network.payload.ConfigFilePayload;
import net.neoforged.neoforge.network.registration.ChannelAttributes;
import net.neoforged.neoforge.network.registration.NetworkChannel;
import net.neoforged.neoforge.network.registration.NetworkPayloadSetup;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

public final class TestPlayers {
    private TestPlayers() {}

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
}
