// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.processing;

import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.item.crafting.RecipeSerializer;

public final class ProcessingRecipeSerializer {
    private ProcessingRecipeSerializer() {}

    public static RecipeSerializer<ProcessingRecipe> create() {
        return new RecipeSerializer<>(
                ProcessingRecipe.MAP_CODEC, ByteBufCodecs.fromCodecWithRegistries(ProcessingRecipe.CODEC));
    }
}
