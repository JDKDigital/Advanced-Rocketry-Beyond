package advRocketry.rocket.client;

import advRocketry.client.effects.EffectProfiles;
import advRocketry.rocket.RocketEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

final class ReentrySound extends AbstractTickableSoundInstance {
    private static final float AUDIBLE = .02f;

    private final RocketEntity rocket;

    ReentrySound(RocketEntity rocket) {
        super(SoundEvents.ELYTRA_FLYING, SoundSource.NEUTRAL, RandomSource.create());
        this.rocket = rocket;
        looping = true;
        tick();
    }

    static boolean active(RocketEntity rocket) {
        return ReentryGlow.heat(rocket) > AUDIBLE;
    }

    @Override
    public void tick() {
        float heat =
                rocket.isRemoved() || Minecraft.getInstance().level != rocket.level() ? 0 : ReentryGlow.heat(rocket);
        if (heat <= AUDIBLE || !EffectProfiles.get("audio").enabled()) {
            stop();
            return;
        }
        x = rocket.getX();
        y = rocket.getY();
        z = rocket.getZ();
        volume = .8f * heat;
        pitch = .55f + .25f * heat;
    }
}
