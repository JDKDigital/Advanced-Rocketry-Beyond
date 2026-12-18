package advRocketry.processing.client;

import advRocketry.Main;
import advRocketry.processing.JackhammerItem;
import advRocketry.processing.ProcessingRegistry;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

public final class JackhammerAnimation implements IClientItemExtensions {
    private static final ResourceLocation STROKE =
            ResourceLocation.fromNamespaceAndPath(Main.MODID, "jackhammer_stroke");
    private static int lastStrike = -10;

    private JackhammerAnimation() {}

    public static void register(RegisterClientExtensionsEvent event) {
        event.registerItem(new JackhammerAnimation(), ProcessingRegistry.item("jackhammer"));
    }

    public static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> ItemProperties.register(
                ProcessingRegistry.item("jackhammer"),
                STROKE,
                (stack, level, holder, seed) -> active(holder, stack)
                        ? extension(holder, Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false))
                        : 0));
    }

    // Even a one-hit block needs a complete stroke after it disappears under the crosshair.
    public static void strike(PlayerInteractEvent.LeftClickBlock event) {
        if (event.getEntity() instanceof LocalPlayer player
                && player.getMainHandItem().getItem() instanceof JackhammerItem
                && (event.getAction() == PlayerInteractEvent.LeftClickBlock.Action.START
                        || event.getAction() == PlayerInteractEvent.LeftClickBlock.Action.CLIENT_HOLD)) {
            lastStrike = player.tickCount;
        }
    }

    private static boolean active(LivingEntity holder, ItemStack stack) {
        if (holder == null || stack != holder.getMainHandItem() || !JackhammerItem.powered(stack)) return false;
        if (holder instanceof LocalPlayer) {
            int age = holder.tickCount - lastStrike;
            return age >= 0 && (age < 4 || (age < 7 && holder.swinging));
        }
        return holder.swinging && holder.swingingArm == InteractionHand.MAIN_HAND;
    }

    private static float extension(LivingEntity holder, float partialTick) {
        return 0.5f - 0.5f * Mth.cos((holder.tickCount % 4 + partialTick) * Mth.HALF_PI);
    }

    @Override
    public boolean applyForgeHandTransform(
            PoseStack pose,
            LocalPlayer player,
            HumanoidArm arm,
            ItemStack stack,
            float partialTick,
            float equip,
            float swing) {
        if (!active(player, stack)) return false;
        float recoil = extension(player, partialTick) * 0.025f;
        pose.translate(arm == HumanoidArm.RIGHT ? 0.51f : -0.51f, -0.48f + recoil, -0.82f + recoil);
        return true;
    }
}
