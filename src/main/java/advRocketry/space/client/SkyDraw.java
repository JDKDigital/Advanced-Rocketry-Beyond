package advRocketry.space.client;

import advRocketry.client.effects.EffectDraw;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector4f;

final class SkyDraw {
    private static final Vector4f COLOR = new Vector4f(1, 1, 1, 1);

    private SkyDraw() {}

    static void color(float red, float green, float blue, float alpha) {
        COLOR.set(red, green, blue, alpha);
    }

    static void color(int rgb, float alpha) {
        COLOR.set((rgb >> 16 & 255) / 255f, (rgb >> 8 & 255) / 255f, (rgb & 255) / 255f, alpha);
    }

    static Vec3 rgb(int color) {
        return new Vec3((color >> 16 & 255) / 255d, (color >> 8 & 255) / 255d, (color & 255) / 255d);
    }

    static void reset() {
        COLOR.set(1, 1, 1, 1);
    }

    static EffectDraw with(RenderPipeline pipeline) {
        return EffectDraw.with(pipeline).color(new Vector4f(COLOR));
    }
}
