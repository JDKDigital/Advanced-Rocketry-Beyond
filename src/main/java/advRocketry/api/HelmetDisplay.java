package advRocketry.api;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.util.StringRepresentable;

/** The readouts a helmet shows its wearer. */
public record HelmetDisplay(Set<Readout> displays) {
    public static final HelmetDisplay NONE = new HelmetDisplay(Set.of());
    private static final Codec<Set<Readout>> READOUTS = Readout.CODEC.listOf().xmap(Set::copyOf, List::copyOf);
    public static final Codec<HelmetDisplay> CODEC = RecordCodecBuilder.create(
            instance -> instance.group(READOUTS.fieldOf("displays").forGetter(HelmetDisplay::displays))
                    .apply(instance, HelmetDisplay::new));

    public HelmetDisplay {
        displays = Set.copyOf(displays);
    }

    public boolean shows(Readout readout) {
        return displays.contains(readout);
    }

    public enum Readout implements StringRepresentable {
        ATMOSPHERE,
        BEACONS;

        public static final Codec<Readout> CODEC = StringRepresentable.fromEnum(Readout::values);

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }
}
