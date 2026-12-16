// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.orbit;

import advRocketry.multiblock.PlacedMultiblock;
import advRocketry.processing.PortBlockEntity;
import advRocketry.space.GalaxyData;
import advRocketry.util.RemoteChunks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.phys.AABB;

/** Original 9-by-10 tether frame, paired geostationary anchors and 50,000 FE transit. */
public final class SpaceElevatorLogic {
    private static final int TRAVEL_ENERGY = 50000;

    private SpaceElevatorLogic() {}

    /** The motor marks the tether axis in the data-driven frame definition. */
    public static BlockPos tetherBase(OrbitalBlockEntity controller) {
        var structure = PlacedMultiblock.of(controller, "space_elevator");
        BlockPos motor = structure == null ? null : structure.first('M');
        return motor == null ? controller.getBlockPos() : motor;
    }

    public static boolean complete(OrbitalBlockEntity controller) {
        return controller.spaceElevator() && PlacedMultiblock.complete(controller, "space_elevator");
    }

    public static float yaw(Direction facing) {
        return switch (facing) {
            case EAST -> 180;
            case SOUTH -> 90;
            case NORTH -> 270;
            default -> 0;
        };
    }

    public static void collectEnergy(OrbitalBlockEntity controller) {
        if (!complete(controller)) return;
        for (PortBlockEntity port :
                PlacedMultiblock.of(controller, "space_elevator").entities('P', PortBlockEntity.class))
            controller.pullFrom(port, 1000);
    }

    public static boolean link(OrbitalBlockEntity first, OrbitalBlockEntity second) {
        if (!(first.getLevel() instanceof ServerLevel firstLevel)
                || !(second.getLevel() instanceof ServerLevel secondLevel)
                || firstLevel.dimension().equals(secondLevel.dimension())
                || !first.elevatorDimension.isEmpty()
                || !second.elevatorDimension.isEmpty()) return false;
        GalaxyData galaxy = GalaxyData.get(firstLevel.getServer());
        OrbitalBlockEntity space = StationLogic.inSpace(galaxy, firstLevel)
                ? first
                : StationLogic.inSpace(galaxy, secondLevel) ? second : null;
        OrbitalBlockEntity ground = space == first ? second : first;
        if (space == null || !complete(first) || !complete(second)) return false;
        Station station = StationLogic.at(galaxy, space.getLevel(), space.getBlockPos());
        if (station == null
                || station.anchored
                || !tetherSafe(station)
                || station.orbitPlanet != galaxy.planet((ServerLevel) ground.getLevel()).id) return false;
        first.elevatorDimension = secondLevel.dimension().identifier().toString();
        first.elevatorPosition = second.getBlockPos().asLong();
        second.elevatorDimension = firstLevel.dimension().identifier().toString();
        second.elevatorPosition = first.getBlockPos().asLong();
        first.elevatorStation = second.elevatorStation = station.id;
        first.setChanged();
        second.setChanged();
        sync(first);
        sync(second);
        anchor(galaxy, station, true);
        return true;
    }

    static boolean tetherSafe(Station station) {
        float altitude = station.altitude;
        if (!(altitude >= 177 && altitude <= 181)) return false;
        for (int axis = 0; axis < 3; axis++) {
            if (station.rotationVelocity[axis] != 0) return false;
            if (axis != 1) {
                double angle = station.rotationAngle[axis];
                if (!Double.isFinite(angle) || Math.abs(Math.IEEEremainder(angle, 360)) > 10.8) return false;
            }
        }
        return true;
    }

    public static void unlink(OrbitalBlockEntity controller) {
        if (!(controller.getLevel() instanceof ServerLevel level) || controller.elevatorDimension.isEmpty()) return;
        GalaxyData galaxy = GalaxyData.get(level.getServer());
        String local = endpoint(
                level.dimension().identifier().toString(),
                controller.getBlockPos().asLong());
        String remote = endpoint(controller.elevatorDimension, controller.elevatorPosition);
        Identifier id = Identifier.tryParse(controller.elevatorDimension);
        ServerLevel destination =
                id == null ? null : level.getServer().getLevel(ResourceKey.create(Registries.DIMENSION, id));
        BlockPos remotePos = BlockPos.of(controller.elevatorPosition);
        Station station = galaxy.stations.get(controller.elevatorStation);
        if (station == null) {
            // Older saves stored the space endpoint but no station id.
            BlockPos spacePos = StationLogic.inSpace(galaxy, level) ? controller.getBlockPos() : remotePos;
            station = StationLogic.at(galaxy.stations.values(), spacePos);
        }
        if (station != null) anchor(galaxy, station, false);
        galaxy.pendingElevatorUnlinks.put(remote, local);
        galaxy.setDirty();
        if (destination != null
                && destination.hasChunkAt(remotePos)
                && destination.getBlockEntity(remotePos) instanceof OrbitalBlockEntity other)
            applyPending(other, destination);
        clearLink(controller);
    }

