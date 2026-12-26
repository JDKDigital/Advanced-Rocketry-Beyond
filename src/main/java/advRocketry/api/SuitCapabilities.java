package advRocketry.api;

import advRocketry.Main;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.capabilities.ItemCapability;
import org.jspecify.annotations.Nullable;

/** Per-stack suit abilities; a null answer falls back to the item data map of the same name. */
public final class SuitCapabilities {
    public static final ItemCapability<HazardProtection, @Nullable Void> HAZARD_PROTECTION =
            create("hazard_protection", HazardProtection.class);
    public static final ItemCapability<AirSupply, @Nullable Void> AIR_SUPPLY = create("air_supply", AirSupply.class);
    public static final ItemCapability<HelmetDisplay, @Nullable Void> HELMET_DISPLAY =
            create("helmet_display", HelmetDisplay.class);

    private SuitCapabilities() {}

    private static <T> ItemCapability<T, @Nullable Void> create(String name, Class<T> type) {
        return ItemCapability.createVoid(Identifier.fromNamespaceAndPath(Main.MODID, name), type);
    }
}
