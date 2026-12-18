// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.processing;

import advRocketry.ModComponents;
import advRocketry.ModTags;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DiggerItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.Unbreakable;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.ItemAbility;
import net.neoforged.neoforge.energy.ComponentEnergyStorage;

/** A powered excavator for rock and loose ground. */
public final class JackhammerItem extends DiggerItem {
    public static final int CAPACITY = 1_000_000;
    public static final int ENERGY_PER_BLOCK = 100;

    public JackhammerItem(Properties properties) {
        super(
                Tiers.DIAMOND,
                ModTags.JACKHAMMER_MINEABLE,
                properties
                        .component(DataComponents.UNBREAKABLE, new Unbreakable(false))
                        .component(ModComponents.JACKHAMMER_ENERGY.get(), CAPACITY));
    }

    static ComponentEnergyStorage storage(ItemStack stack) {
        return new ComponentEnergyStorage(stack, ModComponents.JACKHAMMER_ENERGY.get(), CAPACITY, CAPACITY, 0);
    }

    public static int energy(ItemStack stack) {
        return stack.getOrDefault(ModComponents.JACKHAMMER_ENERGY, 0);
    }

    public static boolean powered(ItemStack stack) {
        return energy(stack) >= ENERGY_PER_BLOCK;
    }

    @Override
    public boolean canAttackBlock(BlockState state, Level level, BlockPos pos, Player player) {
        return player.isCreative() || powered(player.getMainHandItem());
    }

    @Override
    public boolean mineBlock(ItemStack stack, Level level, BlockState state, BlockPos pos, LivingEntity miner) {
        int charge = energy(stack);
        if (charge < ENERGY_PER_BLOCK) return false;
        // Run the same enchantment effects as a single point of tool wear, including Unbreaking.
        if (level instanceof ServerLevel server
                && !(miner instanceof Player player && player.isCreative())
                && EnchantmentHelper.processDurabilityChange(server, stack, 1) > 0) {
            stack.set(ModComponents.JACKHAMMER_ENERGY, charge - ENERGY_PER_BLOCK);
        }
        return true;
    }

    @Override
    public float getDestroySpeed(ItemStack stack, BlockState state) {
        if (!powered(stack)) return 0;
        return state.is(ModTags.JACKHAMMER_MINEABLE) ? 50 : super.getDestroySpeed(stack, state);
    }

    @Override
    public boolean isCorrectToolForDrops(ItemStack stack, BlockState state) {
        return powered(stack) && super.isCorrectToolForDrops(stack, state);
    }

    @Override
    public boolean canPerformAction(ItemStack stack, ItemAbility ability) {
        return powered(stack)
                && (ItemAbilities.DEFAULT_PICKAXE_ACTIONS.contains(ability) || ability == ItemAbilities.SHOVEL_DIG);
    }

    // Some enchantments list individual tools instead of using the pickaxe and shovel tags.
    private static boolean includesTool(HolderSet<Item> items) {
        return items.contains(Items.DIAMOND_PICKAXE.builtInRegistryHolder())
                || items.contains(Items.DIAMOND_SHOVEL.builtInRegistryHolder());
    }

    @Override
    public boolean supportsEnchantment(ItemStack stack, Holder<Enchantment> enchantment) {
        return super.supportsEnchantment(stack, enchantment)
                || includesTool(enchantment.value().definition().supportedItems());
    }

    @Override
    public boolean isPrimaryItemFor(ItemStack stack, Holder<Enchantment> enchantment) {
        var primary = enchantment.value().definition().primaryItems();
        return supportsEnchantment(stack, enchantment)
                && (primary.isEmpty() || stack.is(primary.get()) || includesTool(primary.get()));
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || !newStack.is(this);
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return energy(stack) < CAPACITY;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return Math.round(13f * energy(stack) / CAPACITY);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return 0x38DCEB;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(
                "tooltip.adv_rocketry.jackhammer.energy",
                String.format(Locale.ROOT, "%,d", energy(stack)),
                String.format(Locale.ROOT, "%,d", CAPACITY)));
    }
}
