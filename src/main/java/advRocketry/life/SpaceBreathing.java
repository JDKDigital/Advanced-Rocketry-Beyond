// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.life;

import advRocketry.AdvancedRocketryConfig;
import advRocketry.Main;
import advRocketry.ModComponents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.Level;

/** Original airtight-seal enchantment and its oxygen buffer for ordinary armor. */
public final class SpaceBreathing {
    public static final ResourceKey<Enchantment> KEY =
            ResourceKey.create(Registries.ENCHANTMENT, Identifier.fromNamespaceAndPath(Main.MODID, "spacebreathing"));

    private SpaceBreathing() {}

    public static boolean sealed(Level level, ItemStack stack) {
        var equippable = stack.get(DataComponents.EQUIPPABLE);
        if (equippable == null || !equippable.slot().isArmor()) return false;
        var enchantment =
                level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(KEY);
        return stack.getEnchantmentLevel(enchantment) > 0;
    }

    public static int capacity(Level level, ItemStack stack) {
        int declared = SuitAbilities.airSupply(stack).capacity();
        return sealed(level, stack) ? Math.max(declared, AdvancedRocketryConfig.sealedArmorAirCapacity()) : declared;
    }

    public static int air(Level level, ItemStack stack) {
        return Math.clamp(stack.getOrDefault(ModComponents.SEALED_AIR, 0), 0, capacity(level, stack));
    }

    public static int fill(Level level, ItemStack stack, int available) {
        int air = air(level, stack);
        int moved = Math.clamp(available, 0, capacity(level, stack) - air);
        if (moved > 0) stack.set(ModComponents.SEALED_AIR, air + moved);
        return moved;
    }

    public static boolean consume(Level level, ItemStack stack) {
        int remaining = air(level, stack);
        if (remaining <= 0) return false;
        stack.set(ModComponents.SEALED_AIR, remaining - 1);
        return true;
    }
}
