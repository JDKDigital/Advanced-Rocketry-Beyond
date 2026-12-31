package advRocketry.life;

import java.util.function.Consumer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.neoforged.neoforge.event.ItemAttributeModifierEvent;

public final class SuitPlatingItem extends Item {
    public SuitPlatingItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    static void plate(ItemAttributeModifierEvent event) {
        ItemStack armor = event.getItemStack();
        if (!(armor.getItem() instanceof SpaceSuitItem suit)) return;
        if (SpaceSuitItem.findModule(armor, module -> module.getItem() instanceof SuitPlatingItem)
                .isEmpty()) return;
        Item diamond =
                switch (suit.getType()) {
                    case HELMET -> Items.DIAMOND_HELMET;
                    case LEGGINGS -> Items.DIAMOND_LEGGINGS;
                    case BOOTS -> Items.DIAMOND_BOOTS;
                    default -> Items.DIAMOND_CHESTPLATE;
                };
        for (var entry : new ItemStack(diamond).getAttributeModifiers().modifiers())
            event.replaceModifier(entry.attribute(), entry.modifier(), entry.slot());
    }

    @Override
    public void appendHoverText(
            ItemStack stack,
            TooltipContext context,
            TooltipDisplay display,
            Consumer<Component> tooltip,
            TooltipFlag flag) {
        tooltip.accept(Component.translatable("message.adv_rocketry.space_suit.plating"));
        tooltip.accept(Component.translatable("message.adv_rocketry.space_suit.plating_per_piece"));
    }
}
