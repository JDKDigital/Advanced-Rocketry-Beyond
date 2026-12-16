// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.processing;

import advRocketry.ModTags;
import net.minecraft.core.component.DataComponents;
import net.minecraft.util.Unit;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.block.state.BlockState;

/** A powered excavator for rock and loose ground. */
public final class JackhammerItem extends Item {
    public JackhammerItem(Properties properties) {
        super(properties
                .tool(ToolMaterial.DIAMOND, ModTags.JACKHAMMER_MINEABLE, 0f, 0f, 0f)
                .attributes(ItemAttributeModifiers.EMPTY)
                .component(DataComponents.UNBREAKABLE, Unit.INSTANCE));
    }

    @Override
    public float getDestroySpeed(ItemStack stack, BlockState state) {
        return state.is(ModTags.JACKHAMMER_MINEABLE) ? 50 : super.getDestroySpeed(stack, state);
    }
}
