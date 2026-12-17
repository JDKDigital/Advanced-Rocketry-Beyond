package advRocketry.util;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.LinearInterpolationHandler;
import net.minecraft.world.level.Level;

/** Server-authoritative vehicles interpolate network updates, including for local passengers. */
public abstract class ServerDrivenEntity extends Entity {
    protected ServerDrivenEntity(EntityType<?> type, Level level) {
        super(type, level);
    }

    @Override
    protected InterpolationHandler createInterpolationHandler() {
        return LinearInterpolationHandler.create(this, 5);
    }
}
