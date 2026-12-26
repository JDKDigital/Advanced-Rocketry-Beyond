package advRocketry.testing;

import advRocketry.Main;
import advRocketry.api.HelmetDisplay;
import advRocketry.api.SuitCapabilities;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.gametest.GameTestHooks;
import net.neoforged.neoforge.registries.RegisterEvent;

@EventBusSubscriber(modid = Main.MODID)
public final class TestSuits {
    private static final Map<String, EquipmentSlot> PIECES = Map.of(
            "vacuum_helmet", EquipmentSlot.HEAD,
            "vacuum_chest", EquipmentSlot.CHEST,
            "vacuum_legs", EquipmentSlot.LEGS,
            "vacuum_boots", EquipmentSlot.FEET,
            "heat_boots", EquipmentSlot.FEET);

    private TestSuits() {}

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("suit_test", path);
    }

    public static ItemStack piece(String path) {
        return new ItemStack(BuiltInRegistries.ITEM.getValue(id(path)));
    }

    @SubscribeEvent
    public static void register(RegisterEvent event) {
        if (!GameTestHooks.isGametestEnabled()) return;
        PIECES.forEach((piece, slot) -> {
            var properties = new Item.Properties().setId(ResourceKey.create(Registries.ITEM, id(piece)));
            event.register(Registries.ITEM, id(piece), () -> new Item(properties.equippable(slot)));
        });
    }

    @SubscribeEvent
    public static void capabilities(RegisterCapabilitiesEvent event) {
        if (!GameTestHooks.isGametestEnabled()) return;
        var full = new HelmetDisplay(Set.of(HelmetDisplay.Readout.values()));
        event.registerItem(
                SuitCapabilities.HELMET_DISPLAY,
                (stack, context) -> stack.has(DataComponents.CUSTOM_NAME) ? full : null,
                BuiltInRegistries.ITEM.getValue(id("vacuum_helmet")));
    }
}
