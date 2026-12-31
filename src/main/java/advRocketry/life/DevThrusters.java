// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.life;

import advRocketry.Main;
import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.Set;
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

public final class DevThrusters {
    private static final Set<UUID> DEVS = Set.of(
            UUID.fromString("4ecf6284-b1e8-45bb-b2b3-151c95c3b10f"),
            UUID.fromString("cc828980-f19c-454d-9505-e8f24402e369"),
            UUID.fromString("f74ce97a-280f-4224-a099-3fa63bfb946a"),
            UUID.fromString("f1ffbf44-b5e1-4c2d-8ca8-db5c858773ed"),
            UUID.fromString("537fe67e-1bd3-4b9a-8132-6fad0dcf82a6"));
    private static final int RESEND_TICKS = 4;
    private static final int BURN_TICKS = 9;
    private static final float FADE_TICKS = 3;

    private static final Set<UUID> SWITCHED_OFF = ConcurrentHashMap.newKeySet();
    private static final Map<UUID, Integer> LAST_SENT = new ConcurrentHashMap<>();
    private static final Map<UUID, Seen> LAST_SEEN = new ConcurrentHashMap<>();

    private record Seen(WeakReference<Player> player, int tick) {}

    private DevThrusters() {}

    public record Burn(int player) implements CustomPacketPayload {
        public static final Type<Burn> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(Main.MODID, "dev_thruster_burn"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Burn> CODEC =
                StreamCodec.composite(ByteBufCodecs.VAR_INT, Burn::player, Burn::new);

        @Override
        public Type<Burn> type() {
            return TYPE;
        }
    }

    public record Choice(boolean shown) implements CustomPacketPayload {
        public static final Type<Choice> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(Main.MODID, "dev_thruster_choice"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Choice> CODEC =
                StreamCodec.composite(ByteBufCodecs.BOOL, Choice::shown, Choice::new);

        @Override
        public Type<Choice> type() {
            return TYPE;
        }
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(Burn.TYPE, Burn.CODEC, (payload, context) -> {
            if (context.player().level().getEntity(payload.player()) instanceof Player player)
                LAST_SEEN.put(player.getUUID(), new Seen(new WeakReference<>(player), player.tickCount));
        });
        event.registrar("1").playToServer(Choice.TYPE, Choice.CODEC, (payload, context) -> {
            UUID id = context.player().getUUID();
            if (!DEVS.contains(id)) return;
            if (payload.shown()) SWITCHED_OFF.remove(id);
            else SWITCHED_OFF.add(id);
        });
    }

    public static void loggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        SWITCHED_OFF.remove(id);
        LAST_SENT.remove(id);
    }

    public static boolean dev(Player player) {
        return DEVS.contains(player.getUUID());
    }

    static void burn(ServerPlayer player) {
        if (!dev(player) || SWITCHED_OFF.contains(player.getUUID())) return;
        Integer sent = LAST_SENT.get(player.getUUID());
        if (sent != null && player.tickCount >= sent && player.tickCount - sent < RESEND_TICKS) return;
        LAST_SENT.put(player.getUUID(), player.tickCount);
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new Burn(player.getId()));
    }

    public static float strength(Player player, float partialTick) {
        Seen seen = LAST_SEEN.get(player.getUUID());
        if (seen == null || seen.player.get() != player) return 0;
        return Mth.clamp((BURN_TICKS - (player.tickCount - seen.tick + partialTick)) / FADE_TICKS, 0, 1);
    }
}