    private static String endpoint(String dimension, long position) {
        return dimension + "/" + position;
    }

    static void applyPending(OrbitalBlockEntity controller, ServerLevel level) {
        GalaxyData galaxy = GalaxyData.get(level.getServer());
        String expected = galaxy.pendingElevatorUnlinks.remove(endpoint(
                level.dimension().identifier().toString(),
                controller.getBlockPos().asLong()));
        if (expected == null) return;
        galaxy.setDirty();
        if (expected.equals(endpoint(controller.elevatorDimension, controller.elevatorPosition))) clearLink(controller);
    }

    private static void clearLink(OrbitalBlockEntity controller) {
        controller.elevatorStation = 0;
        controller.elevatorDimension = "";
        controller.elevatorPosition = 0;
        controller.setChanged();
        sync(controller);
    }

    private static void sync(OrbitalBlockEntity controller) {
        if (controller.getLevel() instanceof ServerLevel level)
            level.sendBlockUpdated(controller.getBlockPos(), controller.getBlockState(), controller.getBlockState(), 3);
    }

    private static void anchor(GalaxyData galaxy, Station station, boolean anchored) {
        StationLogic.update(galaxy, station, record -> record.anchored = anchored);
    }

    public static OrbitalBlockEntity partner(OrbitalBlockEntity controller) {
        if (controller.elevatorDimension.isEmpty() || !(controller.getLevel() instanceof ServerLevel source))
            return null;
        Identifier id = Identifier.tryParse(controller.elevatorDimension);
        if (id == null) return null;
        ServerLevel destination = source.getServer().getLevel(ResourceKey.create(Registries.DIMENSION, id));
        if (destination == null) return null;
        BlockPos pos = BlockPos.of(controller.elevatorPosition);
        if (!RemoteChunks.ready(
                destination,
                pos,
                16,
                "elevators",
                source.dimension().identifier() + "/elevator/"
                        + controller.getBlockPos().asLong())) return null;
        return destination.getBlockEntity(pos) instanceof OrbitalBlockEntity other && other.spaceElevator()
                ? other
                : null;
    }

    public static boolean travel(OrbitalBlockEntity source, ServerPlayer passenger) {
        OrbitalBlockEntity target = partner(source);
        if (target == null
                || !(target.getLevel() instanceof ServerLevel destination)
                || !complete(source)
                || !complete(target)
                || !target.elevatorDimension.equals(
                        source.getLevel().dimension().identifier().toString())
                || target.elevatorPosition != source.getBlockPos().asLong()) {
            source.status =
                    Component.translatable("status.adv_rocketry.space_elevator.space_elevator_link_or_frame_is");
            return false;
        }
        if (source.energy.consume(TRAVEL_ENERGY, true) < TRAVEL_ENERGY) {
            source.status =
                    Component.translatable("status.adv_rocketry.space_elevator.space_elevator_requires_50_000_fe");
            return false;
        }
        if (!(source.getLevel() instanceof ServerLevel departure)) return false;
        if (!departure
                .getEntitiesOfClass(ElevatorCapsule.class, new AABB(tetherBase(source)).inflate(4, 6, 4))
                .isEmpty()) {
            source.status = Component.translatable("status.adv_rocketry.space_elevator.a_capsule_is_already_at_this");
            return false;
        }
        ElevatorCapsule capsule = OrbitalRegistry.ELEVATOR_CAPSULE.get().create(departure, EntitySpawnReason.TRIGGERED);
        if (capsule == null) return false;
        BlockPos launch = tetherBase(source).above(2);
        capsule.setPos(launch.getX() + .5, launch.getY(), launch.getZ() + .5);
        capsule.setYRot(yaw(source.getBlockState().getValue(HorizontalOrbitalBlock.FACING)));
        capsule.depart(target);
        if (!departure.addFreshEntity(capsule)) return false;
        if (!passenger.startRiding(capsule, true, true)) {
            capsule.discard();
            source.status =
                    Component.translatable("status.adv_rocketry.space_elevator.passenger_could_not_board_the_capsule");
            return false;
        }
        source.energy.consume(TRAVEL_ENERGY, false);
        source.setChanged();
        source.status = Component.translatable("status.adv_rocketry.space_elevator.capsule_launched");
        return true;
    }
}
