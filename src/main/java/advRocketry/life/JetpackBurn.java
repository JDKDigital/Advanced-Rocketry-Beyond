package advRocketry.life;

import advRocketry.Main;
import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record JetpackBurn(int player, boolean starry) implements CustomPacketPayload {
    public static final Type<JetpackBurn> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(Main.MODID, "jetpack_burn"));
    public static final StreamCodec<RegistryFriendlyByteBuf, JetpackBurn> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, JetpackBurn::player, ByteBufCodecs.BOOL, JetpackBurn::starry, JetpackBurn::new);
    private static final int RESEND_TICKS = 4;
    private static final int BURN_TICKS = 9;
    private static final float FADE_TICKS = 3;

    private static final Map<UUID, Integer> LAST_SENT = new ConcurrentHashMap<>();
    private static final Map<UUID, Seen> LAST_SEEN = new ConcurrentHashMap<>();

    private record Seen(WeakReference<Player> player, int tick, boolean starry) {}

    @Override
    public Type<JetpackBurn> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, (payload, context) -> {
            if (context.player().level().getEntity(payload.player()) instanceof Player player)
                LAST_SEEN.put(
                        player.getUUID(), new Seen(new WeakReference<>(player), player.tickCount, payload.starry()));
        });
    }

    public static void loggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        LAST_SENT.remove(event.getEntity().getUUID());
    }

    static void send(ServerPlayer player) {
        Integer sent = LAST_SENT.get(player.getUUID());
        if (sent != null && player.tickCount >= sent && player.tickCount - sent < RESEND_TICKS) return;
        LAST_SENT.put(player.getUUID(), player.tickCount);
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(
                player, new JetpackBurn(player.getId(), DevThrusters.starry(player)));
    }

    public static float strength(Player player, float partialTick) {
        Seen seen = LAST_SEEN.get(player.getUUID());
        if (seen == null || seen.player.get() != player) return 0;
        return Mth.clamp((BURN_TICKS - (player.tickCount - seen.tick + partialTick)) / FADE_TICKS, 0, 1);
    }

    public static boolean starry(Player player) {
        Seen seen = LAST_SEEN.get(player.getUUID());
        return seen != null && seen.starry;
    }
}
