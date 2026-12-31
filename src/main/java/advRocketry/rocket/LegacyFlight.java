package advRocketry.rocket;

import advRocketry.AdvancedRocketryConfig;
import advRocketry.orbit.GasMission;
import advRocketry.orbit.MiningMission;
import advRocketry.orbit.OrbitalRegistry;
import advRocketry.orbit.SatelliteLogic;
import advRocketry.orbit.StationLogic;
import advRocketry.space.GalaxyData;
import advRocketry.space.TerrainType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

final class LegacyFlight {
    private LegacyFlight() {}

    static void tick(RocketEntity rocket, ServerLevel level) {
        if (rocket.flight() == 3 && rocket.navigation != null) {
            if (++rocket.inputAge > 10 || !(rocket.getFirstPassenger() instanceof Player)) rocket.clearControls();
            GalaxyData galaxy = GalaxyData.get(level.getServer());
            long now = level.getServer().overworld().getGameTime();
            SpaceNavigation.Arrival arrival;
            SpaceNavigation.Route route = rocket.navigation.route;
            if (rocket.navigation.orbital)
                arrival = OrbitalMotion.tick(
                        rocket.navigation,
                        galaxy,
                        now,
                        rocket.orbitalInput,
                        rocket.getFirstPassenger() instanceof Player);
            else {
                rocket.navigation.move(rocket.forwardInput, rocket.turnInput, rocket.verticalInput);
                arrival = rocket.navigation.navigate(galaxy, now);
            }
            if (route != null && !route.equals(rocket.navigation.route)) RocketTransfer.autopilotTurned(rocket, route);
            if (rocket.navigation.orbital) ReentryHazard.tick(rocket, now, arrival != null);
            rocket.setYRot(rocket.navigation.yaw);
            rocket.navigation.fuel = FlightInstruments.fuel(rocket);
            rocket.sync(RocketEntity.NAVIGATION, rocket.navigation.save());
            FlightApproach.tick(rocket, level);
            if (rocket.navigation.orbital
                    && !FlightOwnership.of(level.getServer()).approaches.ready(rocket, level, arrival)) return;
            if (arrival != null) {
                rocket.structure.destination = arrival.station() == 0 ? arrival.planet() : GalaxyData.SPACE_ID;
                if (rocket.navigation.route == null || arrival.station() != 0)
                    rocket.structure.stationId = arrival.station();
                rocket.transfer(level);
                if (rocket.level() == level && rocket.flight() == 3 && rocket.navigation != null) {
                    if (rocket.navigation.route != null) RocketTransfer.autopilotWaits(rocket, level);
                }
            }
            return;
        }
        if (rocket.flight() == 0 && rocket.asteroidRcs()) {
            if (GalaxyData.get(level.getServer()).planet(level).terrain != TerrainType.ASTEROID) {
                rocket.sync(RocketEntity.ASTEROID_RCS, false);
                rocket.asteroidVelocity = Vec3.ZERO;
                return;
            }
            if (++rocket.inputAge > 10 || !(rocket.getFirstPassenger() instanceof Player))
                rocket.forwardInput = rocket.turnInput = rocket.verticalInput = 0;
            rocket.setYRot((rocket.getYRot() + rocket.turnInput * 5) % 360);
            double angle = Math.toRadians(rocket.getYRot());
            rocket.asteroidVelocity = rocket.asteroidVelocity
                    .add(
                            -Math.sin(angle) * rocket.forwardInput * .02,
                            rocket.verticalInput * .02,
                            Math.cos(angle) * rocket.forwardInput * .02)
                    .scale(.9);
            rocket.noPhysics = false;
            BlockPos earlier = rocket.blockPosition();
            rocket.move(MoverType.SELF, rocket.asteroidVelocity);
            if (!rocket.chunkPosition().equals(ChunkPos.containing(earlier))) rocket.asteroidPath.add(earlier);
            rocket.noPhysics = true;
            if (rocket.horizontalCollision) rocket.asteroidVelocity = new Vec3(0, rocket.asteroidVelocity.y, 0);
            if (rocket.verticalCollision)
                rocket.asteroidVelocity = new Vec3(rocket.asteroidVelocity.x, 0, rocket.asteroidVelocity.z);
            return;
        }
        if (rocket.flight() == 1) {
            if (rocket.propellant > 0) rocket.updateNuclearThrust();
            if (rocket.deployable) {
                tickDeployable(rocket, level);
                return;
            }
            FlightApproach.tick(rocket, level);
            float gravity = GalaxyData.get(level.getServer()).planet(level).gravity;
            double acceleration = rocket.structure.acceleration(gravity);
            if (rocket.structure.fuel == RocketPartBlock.Fuel.NUCLEAR && acceleration <= 0
                    || AdvancedRocketryConfig.rocketsRequireFuel() && !rocket.burnFuel(rocket.structure.consumption)) {
                rocket.landingY = rocket.findLandingHeight(level);
                rocket.verticalSpeed = 0;
                rocket.sync(RocketEntity.FLIGHT, 2);
                return;
            }
            rocket.verticalSpeed += acceleration;
            double previousY = rocket.getY();
            rocket.setPos(rocket.getX(), previousY + rocket.verticalSpeed, rocket.getZ());
            if (rocket.freeLaunch && AdvancedRocketryConfig.seamlessCrewedLaunches())
                rocket.tiltForAscent(level, previousY);
            if (rocket.getY() >= rocket.transferHeight) {
                if (rocket.guidanceChip().is(OrbitalRegistry.SATELLITE_CHIP.get())) {
                    if (SatelliteLogic.recoverCargo(level, rocket.structure, rocket.guidanceChip()))
                        TransferSaves.cargoDeployed(rocket);
                    rocket.abortTransfer(level);
                    return;
                }
                if (rocket.guidedFlight && !FlightOwnership.protects(rocket))
                    rocket.freeLaunch = rocket.guidedFlight = false;
                if (rocket.freeLaunch) {
                    rocket.enterSpaceFlight(level);
                    return;
                }
                if (rocket.structure.intakePower > 0 && GasMission.begin(level, rocket)) {
                    rocket.leaveForMission(level);
                    return;
                }
                ItemStack chip = rocket.miningChip();
                if (chip != null && rocket.structure.drillingPower > 0 && rocket.structure.seats == 0) {
                    if (MiningMission.begin(level, rocket, chip)) {
                        rocket.leaveForMission(level);
                        return;
                    }
                }
                if (SatelliteLogic.deployCargo(level, rocket.structure, rocket.blockPosition())
                                + StationLogic.deployCargo(level, rocket.structure, rocket.blockPosition())
                        > 0) TransferSaves.cargoDeployed(rocket);
                rocket.transfer(level);
            }
        } else if (rocket.flight() == 2) {
            if (rocket.deployable) {
                tickDeployableReturn(rocket);
                return;
            }
            float previousTilt = rocket.synced(RocketEntity.TILT);
            rocket.tiltForLanding(level);
            rocket.verticalSpeed = Math.max(-1, rocket.verticalSpeed - .02);
            if (rocket.poweredLanding)
                rocket.verticalSpeed =
                        Math.max(rocket.verticalSpeed, -RocketAttitude.landingSpeed(rocket.getY() - rocket.landingY));
            double next = rocket.clearDescent(
                    level, previousTilt, Math.max(rocket.landingY, rocket.getY() + rocket.verticalSpeed));
            rocket.setPos(rocket.getX(), next, rocket.getZ());
            if (next <= rocket.landingY) {
                if (AdvancedRocketryConfig.launchBlockDestruction())
                    RocketScorch.scorch(level, rocket.blockPosition().below(), rocket.structure.thrust);
                LandingFloatLogic.placeIfNeeded(
                        level,
                        rocket.getX(),
                        rocket.getZ(),
                        rocket.landingY,
                        rocket.structure.width,
                        rocket.structure.depth);
                rocket.verticalSpeed = 0;
                if (rocket.poweredLanding) {
                    rocket.poweredLanding = false;
                    rocket.uprightHeight = Double.NaN;
                    rocket.sync(RocketEntity.TILT, 0f);
                    rocket.setYRot(0);
                }
                rocket.sync(RocketEntity.FLIGHT, 0);
            }
        }
    }

