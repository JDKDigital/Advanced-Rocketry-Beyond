package advRocketry.life;

import advRocketry.ModComponents;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

public record SuitColors(int primary, int secondary) {
    public static final int UNSET = -1;
    public static final SuitColors ORIGINAL = new SuitColors(UNSET, UNSET);
    private static final int LIMIT = 0xffffff;
    private static final Codec<Integer> COLOR = Codec.intRange(UNSET, LIMIT);
    public static final Codec<SuitColors> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                    COLOR.optionalFieldOf("primary", UNSET).forGetter(SuitColors::primary),
                    COLOR.optionalFieldOf("secondary", UNSET).forGetter(SuitColors::secondary))
            .apply(instance, SuitColors::new));
    public static final StreamCodec<RegistryFriendlyByteBuf, SuitColors> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.INT, SuitColors::primary, ByteBufCodecs.INT, SuitColors::secondary, SuitColors::new);

    public SuitColors {
        primary = primary < 0 ? UNSET : primary & LIMIT;
        secondary = secondary < 0 ? UNSET : secondary & LIMIT;
    }

    public static SuitColors of(ItemStack stack) {
        return stack.getOrDefault(ModComponents.SUIT_COLORS, ORIGINAL);
    }

    public boolean apply(ItemStack stack) {
        if (!(stack.getItem() instanceof SpaceSuitItem suit)) return false;
        store(stack);
        var modules = suit.inventory(stack);
        for (int slot = 0; slot < modules.getSlots(); slot++) {
            ItemStack module = modules.getStackInSlot(slot);
            if (JetpackControl.jetpack(module)) modules.setStackInSlot(slot, module.copy());
        }
        return true;
    }

    void store(ItemStack stack) {
        if (equals(ORIGINAL)) stack.remove(ModComponents.SUIT_COLORS);
        else stack.set(ModComponents.SUIT_COLORS, this);
    }
}
