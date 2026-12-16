// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.space;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.DerivedLevelData;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.level.storage.WorldData;

/** Planet-local spawn data on top of the overworld's derived level data. */
public final class PlanetLevelData extends DerivedLevelData {
    private LevelData.RespawnData respawn;

    public PlanetLevelData(WorldData world, ResourceKey<Level> dimension) {
        super(world, world.overworldData());
        respawn = LevelData.RespawnData.of(dimension, new BlockPos(0, 80, 0), 0, 0);
    }

    @Override
    public LevelData.RespawnData getRespawnData() {
        return respawn;
    }

    @Override
    public void setSpawn(LevelData.RespawnData respawnData) {
        respawn = respawnData;
    }
}
