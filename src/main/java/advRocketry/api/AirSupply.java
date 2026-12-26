package advRocketry.api;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.ExtraCodecs;

/** The air a chest piece holds, and how much it regains each second in breathable air. */
public record AirSupply(int capacity, int refill) {
    public static final AirSupply NONE = new AirSupply(0, 0);
    public static final Codec<AirSupply> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                    ExtraCodecs.POSITIVE_INT.fieldOf("capacity").forGetter(AirSupply::capacity),
                    ExtraCodecs.NON_NEGATIVE_INT.optionalFieldOf("refill", 0).forGetter(AirSupply::refill))
            .apply(instance, AirSupply::new));

    public AirSupply {
        capacity = Math.max(0, capacity);
        refill = Math.max(0, refill);
    }
}
