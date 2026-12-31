package advRocketry.rocket;

import advRocketry.AdvancedRocketryConfig;
import advRocketry.orbit.LandingPadLogic;
import advRocketry.orbit.SatelliteLogic;
import advRocketry.orbit.Station;
import advRocketry.orbit.StationLogic;
import advRocketry.space.AdvancementLogic;
import advRocketry.space.GalaxyData;
import advRocketry.space.Milestone;
import advRocketry.space.Planet;
import advRocketry.space.PlanetRuntime;
import advRocketry.util.Texts;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.PlayerChunkSender;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.level.ChunkWatchEvent;
import org.jetbrains.annotations.Nullable;

final class RocketTransfer {
    private static final int LANDING_RETRY_TICKS = 20;
    private static final int TRACKING_STEPS = 200;
    static final int DOCK_WAIT = 1200;
    private static final Map<ServerPlayer, Shown> SENT_EARLY = new WeakHashMap<>();

    private RocketTransfer() {}

    static void enterSpaceFlight(RocketEntity rocket, ServerLevel level) {
        GalaxyData galaxy = GalaxyData.get(level.getServer());
        Planet origin = galaxy.planet(level);
        Station station = null;
        if (origin.id == GalaxyData.SPACE_ID) {
            station = StationLogic.at(galaxy, rocket.level(), rocket.blockPosition());
            origin = station == null ? null : galaxy.planets.get(station.orbitPlanet);
        }
        if (origin == null || !(rocket.getFirstPassenger() instanceof Player)) {
            rocket.freeLaunch = false;
            abortTransfer(rocket, level);
            return;
        }
        if (rocket.guidedFlight) {
            Planet target = galaxy.planets.get(rocket.structure.destination);
            Component error = target == null
                    ? null
                    : RocketLaunch.route(
                                    galaxy,
                                    galaxy.planet(level),
                                    station,
                                    target,
                                    rocket.structure.stationId,
                                    rocket.structure.guidance,
                                    AdvancedRocketryConfig.travelWithinStarSystem())
                            .error();
            if (target == null || error != null) {
                if (error != null) explainReturn(rocket, error.copy().withStyle(ChatFormatting.RED), error);
                rocket.freeLaunch = rocket.guidedFlight = false;
                abortTransfer(rocket, level);
                return;
            }
        }
        FlightOwnership.Move move = null;
        ServerLevel destination = PlanetRuntime.create(level.getServer(), galaxy.planets.get(GalaxyData.SPACE_ID));
        // Physical ships stay above the station construction space; navigation has its own coordinates.
        Vec3 location = new Vec3(rocket.getX(), Math.max(1024, AdvancedRocketryConfig.orbitHeight()), rocket.getZ());
        if (FlightOwnership.protects(rocket)) {
            BlockPos slot = FlightSlots.allocate(rocket, destination);
            if (slot == null) {
                tellPilot(rocket, "message.adv_rocketry.rocket.no_free_flight_slot");
                rocket.freeLaunch = false;
                abortTransfer(rocket, level);
                return;
            }
            location = Vec3.atBottomCenterOf(slot);
            move = FlightOwnership.begin(rocket, level);
            if (move == null) {
                rocket.freeLaunch = false;
                abortTransfer(rocket, level);
                return;
            }
        }
        CompoundTag deployment = move == null ? null : FlightOwnership.deployment(rocket, level);
        int deployed = SatelliteLogic.deployCargo(level, rocket.structure, rocket.blockPosition())
                + StationLogic.deployCargo(level, rocket.structure, rocket.blockPosition());
        if (deployed > 0) TransferSaves.cargoDeployed(rocket);
        rocket.navigation = move == null
                ? SpaceNavigation.launch(origin, galaxy)
                : OrbitalMotion.launch(
                        origin, galaxy, level.getServer().overworld().getGameTime());
        if (move != null) {
            long now = level.getServer().overworld().getGameTime();
            if (galaxy.planet(level).id == origin.id)
                OrbitalMotion.startOver(
                        rocket.navigation,
                        galaxy,
                        now,
                        level.environmentAttributes().getValue(EnvironmentAttributes.SUN_ANGLE, rocket.position())
                                / 360);
            else if (station != null) OrbitalMotion.startBeside(rocket.navigation, galaxy, now, station.id);
            NearbyShips.keepApart(rocket, level.getServer(), OrbitalMotion.outward(rocket.navigation, galaxy, now));
            OrbitalMotion.faceAbove(rocket.navigation, rocket.getYRot(), galaxy, now);
        }
        if (rocket.guidedFlight && move != null) rocket.navigation.route = route(rocket, galaxy, origin, station);
        rocket.freeLaunch = rocket.guidedFlight = false;
        rocket.sync(RocketEntity.NAVIGATION, rocket.navigation.save());
        rocket.sync(RocketEntity.FLIGHT, 3);
        destination.getChunkAt(BlockPos.containing(location));
        ChunkPos departure = rocket.chunkPosition();
        rocket.transit.release();
        Entity transferred = rocket.teleport(
                new TeleportTransition(destination, location, Vec3.ZERO, 0, 0, TeleportTransition.PLACE_PORTAL_TICKET));
        RocketEntity owner = rocket;
        if (move != null) {
            transferred = move.commit(transferred, deployed > 0 ? deployment : null);
            owner = move.owner();
        }
        if (transferred instanceof RocketEntity moved) {
            showToRiders(moved);
            moved.transit.update();
            TransferSaves.request(level, departure, moved);
        } else {
            owner.freeLaunch = false;
            owner.navigation = null;
            owner.sync(RocketEntity.NAVIGATION, new CompoundTag());
            abortTransfer(owner, level);
        }
    }

