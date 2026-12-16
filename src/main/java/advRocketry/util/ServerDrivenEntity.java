package advRocketry.util;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.level.Level;

/** Server-authoritative vehicles interpolate network updates, including for local passengers. */
public abstract class ServerDrivenEntity extends Entity {
    private final InterpolationHandler interpolation = new InterpolationHandler(this, 5);

    protected ServerDrivenEntity(EntityType<?> type, Level level) {
        super(type, level);
    }

    @Override
    public InterpolationHandler getInterpolation() {
        return interpolation;
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) interpolation.interpolate();
    }
}
