package advRocketry.processing;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeMap;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.client.event.RecipesReceivedEvent;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;

public final class ProcessingRecipes {
    private static volatile RecipeMap clientRecipes = RecipeMap.EMPTY;

    private ProcessingRecipes() {}

    public static <I extends RecipeInput, T extends Recipe<I>> Collection<RecipeHolder<T>> all(
            Level level, RecipeType<T> type) {
        if (level instanceof ServerLevel server)
            return server.recipeAccess().recipeMap().byType(type);
        return clientRecipes.byType(type);
    }

    public static <I extends RecipeInput, T extends Recipe<I>> Collection<RecipeHolder<T>> allClient(
            RecipeType<T> type) {
        return clientRecipes.byType(type);
    }

    public static Optional<RecipeHolder<?>> byId(Level level, Identifier id) {
        ResourceKey<Recipe<?>> key = ResourceKey.create(Registries.RECIPE, id);
        RecipeMap map =
                level instanceof ServerLevel server ? server.recipeAccess().recipeMap() : clientRecipes;
        return Optional.ofNullable(map.byKey(key));
    }

    public static List<ItemStack> stacks(SizedIngredient ingredient) {
        return ingredient
                .ingredient()
                .items()
                .map(holder -> new ItemStack(holder, ingredient.count()))
                .toList();
    }

    public static List<RecipeType<?>> syncedTypes() {
        return List.of(
                ProcessingRegistry.RECIPE_TYPE.get(),
                ProcessingRegistry.LIQUID_FUEL_TYPE.get(),
                ProcessingRegistry.SEALING_TYPE.get());
    }

    public static void onDatapackSync(OnDatapackSyncEvent event) {
        event.sendRecipes(syncedTypes());
    }

    public static void onRecipesReceived(RecipesReceivedEvent event) {
        clientRecipes = event.getRecipeMap();
    }
}
