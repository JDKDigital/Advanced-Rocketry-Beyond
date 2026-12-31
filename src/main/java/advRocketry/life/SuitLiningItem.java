package advRocketry.life;

import advRocketry.DataMaps;
import advRocketry.api.HazardProtection;
import java.util.function.Consumer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

public final class SuitLiningItem extends Item {
    public SuitLiningItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    @Override
    public void appendHoverText(
            ItemStack stack,
            TooltipContext context,
            TooltipDisplay display,
            Consumer<Component> tooltip,
            TooltipFlag flag) {
        HazardProtection protection = stack.typeHolder().getData(DataMaps.HAZARD_PROTECTION);
        if (protection == null) return;
        Hazards.describe(protection, tooltip);
        tooltip.accept(Component.translatable("message.adv_rocketry.space_suit.install_in_chestpiece"));
    }
}