    static void tickDeployable(RocketEntity rocket, ServerLevel level) {
        double clearance = 4d * rocket.structure.height;
        double dropped = rocket.launchY - rocket.getY();
        rocket.sync(RocketEntity.COASTING, dropped < clearance);
        if (dropped < clearance) {
            double speed =
                    .01 * (2.1 * rocket.structure.height - Math.abs(2d * rocket.structure.height - dropped) + .05);
            rocket.setPos(rocket.getX(), Math.max(rocket.launchY - clearance, rocket.getY() - speed), rocket.getZ());
            return;
        }
        double acceleration =
                rocket.structure.fuel == RocketPartBlock.Fuel.NUCLEAR ? rocket.structure.acceleration(1f) : .01;
        if (acceleration <= 0
                || AdvancedRocketryConfig.rocketsRequireFuel() && !rocket.burnFuel(rocket.structure.consumption)) {
            rocket.sync(RocketEntity.FLIGHT, 2);
            rocket.horizontalSpeed = 0;
            return;
        }
        rocket.horizontalSpeed += acceleration;
        rocket.setPos(
                rocket.getX() + rocket.forwardDirection.getStepX() * rocket.horizontalSpeed,
                rocket.getY(),
                rocket.getZ() + rocket.forwardDirection.getStepZ() * rocket.horizontalSpeed);
        if (rocket.position().distanceToSqr(new Vec3(rocket.launchX, rocket.launchY, rocket.launchZ)) > 128d * 128d) {
            if (GasMission.begin(level, rocket)) rocket.leaveForMission(level);
            else rocket.sync(RocketEntity.FLIGHT, 2);
        }
    }

    private static void tickDeployableReturn(RocketEntity rocket) {
        double dx = rocket.launchX - rocket.getX(), dz = rocket.launchZ - rocket.getZ();
        double distance = Math.hypot(dx, dz);
        rocket.sync(RocketEntity.COASTING, distance <= .01);
        if (distance > .01) {
            double step = Math.min(distance, distance * .01 + .01);
            rocket.setPos(rocket.getX() + dx / distance * step, rocket.getY(), rocket.getZ() + dz / distance * step);
        } else {
            double y = Math.min(rocket.launchY, rocket.getY() + .075);
            rocket.setPos(rocket.launchX, y, rocket.launchZ);
            if (y >= rocket.launchY) {
                rocket.horizontalSpeed = 0;
                rocket.verticalSpeed = 0;
                rocket.sync(RocketEntity.FLIGHT, 0);
            }
        }
    }
}
