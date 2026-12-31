package advRocketry.rocket;

import advRocketry.AdvancedRocketryConfig;
import advRocketry.orbit.AsteroidCatalog;
import advRocketry.orbit.AsteroidChipItem;
import advRocketry.orbit.GasMission;
import advRocketry.orbit.LandingPadLogic;
import advRocketry.orbit.LinkerItem;
import advRocketry.orbit.OrbitalRegistry;
import advRocketry.orbit.Station;
import advRocketry.orbit.StationLogic;
import advRocketry.orbit.StationRecovery;
import advRocketry.space.AdvancementLogic;
import advRocketry.space.GalaxyData;
import advRocketry.space.Milestone;
import advRocketry.space.Planet;
import advRocketry.util.Texts;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

final class RocketLaunch {
    private RocketLaunch() {}

    record Route(@Nullable Component error, Planet body) {
        private static Route refused(Planet body, String key) {
            return new Route(Component.translatable(key), body);
        }
    }

    /** Checks a guided flight; a station target counts as the planet it orbits. */
    static Route route(
            GalaxyData galaxy,
            Planet current,
            @Nullable Station launchStation,
            Planet target,
            long stationId,
            RocketPartStats.Guidance guidance,
            boolean withinStarSystem) {
        Planet origin = launchStation == null ? current : galaxy.planets.get(launchStation.orbitPlanet);
        Station targetStation = null;
        if (target.id == GalaxyData.SPACE_ID) {
            targetStation = StationLogic.target(galaxy, current.id, stationId, withinStarSystem);
            if (targetStation == null || targetStation == launchStation)
                return Route.refused(
                        origin,
                        withinStarSystem
                                ? "message.adv_rocketry.rocket.the_target_station_is_not_available"
                                : "message.adv_rocketry.rocket.no_space_station_orbits_this_planet");
        }
        Planet body = targetStation == null ? target : galaxy.planets.get(targetStation.orbitPlanet);
        if (origin == null || body == null || body.star != origin.star)
            return Route.refused(
                    body == null ? target : body,
                    "message.adv_rocketry.rocket.interstellar_travel_requires_a_warp_capable");
        if (!guidance.allows(origin, body, galaxy.planets::get))
            return Route.refused(body, "message.adv_rocketry.rocket.destination_is_beyond_guidance_range");
        boolean standard = targetStation != null
                ? launchStation == null && targetStation.orbits(current.id)
                : launchStation != null
                        || target.id == current.id
                        || target.parent == current.id
                        || current.parent == target.id
                        || target.parent >= 0 && target.parent == current.parent;
        if (!standard && !withinStarSystem)
            return Route.refused(body, "message.adv_rocketry.rocket.this_flight_requires_a_trans_body");
        return new Route(null, body);
    }

