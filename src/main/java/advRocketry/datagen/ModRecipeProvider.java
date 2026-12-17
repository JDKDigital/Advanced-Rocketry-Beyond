package advRocketry.datagen;

import advRocketry.Main;
import net.minecraft.advancements.Advancement;
import net.minecraft.data.recipes.RecipeProvider;
import net.minecraft.data.worldgen.BootstrapContext;
import net.minecraft.world.item.crafting.Recipe;

final class ModRecipeProvider extends RecipeProvider {
    ModRecipeProvider(BootstrapContext<Recipe<?>> recipes, BootstrapContext<Advancement> advancements) {
        super(recipes, advancements, Main.MODID);
    }

    @Override
    protected void buildRecipes() {
        ModRecipeHelpers.bind(output);
        ModCraftingRecipes.build(output);
        ModProcessingRecipes.build(output);
    }
}
