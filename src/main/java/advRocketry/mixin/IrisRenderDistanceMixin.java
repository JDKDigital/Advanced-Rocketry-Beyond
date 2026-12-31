package advRocketry.mixin;

import advRocketry.space.client.DistantTerrainView;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "net.irisshaders.iris.uniforms.CameraUniforms", remap = false)
abstract class IrisRenderDistanceMixin {
    @ModifyReturnValue(method = "getRenderDistanceInBlocks", at = @At("RETURN"), require = 0)
    private static int beyondTheChunks(int distance) {
        return DistantTerrainView.packDistance(distance);
    }
}
