package advRocketry.mixin;

import advRocketry.space.client.PlanetEffects;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "net.irisshaders.iris.uniforms.IrisExclusiveUniforms$WorldInfoUniforms", remap = false)
abstract class IrisCloudHeightMixin {
    @ModifyReturnValue(method = "lambda$addWorldInfoUniforms$1", at = @At("RETURN"), require = 0)
    private static double belowAirlessWorlds(double height, ClientLevel level) {
        return PlanetEffects.packCloudHeight(level, height);
    }
}
