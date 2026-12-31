package advRocketry.life;

import advRocketry.DataMaps;
import advRocketry.api.AirSupply;
import advRocketry.api.Hazard;
import advRocketry.api.HazardProtection;
import advRocketry.api.HelmetDisplay;
import advRocketry.api.SuitCapabilities;
import advRocketry.processing.ProcessingFluids;
import java.util.Set;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.capabilities.ItemCapability;
import net.neoforged.neoforge.registries.datamaps.DataMapType;
import org.jspecify.annotations.Nullable;

/** What worn armor can do: ARB's own suit, airtight armor and armor that declares its abilities. */
public final class SuitAbilities {
    private static final EquipmentSlot[] BREATHING = {EquipmentSlot.HEAD, EquipmentSlot.CHEST};
    private static final EquipmentSlot[] FULL = {
        EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    private static final HazardProtection AIRTIGHT = new HazardProtection(Set.of(Hazard.VACUUM));

    private SuitAbilities() {}

    private static <T> T declared(
            ItemStack stack, ItemCapability<T, @Nullable Void> capability, DataMapType<Item, T> map, T none) {
        if (stack.isEmpty()) return none;
        T value = stack.getCapability(capability);
        if (value == null) value = stack.typeHolder().getData(map);
        return value == null ? none : value;
    }

    private static boolean covers(Level level, ItemStack armor, Hazard hazard) {
        if (SpaceBreathing.sealed(level, armor) && AIRTIGHT.covers(hazard)) return true;
        return declared(armor, SuitCapabilities.HAZARD_PROTECTION, DataMaps.HAZARD_PROTECTION, HazardProtection.NONE)
                .covers(hazard);
    }

    static boolean covered(LivingEntity living, Hazard hazard) {
        var chest = living.getItemBySlot(EquipmentSlot.CHEST);
        boolean lined = hazard != Hazard.VACUUM
                && hazard != Hazard.LOW_OXYGEN
                && chest.getItem() instanceof SpaceSuitItem
                && covers(living.level(), chest, hazard);
        for (EquipmentSlot slot : hazard == Hazard.LOW_OXYGEN ? BREATHING : FULL) {
            var armor = living.getItemBySlot(slot);
            if (!covers(living.level(), armor, hazard) && !(armor.getItem() instanceof SpaceSuitItem && lined))
                return false;
        }
        return true;
    }

    /** ARB's own suit holds its air in tank modules instead. */
    public static AirSupply airSupply(ItemStack chest) {
        if (chest.getItem() instanceof SpaceSuitItem) return AirSupply.NONE;
        return declared(chest, SuitCapabilities.AIR_SUPPLY, DataMaps.AIR_SUPPLY, AirSupply.NONE);
    }

    static boolean hasAir(Level level, ItemStack chest) {
        return chest.getItem() instanceof SpaceSuitItem suit && suit.oxygen(chest) > 0
                || SpaceBreathing.air(level, chest) > 0;
    }

    static boolean consumeAir(Level level, ItemStack chest) {
        return chest.getItem() instanceof SpaceSuitItem suit && suit.consumeGas(chest, ProcessingFluids.OXYGEN, 1) == 1
                || SpaceBreathing.consume(level, chest);
    }

    private static HelmetDisplay display(ItemStack helmet) {
        return declared(helmet, SuitCapabilities.HELMET_DISPLAY, DataMaps.HELMET_DISPLAY, HelmetDisplay.NONE);
    }

    public static boolean showsAtmosphere(ItemStack helmet) {
        return display(helmet).shows(HelmetDisplay.Readout.ATMOSPHERE);
    }

    public static boolean showsBeacons(ItemStack helmet) {
        return display(helmet).shows(HelmetDisplay.Readout.BEACONS);
    }
}
