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
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;

final class RocketTransfer {
    private static final int LANDING_RETRY_TICKS = 20;

    private RocketTransfer() {}

    static void enterSpaceFlight(RocketEntity rocket, ServerLevel level) {
        GalaxyData galaxy = GalaxyData.get(level.getServer());
        Planet origin = galaxy.planet(level);
        if (origin.id == GalaxyData.SPACE_ID) {
            Station station = StationLogic.at(galaxy, rocket.level(), rocket.blockPosition());
            origin = station == null ? null : galaxy.planets.get(station.orbitPlanet);
        }
        if (origin == null || !(rocket.getFirstPassenger() instanceof Player)) {
            rocket.freeLaunch = false;
            abortTransfer(rocket, level);
            return;
        }
        if (SatelliteLogic.deployCargo(level, rocket.structure, rocket.blockPosition())
                        + StationLogic.deployCargo(level, rocket.structure, rocket.blockPosition())
                > 0) TransferSaves.cargoDeployed(rocket);
        rocket.navigation = SpaceNavigation.launch(origin, galaxy);
        rocket.freeLaunch = false;
        rocket.sync(RocketEntity.NAVIGATION, rocket.navigation.save());
        rocket.sync(RocketEntity.FLIGHT, 3);
        ServerLevel destination = PlanetRuntime.create(level.getServer(), galaxy.planets.get(GalaxyData.SPACE_ID));
        // Physical ships stay above the station construction space; navigation has its own coordinates.
        Vec3 location = new Vec3(rocket.getX(), Math.max(1024, AdvancedRocketryConfig.orbitHeight()), rocket.getZ());
        destination.getChunkAt(BlockPos.containing(location));
        ChunkPos departure = rocket.chunkPosition();
        rocket.transit.release();
        Entity transferred = rocket.teleport(
                new TeleportTransition(destination, location, Vec3.ZERO, 0, 0, TeleportTransition.PLACE_PORTAL_TICKET));
        if (transferred instanceof RocketEntity moved) {
            moved.transit.update();
            TransferSaves.request(level, departure, moved);
        } else {
            rocket.navigation = null;
            rocket.sync(RocketEntity.NAVIGATION, new CompoundTag());
            abortTransfer(rocket, level);
        }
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
        int now = level.getServer().getTickCount();
        if (rocket.navigation != null && now < rocket.landingRetry) {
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
                if (error != null) explainReturn(rocket, error.copy(), error);
                abortTransfer(rocket, level);
                return;
            }
            x = station.x + rocket.structure.width / 2d;
            z = station.z + rocket.structure.depth / 2d;
        }
        if (rocket.navigation != null && target.id != GalaxyData.SPACE_ID) {
            x = rocket.launchX;
            z = rocket.launchZ;
        }
        ServerLevel destination = PlanetRuntime.create(level.getServer(), target);
        BlockPos arrivalPad = station == null
                ? null
                : LandingPadLogic.arrivalPad(
                        destination, station, rocket.selectedLandingPad(rocket.structure.stationId), rocket);
        if (rocket.overridePlanet == target.id) {
            x = rocket.overrideX;
            z = rocket.overrideZ;
            arrivalPad = null;
        } else if (arrivalPad != null) {
            x = arrivalPad.getX() + .5;
            z = arrivalPad.getZ() + .5;
        }
        if (station != null && arrivalPad == null && !LandingPadLogic.roomFor(destination, x, z, rocket)) {
            if (rocket.navigation != null) {
                rocket.landingRetry = now + LANDING_RETRY_TICKS;
                if (rocket.getFirstPassenger() instanceof ServerPlayer pilot)
                    pilot.sendOverlayMessage(
                            Component.translatable("message.adv_rocketry.rocket.waiting_for_a_landing_site"));
                hold(rocket);
                return;
            }
            String reason = rocket.overridePlanet == target.id
                    ? "message.adv_rocketry.rocket.turned_back_linked_spot_taken"
                    : station.landingPads.isEmpty()
                            ? "message.adv_rocketry.rocket.turned_back_no_landing_pad"
                            : "message.adv_rocketry.rocket.turned_back_landing_pads_taken";
            explainReturn(
                    rocket,
                    Texts.translate("message.adv_rocketry.rocket.no_room_to_land", station.id),
                    Texts.translate(reason, station.id));
            abortTransfer(rocket, level);
            return;
        }
        int top = station == null
                ? rocket.findLandingHeight(destination, x, z)
                : rocket.findLandingHeight(destination, x, z, station.y + 1);
        if (arrivalPad != null) top = Math.max(top, arrivalPad.getY() + 1);
        destination.getChunkAt(BlockPos.containing(x, top, z));
        rocket.structure.destination = source;
        rocket.overridePlanet = Integer.MIN_VALUE;
        rocket.landingY = top;
        rocket.verticalSpeed = -.1;
        rocket.sync(RocketEntity.FLIGHT, 2);
        SpaceNavigation previousNavigation = rocket.navigation;
        rocket.navigation = null;
        rocket.sync(RocketEntity.NAVIGATION, new CompoundTag());
        ChunkPos departure = rocket.chunkPosition();
        rocket.transit.release();
        Entity transferred = rocket.teleport(new TeleportTransition(
                destination,
                new Vec3(x, top + (target.id == GalaxyData.SPACE_ID ? 100 : 200), z),
                Vec3.ZERO,
                0,
                0,
                TeleportTransition.PLACE_PORTAL_TICKET));
        if (transferred == null) {
            rocket.structure.destination = target.id;
            if (previousNavigation == null) abortTransfer(rocket, level);
            else {
                rocket.navigation = previousNavigation;
                rocket.navigation.velocity = Vec3.ZERO;
                rocket.sync(RocketEntity.NAVIGATION, rocket.navigation.save());
                rocket.sync(RocketEntity.FLIGHT, 3);
                rocket.transit.update();
            }
        } else if (transferred instanceof RocketEntity arriving) {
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

    private static void hold(RocketEntity rocket) {
        rocket.navigation.velocity = Vec3.ZERO;
        rocket.sync(RocketEntity.NAVIGATION, rocket.navigation.save());
    }

    private static void explainReturn(RocketEntity rocket, MutableComponent summary, Component reason) {
        Component error = summary.withStyle(ChatFormatting.RED);
        for (Entity passenger : rocket.getPassengers())
            if (passenger instanceof ServerPlayer player) {
                player.sendOverlayMessage(error);
                player.sendSystemMessage(reason);
            }
    }

    static void abortTransfer(RocketEntity rocket, ServerLevel level) {
        rocket.overridePlanet = Integer.MIN_VALUE;
        rocket.landingY = rocket.findLandingHeight(level);
        rocket.verticalSpeed = 0;
        rocket.sync(RocketEntity.FLIGHT, 2);
        rocket.transit.update();
    }
}