    private static SpaceNavigation.Route route(
            RocketEntity rocket, GalaxyData galaxy, Planet origin, @Nullable Station home) {
        boolean docks = rocket.structure.destination == GalaxyData.SPACE_ID;
        Station station = docks ? galaxy.stations.get(rocket.structure.stationId) : null;
        return new SpaceNavigation.Route(
                origin.id,
                home == null ? 0 : home.id,
                station == null ? rocket.structure.destination : station.orbitPlanet,
                docks ? rocket.structure.stationId : 0,
                false);
    }

    static void autopilotTurned(RocketEntity rocket, SpaceNavigation.Route before) {
        rocket.overridePlanet = Integer.MIN_VALUE;
        rocket.navigation.waited = 0;
        if (rocket.navigation.route == null) {
            explainReturn(
                    rocket,
                    Component.translatable("message.adv_rocketry.rocket.autopilot_off"),
                    Component.translatable("message.adv_rocketry.rocket.autopilot_has_nowhere_to_go"));
            return;
        }
        if (before.returning()) return;
        if (before.station() == 0)
            explainReturn(
                    rocket,
                    Component.translatable("message.adv_rocketry.rocket.autopilot_turning_back"),
                    Component.translatable("message.adv_rocketry.rocket.turned_back_planet_unavailable"));
        else
            explainReturn(
                    rocket,
                    Component.translatable("message.adv_rocketry.rocket.autopilot_turning_back"),
                    Texts.translate("message.adv_rocketry.rocket.turned_back_station_unavailable", before.station()));
    }

    static void autopilotWaits(RocketEntity rocket, ServerLevel level) {
        SpaceNavigation ship = rocket.navigation;
        if (++ship.waited < DOCK_WAIT) return;
        ship.waited = 0;
        Station station = GalaxyData.get(level.getServer()).stations.get(ship.route.dock());
        boolean linked = rocket.overridePlanet == rocket.structure.destination;
        if (!ship.route.returning() && station != null)
            explainReturn(
                    rocket,
                    station,
                    linked
                            ? "message.adv_rocketry.rocket.turned_back_linked_spot_taken"
                            : "message.adv_rocketry.rocket.turned_back_waited_for_pad");
        if (!ship.route.returning() && ship.route.dock() == 0)
            explainReturn(
                    rocket,
                    Component.translatable("message.adv_rocketry.rocket.autopilot_turning_back"),
                    Component.translatable(
                            linked
                                    ? "message.adv_rocketry.rocket.turned_back_linked_ground_taken"
                                    : "message.adv_rocketry.rocket.turned_back_could_not_land"));
        rocket.overridePlanet = Integer.MIN_VALUE;
        ship.route = ship.route.back();
    }

