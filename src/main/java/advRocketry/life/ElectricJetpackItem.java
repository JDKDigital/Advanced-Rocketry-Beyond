package advRocketry.life;

import advRocketry.ModComponents;
import advRocketry.util.Texts;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

public final class ElectricJetpackItem extends Item {
    public static final int CAPACITY = 400000;
    static final int THRUST_COST = 40;
    private static final int BAR_COLOR = 0xF2B134;

    public ElectricJetpackItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    public static int energy(ItemStack stack) {
        return stack.getOrDefault(ModComponents.JETPACK_ENERGY, 0);
    }

    static Component charge(ItemStack stack) {
        return Texts.translate(
                "gui.adv_rocketry.ui.fe",
                String.format(Locale.ROOT, "%,d", energy(stack)),
                String.format(Locale.ROOT, "%,d", CAPACITY));
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return true;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return Math.round(13f * energy(stack) / CAPACITY);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return BAR_COLOR;
    }

    @Override
    public void appendHoverText(
            ItemStack stack,
            TooltipContext context,
            TooltipDisplay display,
            Consumer<Component> tooltip,
            TooltipFlag flag) {
        tooltip.accept(charge(stack));
    }
}
