// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.orbit;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** Cosmetic rising cargo from the original railgun; the inventory transfer occurs immediately. */
public final class RailgunCargoEntity extends Entity {
    private static final EntityDataAccessor<ItemStack> DISPLAY =
            SynchedEntityData.defineId(RailgunCargoEntity.class, EntityDataSerializers.ITEM_STACK);

    public RailgunCargoEntity(EntityType<? extends RailgunCargoEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    public void setDisplay(ItemStack stack) {
        entityData.set(DISPLAY, stack.copy());
    }

    public ItemStack display() {
        return entityData.get(DISPLAY);
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        return false;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DISPLAY, ItemStack.EMPTY);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {}

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {}

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide() && (tickCount >= 200 || display().isEmpty())) {
            discard();
            return;
        }
        setPos(getX(), getY() + 2, getZ());
    }
}
