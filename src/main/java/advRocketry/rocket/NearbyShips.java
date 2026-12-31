package advRocketry.rocket;

import advRocketry.Main;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Consumer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import org.joml.Quaterniond;
import org.joml.Quaternionf;

public final class NearbyShips {
    public static final int INTERVAL = 2;
    public static final double HULL_RANGE = 200;
    static final double SIGHT_RANGE = 4000;
    static final int MOST_SHIPS = 16;
    static final double BERTH = 32;
    static final double WIDEST_LANE = 70;
    private static final int BERTHS_PER_RING = 6;
    private static final int BERTH_RINGS = 6;
    private static final double HULL_SENT_RANGE = 300;
    private static final Map<ServerPlayer, Set<Integer>> HULLS = new WeakHashMap<>();
    private static Consumer<Payload> shown = payload -> {};
    private static Consumer<Hull> built = hull -> {};

    private NearbyShips() {}

    public record Seen(int ship, Vec3 offset, Quaternionf attitude, boolean burning) {
        private static final StreamCodec<RegistryFriendlyByteBuf, Seen> CODEC = StreamCodec.of(
                (buffer, seen) -> {
                    buffer.writeVarInt(seen.ship);
                    buffer.writeVector3f(seen.offset.toVector3f());
                    buffer.writeQuaternion(seen.attitude);
                    buffer.writeBoolean(seen.burning);
                },
                buffer -> new Seen(
                        buffer.readVarInt(),
                        new Vec3(buffer.readVector3f()),
                        buffer.readQuaternion(),
                        buffer.readBoolean()));
    }

    public record Payload(List<Seen> ships) implements CustomPacketPayload {
        public static final Type<Payload> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(Main.MODID, "nearby_ships"));
        static final StreamCodec<RegistryFriendlyByteBuf, Payload> CODEC =
                StreamCodec.composite(Seen.CODEC.apply(ByteBufCodecs.list(MOST_SHIPS)), Payload::ships, Payload::new);

        @Override
        public Type<Payload> type() {
            return TYPE;
        }
    }

    public record Hull(int ship, CompoundTag blocks) implements CustomPacketPayload {
        public static final Type<Hull> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Main.MODID, "nearby_hull"));
        static final StreamCodec<RegistryFriendlyByteBuf, Hull> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Hull::ship, ByteBufCodecs.TRUSTED_COMPOUND_TAG, Hull::blocks, Hull::new);

        @Override
        public Type<Hull> type() {
            return TYPE;
        }
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(Payload.TYPE, Payload.CODEC, (payload, context) -> shown.accept(payload));
        event.registrar("1").playToClient(Hull.TYPE, Hull.CODEC, (hull, context) -> built.accept(hull));
    }

    public static void show(Consumer<Payload> ships, Consumer<Hull> hulls) {
        shown = ships;
        built = hulls;
    }

    static boolean flies(RocketEntity rocket) {
        return rocket.flight() == 3
                && rocket.navigation != null
                && rocket.navigation.orbital
                && rocket.navigation.focus != -1;
    }

    static List<Seen> around(RocketEntity viewer, List<RocketEntity> ships) {
        SpaceNavigation own = viewer.navigation;
        return ships.stream()
                .filter(ship -> ship != viewer
                        && ship.navigation.star == own.star
                        && ship.navigation.focus == own.focus
                        && ship.navigation.position.distanceToSqr(own.position) < SIGHT_RANGE * SIGHT_RANGE)
                .sorted(Comparator.comparingDouble(ship -> ship.navigation.position.distanceToSqr(own.position)))
                .limit(MOST_SHIPS)
                .map(ship -> new Seen(
                        ship.getId(),
                        ship.navigation.position.subtract(own.position),
                        new Quaternionf(ship.navigation.attitude),
                        ship.navigation.burning))
                .toList();
    }

    static void keepApart(RocketEntity rocket, MinecraftServer server, Vec3 outward) {
        SpaceNavigation own = rocket.navigation;
        List<SpaceNavigation> others = RocketEntity.loaded(server)
                .filter(ship -> ship != rocket && flies(ship))
                .map(ship -> ship.navigation)
                .filter(ship -> ship.star == own.star && ship.focus == own.focus)
                .toList();
        Quaterniond upright = OrbitalMotion.upright(outward);
        Vec3 start = own.position;
        for (int place = 0; place <= BERTHS_PER_RING * BERTH_RINGS; place++) {
            int ring = (place + BERTHS_PER_RING - 1) / BERTHS_PER_RING;
            double angle = Math.PI * 2 * place / BERTHS_PER_RING;
            Vec3 berth = start.add(OrbitalMotion.rotate(
                    upright, new Vec3(Math.cos(angle) * ring * BERTH, 0, Math.sin(angle) * ring * BERTH)));
            if (others.stream().anyMatch(ship -> ship.position.distanceToSqr(berth) < BERTH * BERTH * .8)) continue;
            own.position = berth;
            Vec3 lane = berth.subtract(start);
            own.lane = lane.length() > WIDEST_LANE ? lane.normalize().scale(WIDEST_LANE) : lane;
            return;
        }
    }

    static int inSight(RocketEntity rocket) {
        if (!flies(rocket)) return 0;
        return around(
                        rocket,
                        RocketEntity.loaded(rocket.level().getServer())
                                .filter(NearbyShips::flies)
                                .toList())
                .size();
    }

    static Hull hull(RocketEntity rocket) {
        CompoundTag whole = rocket.structure.save(false), blocks = new CompoundTag();
        for (String key : List.of("palette", "blocks", "position_bits", "width", "height", "depth", "fuel"))
            if (whole.contains(key)) blocks.put(key, whole.get(key));
        return new Hull(rocket.getId(), blocks);
    }

    public static void tick(MinecraftServer server) {
        List<RocketEntity> ships =
                RocketEntity.loaded(server).filter(NearbyShips::flies).toList();
        Set<ServerPlayer> crews = new HashSet<>();
        for (RocketEntity ship : ships) {
            List<ServerPlayer> crew = ship.getPassengers().stream()
                    .filter(ServerPlayer.class::isInstance)
                    .map(ServerPlayer.class::cast)
                    .filter(player -> player.connection.hasChannel(Payload.TYPE))
                    .toList();
            if (crew.isEmpty()) continue;
            crews.addAll(crew);
            List<Seen> around = around(ship, ships);
            for (ServerPlayer player : crew) update(player, around, ships);
        }
        for (ServerPlayer player : List.copyOf(HULLS.keySet()))
            if (!crews.contains(player)) {
                HULLS.remove(player);
                if (!player.hasDisconnected()) PacketDistributor.sendToPlayer(player, new Payload(List.of()));
            }
    }

    private static void update(ServerPlayer player, List<Seen> around, List<RocketEntity> ships) {
        Set<Integer> known = HULLS.get(player);
        if (known == null && around.isEmpty()) return;
        if (known == null) HULLS.put(player, known = new HashSet<>());
        PacketDistributor.sendToPlayer(player, new Payload(around));
        known.retainAll(around.stream().map(Seen::ship).toList());
        for (Seen seen : around) {
            if (seen.offset.lengthSqr() > HULL_SENT_RANGE * HULL_SENT_RANGE || !known.add(seen.ship)) continue;
            for (RocketEntity ship : ships)
                if (ship.getId() == seen.ship) PacketDistributor.sendToPlayer(player, hull(ship));
        }
        if (around.isEmpty()) HULLS.remove(player);
    }
}
