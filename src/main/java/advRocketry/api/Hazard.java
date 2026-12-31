package advRocketry.api;

import com.mojang.serialization.Codec;
import java.util.Locale;
import net.minecraft.util.StringRepresentable;
import org.jspecify.annotations.Nullable;

/** Atmospheric hazards; protection from a stronger one includes the weaker one it names. */
public enum Hazard implements StringRepresentable {
    VACUUM(null),
    LOW_OXYGEN(VACUUM),
    SUPERHEATED(null),
    HOT(SUPERHEATED),
    SUPER_HIGH_PRESSURE(null),
    HIGH_PRESSURE(SUPER_HIGH_PRESSURE),
    EXTREME_COLD(null),
    COLD(EXTREME_COLD);

    public static final Codec<Hazard> CODEC = StringRepresentable.fromEnum(Hazard::values);
    final @Nullable Hazard stronger;

    Hazard(@Nullable Hazard stronger) {
        this.stronger = stronger;
    }

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }
}
