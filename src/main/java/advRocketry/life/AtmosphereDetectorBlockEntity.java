// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.life;

import advRocketry.api.Hazard;
import advRocketry.space.GalaxyData;
import advRocketry.space.Planet;
import advRocketry.util.TagBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

/** Original atmosphere classes inferred from native planet state and sealed rooms. */
public final class AtmosphereDetectorBlockEntity extends TagBlockEntity {
    private static final Direction[] DIRECTIONS = Direction.values();

    public enum Target {
        AIR,
        PRESSURIZED_AIR,
        VACUUM,
        LOW_OXYGEN,
        HIGH_PRESSURE,
        SUPER_HIGH_PRESSURE,
        VERY_HOT,
        SUPERHEATED,
        NO_OXYGEN,
        HIGH_PRESSURE_NO_OXYGEN,
        SUPER_HIGH_PRESSURE_NO_OXYGEN,
        VERY_HOT_NO_OXYGEN,
        SUPERHEATED_NO_OXYGEN,
        VERY_COLD,
        EXTREME_COLD,
        VERY_COLD_NO_OXYGEN,
        EXTREME_COLD_NO_OXYGEN
    }

    private Target target = Target.AIR;

    public AtmosphereDetectorBlockEntity(BlockPos pos, BlockState state) {
        super(LifeSupportRegistry.DETECTOR_ENTITY.get(), pos, state);
    }

    public Target target() {
        return target;
    }

    public void cycle() {
        target = Target.values()[(target.ordinal() + 1) % Target.values().length];
        setChanged();
    }

    public static Target atmosphere(ServerLevel level, BlockPos pos) {
        if (SealedRooms.breathable(level, pos)) return Target.PRESSURIZED_AIR;
        return atmosphere(GalaxyData.get(level.getServer()).planet(level));
    }

    public static Target atmosphere(Planet planet) {
        int pressure = planet.atmosphere;
        if (pressure <= 25) return Target.VACUUM;
        if (planet.temperature >= 900) return planet.oxygen ? Target.SUPERHEATED : Target.SUPERHEATED_NO_OXYGEN;
        if (planet.temperature > 450) return planet.oxygen ? Target.VERY_HOT : Target.VERY_HOT_NO_OXYGEN;
        Hazard cold = Frostbite.hazard(planet);
        if (cold == Hazard.EXTREME_COLD) return planet.oxygen ? Target.EXTREME_COLD : Target.EXTREME_COLD_NO_OXYGEN;
        if (cold == Hazard.COLD) return planet.oxygen ? Target.VERY_COLD : Target.VERY_COLD_NO_OXYGEN;
        if (pressure > 800) return planet.oxygen ? Target.SUPER_HIGH_PRESSURE : Target.SUPER_HIGH_PRESSURE_NO_OXYGEN;
        if (pressure > 200) return planet.oxygen ? Target.HIGH_PRESSURE : Target.HIGH_PRESSURE_NO_OXYGEN;
        if (!planet.oxygen) return Target.NO_OXYGEN;
        return pressure <= 75 ? Target.LOW_OXYGEN : Target.AIR;
    }

    public void tick() {
        if (!(level instanceof ServerLevel serverLevel) || level.getGameTime() % 10 != 0) return;
        sample(serverLevel);
    }

    void sample(ServerLevel serverLevel) {
        boolean detected = false;
        boolean wantsRoom = target == Target.PRESSURIZED_AIR;
        if (wantsRoom
                || target == atmosphere(GalaxyData.get(serverLevel.getServer()).planet(serverLevel))) {
            var next = new BlockPos.MutableBlockPos();
            for (Direction direction : DIRECTIONS) {
                next.setWithOffset(worldPosition, direction);
                if (!level.getBlockState(next).isCollisionShapeFullBlock(level, next)
                        && SealedRooms.breathable(level, next) == wantsRoom) {
                    detected = true;
                    break;
                }
            }
        }
        BlockState state = getBlockState();
        if (state.getValue(AtmosphereDetectorBlock.POWERED) != detected)
            serverLevel.setBlock(worldPosition, state.setValue(AtmosphereDetectorBlock.POWERED, detected), 3);
    }

    @Override
    protected void saveTag(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveTag(tag, registries);
        tag.putString("target", target.name());
    }

    @Override
    protected void loadTag(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadTag(tag, registries);
        try {
            target = Target.valueOf(tag.getStringOr("target", ""));
        } catch (IllegalArgumentException ignored) {
            target = Target.AIR;
        }
    }
}
