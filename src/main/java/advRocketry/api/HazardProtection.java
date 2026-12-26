package advRocketry.api;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Set;

/** The hazards one armor piece covers. */
public record HazardProtection(Set<Hazard> hazards) {
    public static final HazardProtection NONE = new HazardProtection(Set.of());
    private static final Codec<Set<Hazard>> HAZARDS = Hazard.CODEC.listOf().xmap(Set::copyOf, List::copyOf);
    public static final Codec<HazardProtection> CODEC = RecordCodecBuilder.create(
            instance -> instance.group(HAZARDS.fieldOf("hazards").forGetter(HazardProtection::hazards))
                    .apply(instance, HazardProtection::new));

    public HazardProtection {
        hazards = Set.copyOf(hazards);
    }

    public boolean covers(Hazard hazard) {
        return hazards.contains(hazard) || hazard.stronger != null && hazards.contains(hazard.stronger);
    }
}