    static void transfer(RocketEntity rocket, ServerLevel level) {
        transfer(rocket, level, AdvancedRocketryConfig.travelWithinStarSystem());
    }

    static void transfer(RocketEntity rocket, ServerLevel level, boolean withinStarSystem) {
        GalaxyData galaxy = GalaxyData.get(level.getServer());
        Planet target = galaxy.planets.get(rocket.structure.destination);
        if (target == null) {
            abortTransfer(rocket, level);
            return;
        }
        boolean guarded = rocket.navigation != null && FlightOwnership.tracks(rocket);
        LandingSites landings = guarded ? FlightOwnership.of(level.getServer()).landings : null;
        int now = level.getServer().getTickCount();
        if (guarded && landings.waiting(rocket, now)) {
            hold(rocket);
            return;
        }
        if (rocket.navigation != null && !guarded && now < rocket.landingRetry) {
            hold(rocket);
            return;
        }
        int source = galaxy.planet(level).id;
        double x = rocket.getX(), z = rocket.getZ();
        Station station = null;
        if (target.id == GalaxyData.SPACE_ID) {
            station = galaxy.stations.get(rocket.structure.stationId);
            Component error = rocket.navigation != null
                    ? null
                    : RocketLaunch.route(
                                    galaxy,
                                    galaxy.planet(level),
                                    StationLogic.at(galaxy, level, rocket.blockPosition()),
                                    target,
                                    rocket.structure.stationId,
                                    rocket.structure.guidance,
                                    withinStarSystem)
                            .error();
            if (station == null || error != null) {
                if (error != null) explainReturn(rocket, error.copy().withStyle(ChatFormatting.RED), error);
                abortTransfer(rocket, level);
                return;
            }
        }
        if (station != null || rocket.navigation != null) {
            Vec3 anchor = anchor(rocket, station, target.id);
            x = anchor.x;
            z = anchor.z;
        }
        ServerLevel destination = PlanetRuntime.create(level.getServer(), target);
        LandingSites.Site site = guarded ? landings.choose(rocket, destination, station, x, z, now) : null;
        if (guarded && site == null) {
            tellPilot(rocket, "message.adv_rocketry.rocket.waiting_for_a_landing_site");
            hold(rocket);
            return;
        }
        BlockPos arrivalPad = station == null || guarded
                ? null
                : LandingPadLogic.arrivalPad(
                        destination, station, rocket.selectedLandingPad(rocket.structure.stationId), rocket);
        if (rocket.overridePlanet == target.id) {
            x = rocket.overrideX;
            z = rocket.overrideZ;
            arrivalPad = null;
        } else if (guarded) {
            x = site.x();
            z = site.z();
            arrivalPad = site.pad();
        } else if (arrivalPad != null) {
            x = arrivalPad.getX() + .5;
            z = arrivalPad.getZ() + .5;
        }
        if (station != null && !guarded && arrivalPad == null && !LandingPadLogic.roomFor(destination, x, z, rocket)) {
            if (rocket.navigation != null) {
                rocket.landingRetry = now + LANDING_RETRY_TICKS;
                tellPilot(rocket, "message.adv_rocketry.rocket.waiting_for_a_landing_site");
                hold(rocket);
                return;
            }
            String reason = rocket.overridePlanet == target.id
                    ? "message.adv_rocketry.rocket.turned_back_linked_spot_taken"
                    : station.landingPads.isEmpty()
                            ? "message.adv_rocketry.rocket.turned_back_no_landing_pad"
                            : "message.adv_rocketry.rocket.turned_back_landing_pads_taken";
            explainReturn(rocket, station, reason);
            abortTransfer(rocket, level);
            return;
        }
        int top = station == null
                ? rocket.findLandingHeight(destination, x, z)
                : rocket.findLandingHeight(destination, x, z, station.y + 1);
        if (arrivalPad != null) top = Math.max(top, arrivalPad.getY() + 1);
        destination.getChunkAt(BlockPos.containing(x, top, z));
        FlightOwnership.Move move = null;
        if (guarded) {
            move = FlightOwnership.begin(rocket, level);
            if (move == null) {
                hold(rocket);
                return;
            }
        }
        long requested = rocket.structure.stationId;
        rocket.structure.destination = source;
        if (rocket.navigation != null && rocket.navigation.route != null) {
            SpaceNavigation.Route route = rocket.navigation.route;
            if (route.returning()) {
                rocket.structure.destination = route.station() == 0 ? route.planet() : GalaxyData.SPACE_ID;
                rocket.structure.stationId = route.station();
            } else rocket.structure.destination = route.home() == 0 ? route.origin() : GalaxyData.SPACE_ID;
        }
        int linkedPlanet = rocket.overridePlanet;
        rocket.overridePlanet = Integer.MIN_VALUE;
        rocket.landingY = top;
        rocket.verticalSpeed = -.1;
        rocket.sync(RocketEntity.FLIGHT, 2);
        SpaceNavigation previousNavigation = rocket.navigation;
        rocket.navigation = null;
        rocket.sync(RocketEntity.NAVIGATION, new CompoundTag());
        boolean flat = previousNavigation != null
                && station == null
                && AdvancedRocketryConfig.seamlessCrewedLaunches()
                && rocket.getFirstPassenger() instanceof Player;
        rocket.sync(RocketEntity.TILT, flat ? RocketAttitude.FLAT : 0f);
        ChunkPos departure = rocket.chunkPosition();
        rocket.transit.release();
        Entity transferred = rocket.teleport(new TeleportTransition(
                destination,
                new Vec3(x, top + (target.id == GalaxyData.SPACE_ID ? 100 : 200), z),
                Vec3.ZERO,
                flat ? rocket.getYRot() : 0,
                0,
                TeleportTransition.PLACE_PORTAL_TICKET));
        RocketEntity owner = rocket;
        if (move != null) {
            transferred = move.commit(transferred, null);
            owner = move.owner();
        }
        if (transferred == null) {
            owner.structure.destination = target.id;
            owner.structure.stationId = requested;
            if (previousNavigation == null) abortTransfer(owner, level);
            else {
                owner.overridePlanet = linkedPlanet;
                owner.navigation = previousNavigation;
                owner.navigation.velocity = Vec3.ZERO;
                owner.sync(RocketEntity.NAVIGATION, owner.navigation.save());
                owner.sync(RocketEntity.FLIGHT, 3);
                owner.transit.update();
            }
        } else if (transferred instanceof RocketEntity arriving) {
            showToRiders(arriving);
            if (destination != level && FlightApproach.seamless(arriving)) arriving.arrivalWait.begin(arriving);
            arriving.transit.update();
            if (GalaxyData.LUNA.equals(target.location)) {
                boolean first = !galaxy.reachedMoon;
                boolean playerArrived = false;
                for (Entity passenger : arriving.getPassengers())
                    if (passenger instanceof ServerPlayer player) {
                        playerArrived = true;
                        AdvancementLogic.grant(player, Milestone.MOON_LANDING);
                        if (first) AdvancementLogic.grant(player, Milestone.FIRST_MOON_LANDING);
                    }
                if (playerArrived) {
                    galaxy.reachedMoon = true;
                    galaxy.setDirty();
                }
            }
            TransferSaves.request(level, departure, arriving);
        }
    }

