package advRocketry.orbit;

import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

public final class HorizonModuleItem extends Item {
    public HorizonModuleItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(
            ItemStack stack,
            TooltipContext context,
            TooltipDisplay display,
            Consumer<Component> tooltip,
            TooltipFlag flag) {
        tooltip.accept(Component.translatable("tooltip.adv_rocketry.horizon.bonus", OrbitalRegistry.horizonBonus(stack))
                .withStyle(ChatFormatting.LIGHT_PURPLE));
        tooltip.accept(Component.translatable("tooltip.adv_rocketry.horizon.orbit"));
        tooltip.accept(Component.translatable("tooltip.adv_rocketry.horizon.no_power"));
    }
}