    static boolean begin(RocketEntity rocket, @Nullable Player pilot) {
        if (!(rocket.level() instanceof ServerLevel level) || rocket.flight() != 0) return false;
        rocket.overridePlanet = Integer.MIN_VALUE;
        GalaxyData galaxy = GalaxyData.get(level.getServer());
        ItemStack guidance = rocket.guidanceChip();
        LandingPadLogic.Target guidanceTarget = GuidanceComputer.route(level, guidance, rocket.blockPosition());
        if (guidanceTarget == null
                && (guidance.is(OrbitalRegistry.SATELLITE_CHIP.get()) || guidance.getItem() instanceof LinkerItem)) {
            if (pilot != null)
                pilot.sendOverlayMessage(
                        Component.translatable("message.adv_rocketry.rocket.guidance_target_is_not_available"));
            return false;
        }
        if (guidanceTarget != null) {
            rocket.structure.destination = guidanceTarget.planet();
            rocket.structure.stationId = guidanceTarget.stationId();
        }
        LandingPadLogic.Target padTarget = guidance.getItem() instanceof LinkerItem
                        || guidanceTarget != null
                                && GuidanceComputer.hasReturnLocation(guidance, guidanceTarget.planet())
                ? guidanceTarget
                : LandingPadLogic.override(level, rocket.blockPosition(), galaxy);
        if (padTarget != null) {
            rocket.structure.destination = padTarget.planet();
            rocket.structure.stationId = padTarget.stationId();
            rocket.syncShip();
        }
        Planet current = galaxy.planet(level), target = galaxy.planets.get(rocket.structure.destination);
        ItemStack asteroidChip = rocket.miningChip();
        boolean mining = asteroidChip != null && rocket.structure.drillingPower > 0 && rocket.structure.seats == 0;
        boolean free = AdvancedRocketryConfig.experimentalSpaceFlight()
                && pilot != null
                && rocket.structure.seats > 0
                && rocket.emptyGuidance()
                && padTarget == null;
        Station launchStation = current.id == GalaxyData.SPACE_ID
                ? StationLogic.at(galaxy, rocket.level(), rocket.blockPosition())
                : null;
        Planet effectiveCurrent = launchStation == null ? current : galaxy.planets.get(launchStation.orbitPlanet);
        boolean gasMission = launchStation != null
                && effectiveCurrent != null
                && effectiveCurrent.gasGiant
                && rocket.structure.intakePower > 0
                && rocket.structure.seats == 0;
        boolean guided = !free && !mining && !gasMission;
        Route route = guided
                        && target != null
                        && target.landable()
                        && (current.id != GalaxyData.SPACE_ID || launchStation != null)
                ? route(
                        galaxy,
                        current,
                        launchStation,
                        target,
                        rocket.structure.stationId,
                        rocket.structure.guidance,
                        AdvancedRocketryConfig.travelWithinStarSystem())
                : null;
        Planet destinationBody = route != null
                ? route.body()
                : target != null && target.id == GalaxyData.SPACE_ID ? effectiveCurrent : target;
        Component error = null;
        if (rocket.deployable && !gasMission)
            error = Component.translatable("message.adv_rocketry.rocket.deployable_rockets_require_a_gas_giant");
        else if (gasMission && !GasMission.possible(level, rocket))
            error = Component.translatable("message.adv_rocketry.rocket.gas_mission_needs_an_intake_fluid");
        else if (mining
                && !gasMission
                && AsteroidCatalog.get(
                                rocket.level().registryAccess(),
                                AsteroidChipItem.target(asteroidChip).type())
                        == null)
            error = Component.translatable("message.adv_rocketry.rocket.the_asteroid_chip_names_an_unknown");
        else if (guided && (target == null || !target.landable()))
            error = Component.translatable("message.adv_rocketry.rocket.choose_a_landable_planet_in_the");
        else if (current.id == GalaxyData.SPACE_ID && launchStation == null)
            error = Component.translatable("message.adv_rocketry.rocket.rocket_must_launch_from_a_space");
        else if (route != null && route.error() != null) error = route.error();
        if (rocket.propellant > 0) {
            rocket.updateNuclearThrust();
            if (error == null
                    && AdvancedRocketryConfig.rocketsRequireFuel()
                    && RocketFuelRegistry.multiplier(rocket.structure.fuel, rocket.primaryFluid) <= 0)
                error = Component.translatable(
                        "message.adv_rocketry.rocket_structure.rocket_tank_contains_an_unconfigured_fuel");
        }
        if (error == null
                && rocket.structure.fuel == RocketPartBlock.Fuel.NUCLEAR
                && rocket.propellant > 0
                && rocket.structure.acceleration(rocket.deployable ? 1f : current.gravity) <= 0)
            error = Component.translatable("message.adv_rocketry.rocket_assembly.thrust_must_exceed_rocket_mass_under");
        int transferHeight = (launchStation == null
                        ? AdvancedRocketryConfig.orbitHeight()
                        : AdvancedRocketryConfig.stationClearanceHeight())
                + (gasMission || free ? 0 : RocketTrajectory.injectionBurn(effectiveCurrent, destinationBody, mining));
        int needed = gasMission
                ? rocket.structure.capacityPoints()
                : rocket.structure.requiredFuel((int) rocket.getY(), current.gravity, transferHeight);
        if (error == null && AdvancedRocketryConfig.rocketsRequireFuel() && !rocket.enoughFuel(needed))
            error = Texts.translate(
                    "message.adv_rocketry.rocket.insufficient_propellant_for_orbit_requires_mb",
                    RocketFuelRegistry.amount(
                            rocket.structure.fuel,
                            RocketFuelRegistry.cost(needed, rocket.structure.fuel, rocket.primaryFluid)));
        if (error != null) {
            if (pilot != null) pilot.sendOverlayMessage(error);
            return false;
        }
        if (guidance.is(OrbitalRegistry.STATION_CHIP.get()) && rocket.structure.destination == GalaxyData.SPACE_ID) {
            int selectedDestination = rocket.structure.destination;
            long selectedStation = rocket.structure.stationId;
            if (pilot != null) StationRecovery.claim(galaxy, selectedStation, pilot.getUUID());
            GuidanceComputer.rememberDeparture(level, guidance, rocket.blockPosition());
            rocket.setGuidanceChip(guidance);
            rocket.structure.destination = selectedDestination;
            rocket.structure.stationId = selectedStation;
        }
        rocket.verticalSpeed = 0;
        rocket.guidedFlight = guided
                && pilot != null
                && rocket.getFirstPassenger() == pilot
                && (guidanceTarget != null || padTarget != null)
                && Autopilot.takes(
                        rocket,
                        level,
                        effectiveCurrent,
                        route == null ? null : route.body(),
                        launchStation != null || target.id == GalaxyData.SPACE_ID);
        rocket.freeLaunch = free || rocket.guidedFlight;
        rocket.sync(RocketEntity.ASTEROID_RCS, false);
        rocket.asteroidVelocity = Vec3.ZERO;
        if (padTarget != null) {
            rocket.overridePlanet = padTarget.planet();
            rocket.overrideX = padTarget.x();
            rocket.overrideZ = padTarget.z();
        }
        rocket.transferHeight = transferHeight;
        rocket.launchPlanet =
                rocket.freeLaunch ? GalaxyData.get(level.getServer()).planet(level).id : Integer.MIN_VALUE;
        rocket.launchX = rocket.getX();
        rocket.launchY = rocket.getY();
        rocket.launchZ = rocket.getZ();
        rocket.horizontalSpeed = 0;
        rocket.sync(RocketEntity.COASTING, rocket.deployable);
        rocket.sync(RocketEntity.FLIGHT, 1);
        rocket.transit.update();
        if (AdvancedRocketryConfig.launchBlockDestruction() && !rocket.deployable)
            RocketScorch.scorch(level, rocket.blockPosition().below(), rocket.structure.thrust);
        for (Entity passenger : rocket.getPassengers())
            if (passenger instanceof ServerPlayer player) AdvancementLogic.grant(player, Milestone.ROCKET_LAUNCH);
        return true;
    }
}