    private static void showToRiders(RocketEntity rocket) {
        if (!(rocket.level() instanceof ServerLevel level)) return;
        if (rocket.getPassengers().stream().noneMatch(ServerPlayer.class::isInstance)) return;
        LevelChunk chunk = level.getChunkAt(rocket.blockPosition());
        var chunks = level.getChunkSource().chunkMap;
        for (int step = 0; step < TRACKING_STEPS && !chunks.entityMap.containsKey(rocket.getId()); step++)
            if (!level.getChunkSource().pollTask()) break;
        var tracked = chunks.entityMap.get(rocket.getId());
        if (tracked == null) return;
        boolean ready = chunks.getChunkToSend(chunk.getPos().pack()) != null;
        for (Entity passenger : rocket.getPassengers()) {
            if (!(passenger instanceof ServerPlayer player)) continue;
            if (ready) SENT_EARLY.remove(player);
            else SENT_EARLY.put(player, new Shown(level.dimension(), chunk.getPos()));
            send(player, level, chunk);
            tracked.updatePlayer(player);
            player.connection.send(new ClientboundSetPassengersPacket(rocket));
        }
    }

    static void watched(ChunkWatchEvent.Watch event) {
        ServerPlayer player = event.getPlayer();
        Shown shown = SENT_EARLY.get(player);
        if (shown == null) return;
        if (!shown.level.equals(event.getLevel().dimension())) SENT_EARLY.remove(player);
        else if (shown.chunk.equals(event.getPos())) {
            SENT_EARLY.remove(player);
            send(player, event.getLevel(), event.getChunk());
        }
    }

