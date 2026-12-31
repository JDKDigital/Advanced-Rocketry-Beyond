package advRocketry.rocket;

import advRocketry.Main;
import advRocketry.space.GalaxyData;
import advRocketry.space.Planet;
import advRocketry.space.PlanetRuntime;
import advRocketry.util.Texts;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record LandingMark(int ship, int planet, boolean set, int x, int z) implements CustomPacketPayload {
    static final int REACH = 4000;
    static final int REST = 20;
    private static final double SIGHT_RADII = 1.1;
    public static final Type<LandingMark> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(Main.MODID, "landing_mark"));
    public static final StreamCodec<RegistryFriendlyByteBuf, LandingMark> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT,
            LandingMark::ship,
            ByteBufCodecs.VAR_INT,
            LandingMark::planet,
            ByteBufCodecs.BOOL,
            LandingMark::set,
            ByteBufCodecs.INT,
            LandingMark::x,
            ByteBufCodecs.INT,
            LandingMark::z,
            LandingMark::new);

    @Override
    public Type<LandingMark> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(TYPE, CODEC, (payload, context) -> {
            if (context.player().getVehicle() instanceof RocketEntity rocket) payload.apply(rocket, context.player());
        });
    }

    void apply(RocketEntity rocket, Player pilot) {
        if (!(rocket.level() instanceof ServerLevel level)
                || rocket.getId() != ship
                || rocket.getFirstPassenger() != pilot
                || rocket.suspended()
                || rocket.flight() != 3
                || !FlightOwnership.protects(rocket)) return;
        SpaceNavigation navigation = rocket.navigation;
        if (navigation == null || !navigation.orbital || navigation.reference != planet) return;
        GalaxyData galaxy = GalaxyData.get(level.getServer());
        Planet body = galaxy.planets.get(planet);
        if (body == null || !body.landable()) return;
        double distance =
                OrbitalMotion.outward(navigation, galaxy, navigation.tick).length();
        if (distance > SpaceNavigation.radius(body, false) * SIGHT_RADII) return;
        if (rocket.landingMarked != 0 && rocket.tickCount - rocket.landingMarked < REST) return;
        rocket.landingMarked = rocket.tickCount;
        if (navigation.route != null) {
            tell(pilot, "message.adv_rocketry.rocket.landing_spot_autopilot");
            return;
        }
        if (rocket.overridePlanet == planet) {
            tell(pilot, "message.adv_rocketry.rocket.landing_spot_linked");
            return;
        }
        int homeX = Mth.floor(rocket.launchX), homeZ = Mth.floor(rocket.launchZ);
        if (!set) {
            navigation.landing = null;
            tell(pilot, "message.adv_rocketry.rocket.landing_spot_cleared", homeX, homeZ);
        } else if (Math.hypot((double) x - homeX, (double) z - homeZ) > REACH) {
            tell(pilot, "message.adv_rocketry.rocket.landing_spot_too_far", REACH, homeX, homeZ);
            return;
        } else if (!PlanetRuntime.create(level.getServer(), body)
                .getWorldBorder()
                .isWithinBounds(x + .5, z + .5)) {
            tell(pilot, "message.adv_rocketry.rocket.landing_spot_outside_border");
            return;
        } else {
            navigation.landing = new SpaceNavigation.Landing(planet, x + .5, z + .5);
            tell(pilot, "message.adv_rocketry.rocket.landing_spot_marked", x, z);
        }
        rocket.sync(RocketEntity.NAVIGATION, navigation.save());
    }

    private static void tell(Player pilot, String message, Object... values) {
        pilot.sendOverlayMessage(Texts.translate(message, values));
    }
}
