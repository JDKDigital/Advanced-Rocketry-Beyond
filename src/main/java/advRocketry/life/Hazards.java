package advRocketry.life;

import advRocketry.api.Hazard;
import advRocketry.api.HazardProtection;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

public final class Hazards {
    private Hazards() {}

    public static void describe(HazardProtection protection, Consumer<Component> tooltip) {
        if (protection.hazards().isEmpty()) return;
        MutableComponent names = Component.empty();
        for (Hazard hazard : Hazard.values()) {
            if (!protection.hazards().contains(hazard)) continue;
            if (!names.getSiblings().isEmpty()) names.append(", ");
            names.append(Component.translatable("hazard.adv_rocketry." + hazard.getSerializedName()));
        }
        tooltip.accept(Component.translatable("message.adv_rocketry.space_suit.protects", names)
                .withStyle(ChatFormatting.GRAY));
    }
}
