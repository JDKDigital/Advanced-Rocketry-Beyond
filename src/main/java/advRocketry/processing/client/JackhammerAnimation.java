package advRocketry.processing.client;

import advRocketry.Main;
import advRocketry.processing.JackhammerItem;
import advRocketry.processing.ProcessingRegistry;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.serialization.MapCodec;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.item.properties.numeric.RangeSelectItemModelProperty;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterRangeSelectItemModelPropertyEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

public final class JackhammerAnimation implements IClientItemExtensions {
    private static final Identifier STROKE = Identifier.fromNamespaceAndPath(Main.MODID, "jackhammer_stroke");
    private static float previousDrive;
    private static float drive;

    private JackhammerAnimation() {}

    public static void register(RegisterClientExtensionsEvent event) {
        event.registerItem(new JackhammerAnimation(), ProcessingRegistry.item("jackhammer"));
    }

    public record Stroke() implements RangeSelectItemModelProperty {
        private static final MapCodec<Stroke> CODEC = MapCodec.unit(new Stroke());

        @Override
        public float get(ItemStack stack, ClientLevel level, ItemOwner owner, int seed) {
            return extension(
                    owner == null ? null : owner.asLivingEntity(),
                    stack,
                    Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false));
        }

        @Override
        public MapCodec<Stroke> type() {
            return CODEC;
        }
    }

    public static void registerProperty(RegisterRangeSelectItemModelPropertyEvent event) {
        event.register(STROKE, Stroke.CODEC);
    }

    // Follow the swing Minecraft already accepted, including misses, without consuming the click.
    public static void tick(ClientTickEvent.Post event) {
        Minecraft client = Minecraft.getInstance();
        LocalPlayer player = client.player;
        if (player == null || !(player.getMainHandItem().getItem() instanceof JackhammerItem)) {
            previousDrive = drive = 0;
            return;
        }
        if (client.isPaused()) return;
        previousDrive = drive;
        // Reach the working pose in two ticks and return over five, even if another click interrupts it.
        boolean running = swinging(player) && JackhammerItem.powered(player.getMainHandItem());
        drive = running ? Math.min(1, drive + 0.5f) : Math.max(0, drive - 0.2f);
    }

    private static boolean swinging(LivingEntity holder) {
        var swing = holder.getCurrentSwing();
        return holder.isSwinging() && swing != null && swing.hand() == InteractionHand.MAIN_HAND;
    }

    private static float strength(float partialTick) {
        float t = Mth.lerp(partialTick, previousDrive, drive);
        return t * t * (3 - 2 * t);
    }

    private static float extension(LivingEntity holder, ItemStack stack, float partialTick) {
        if (holder == null || stack != holder.getMainHandItem()) return 0;
        if (holder instanceof LocalPlayer) return strength(partialTick) * stroke(holder, partialTick);
        return swinging(holder) && JackhammerItem.powered(stack) ? stroke(holder, partialTick) : 0;
    }

    private static float stroke(LivingEntity holder, float partialTick) {
        return stroke(holder.tickCount % 4 + partialTick);
    }

    private static float stroke(float age) {
        return 0.5f - 0.5f * Mth.cos(age * Mth.HALF_PI);
    }

    @Override
    public boolean applyForgeHandTransform(
            PoseStack pose,
            PlayerRenderState player,
            HumanoidArm arm,
            ItemStack stack,
            float partialTick,
            float equip,
            float swing) {
        if (player.avatarRenderState == null || arm != player.avatarRenderState.mainArm) return false;
        if (previousDrive == 0 && drive == 0 && swing == 0) return false;
        // Match the vanilla resting pose exactly at zero, ignoring the attack cooldown dip.
        float amount = strength(partialTick);
        float recoil = stroke(player.avatarRenderState.ageInTicks) * amount * 0.025f;
        float side = arm == HumanoidArm.RIGHT ? 1 : -1;
        pose.translate(
                side * Mth.lerp(amount, 0.56f, 0.51f),
                Mth.lerp(amount, -0.52f, -0.48f) + recoil,
                Mth.lerp(amount, -0.72f, -0.82f) + recoil);
        return true;
    }
}