    private static void send(ServerPlayer player, ServerLevel level, LevelChunk chunk) {
        player.connection.chunkSender.pendingChunks.remove(chunk.getPos().pack());
        PlayerChunkSender.sendChunk(player.connection, level, chunk);
    }

    private record Shown(ResourceKey<Level> level, ChunkPos chunk) {}

    static Vec3 anchor(RocketEntity rocket, @Nullable Station station, int planet) {
        SpaceNavigation.Landing marked = rocket.navigation == null ? null : rocket.navigation.landing;
        if (station == null && marked != null && marked.planet() == planet) return new Vec3(marked.x(), 0, marked.z());
        return station == null
                ? new Vec3(rocket.launchX, 0, rocket.launchZ)
                : new Vec3(station.x + rocket.structure.width / 2d, 0, station.z + rocket.structure.depth / 2d);
    }

    static void hold(RocketEntity rocket) {
        rocket.navigation.velocity = Vec3.ZERO;
        rocket.sync(RocketEntity.NAVIGATION, rocket.navigation.save());
    }

    static void tellPilot(RocketEntity rocket, String message) {
        if (rocket.getFirstPassenger() instanceof Player pilot)
            pilot.sendOverlayMessage(Component.translatable(message));
    }

    private static void explainReturn(RocketEntity rocket, Station station, String reason) {
        Component error = Texts.translate("message.adv_rocketry.rocket.no_room_to_land", station.id)
                .withStyle(ChatFormatting.RED);
        explainReturn(rocket, error, Texts.translate(reason, station.id));
    }

    private static void explainReturn(RocketEntity rocket, Component error, Component reason) {
        for (Entity passenger : rocket.getPassengers())
            if (passenger instanceof ServerPlayer player) {
                player.sendOverlayMessage(error);
                player.sendSystemMessage(reason);
            }
    }

    static void sendHome(RocketEntity rocket, ServerLevel level) {
        GalaxyData galaxy = GalaxyData.get(level.getServer());
        Planet home = galaxy.planets.get(
                rocket.navigation.route == null ? rocket.launchPlanet : rocket.navigation.route.origin());
        if (home == null || home.id == GalaxyData.SPACE_ID || !home.landable())
            home = galaxy.planets.get(rocket.navigation.reference);
        if (home == null || !home.landable()) home = galaxy.planets.get(GalaxyData.EARTH_ID);
        rocket.navigation.route = null;
        rocket.navigation.landing = null;
        rocket.overridePlanet = Integer.MIN_VALUE;
        rocket.structure.destination = home.id;
        LandingSites landings = FlightOwnership.of(level.getServer()).landings;
        LandingSites.Site site = landings.choose(
                rocket,
                PlanetRuntime.create(level.getServer(), home),
                null,
                rocket.launchX,
                rocket.launchZ,
                level.getServer().getTickCount());
        landings.release(rocket.getUUID());
        if (site != null) {
            rocket.launchX = site.x();
            rocket.launchZ = site.z();
        }
        transfer(rocket, level);
    }

    static void abortTransfer(RocketEntity rocket, ServerLevel level) {
        rocket.overridePlanet = Integer.MIN_VALUE;
        rocket.landingY = rocket.findLandingHeight(level);
        rocket.verticalSpeed = 0;
        rocket.sync(RocketEntity.FLIGHT, 2);
        rocket.transit.update();
    }
}
