package advRocketry.testing;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.ShapedRecipe;

public final class CraftingProbe {
    private CraftingProbe() {}

    public static List<Optional<Ingredient>> slots(CraftingRecipe recipe) {
        if (recipe instanceof ShapedRecipe shaped) {
            return shaped.getIngredients();
        }
        List<Optional<Ingredient>> slots = new ArrayList<>();
        for (Ingredient ingredient : recipe.placementInfo().ingredients()) {
            slots.add(Optional.of(ingredient));
        }
        return slots;
    }

    public static CraftingInput input(CraftingRecipe recipe) {
        List<ItemStack> stacks = new ArrayList<>();
        for (Optional<Ingredient> slot : slots(recipe)) {
            if (slot.isEmpty() || slot.get().isEmpty()) {
                stacks.add(ItemStack.EMPTY);
                continue;
            }
            var first = slot.get().items().findFirst();
            if (first.isEmpty()) {
                return null;
            }
            stacks.add(new ItemStack(first.get()));
        }
        int width = recipe instanceof ShapedRecipe shaped ? shaped.getWidth() : 3;
        int height = recipe instanceof ShapedRecipe shaped ? shaped.getHeight() : 3;
        while (stacks.size() < width * height) {
            stacks.add(ItemStack.EMPTY);
        }
        return CraftingInput.of(width, height, stacks);
    }
}
