package advRocketry.datagen;

import advRocketry.Main;
import advRocketry.processing.MachineType;
import advRocketry.processing.ProcessingOutput;
import advRocketry.processing.ProcessingRecipe;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.CookingBookCategory;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapedRecipePattern;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.common.crafting.DataComponentIngredient;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.fluids.FluidStackTemplate;
import net.neoforged.neoforge.fluids.crafting.FluidIngredient;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;

abstract class ModRecipeHelpers {
    private static HolderGetter<Item> items;
    private static HolderGetter<Fluid> fluids;

    static void bind(HolderLookup.Provider registries) {
        items = registries.lookupOrThrow(Registries.ITEM);
        fluids = registries.lookupOrThrow(Registries.FLUID);
    }

    static ResourceKey<Recipe<?>> key(String path) {
        return ResourceKey.create(Registries.RECIPE, id(path));
    }

    static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(Main.MODID, path);
    }

    static Item registered(String id) {
        Item item = BuiltInRegistries.ITEM.getValue(Identifier.parse(id));
        if (item == Items.AIR) throw new IllegalStateException("Unknown recipe item " + id);
        return item;
    }

    static Ingredient tag(String tag) {
        return Ingredient.of(items.getOrThrow(TagKey.create(Registries.ITEM, Identifier.parse(tag))));
    }

    static Ingredient item(String id) {
        return Ingredient.of(registered(id));
    }

    static void shaped(RecipeOutput output, String path, String result, int count, List<String> rows, Object... keys) {
        Map<Character, Ingredient> key = new LinkedHashMap<>();
        for (int index = 0; index < keys.length; index += 2)
            key.put((Character) keys[index], (Ingredient) keys[index + 1]);
        output.accept(
                key(path),
                new ShapedRecipe(
                        new Recipe.CommonInfo(true),
                        new CraftingRecipe.CraftingBookInfo(CraftingBookCategory.MISC, ""),
                        ShapedRecipePattern.of(key, rows),
                        new ItemStackTemplate(registered(result), count)),
                null);
    }

    static void shapeless(RecipeOutput output, String path, String result, int count, Ingredient... ingredients) {
        output.accept(
                key(path),
                new ShapelessRecipe(
                        new Recipe.CommonInfo(true),
                        new CraftingRecipe.CraftingBookInfo(CraftingBookCategory.MISC, ""),
                        new ItemStackTemplate(registered(result), count),
                        List.of(ingredients)),
                null);
    }

    static void smelting(
            RecipeOutput output, String path, Ingredient ingredient, String result, float experience, int time) {
        output.accept(
                key(path),
                new SmeltingRecipe(
                        new Recipe.CommonInfo(true),
                        new AbstractCookingRecipe.CookingBookInfo(CookingBookCategory.MISC, ""),
                        ingredient,
                        new ItemStackTemplate(registered(result)),
                        experience,
                        time),
                null);
    }

    record Part(String id, int amount, boolean fluid, boolean consume, int damage) {
        boolean tag() {
            return id.startsWith("#");
        }

        Identifier location() {
            return Identifier.parse(tag() ? id.substring(1) : id);
        }

        SizedIngredient ingredient() {
            if (tag())
                return new SizedIngredient(
                        Ingredient.of(items.getOrThrow(TagKey.create(Registries.ITEM, location()))), amount);
            Item item = registered(id);
            if (damage < 0) return SizedIngredient.of(item, amount);
            return new SizedIngredient(DataComponentIngredient.of(false, DataComponents.DAMAGE, damage, item), amount);
        }

        SizedFluidIngredient fluidIngredient() {
            if (tag())
                return new SizedFluidIngredient(
                        FluidIngredient.of(fluids.getOrThrow(TagKey.create(Registries.FLUID, location()))), amount);
            return SizedFluidIngredient.of(fluidType(), amount);
        }

        FluidStackTemplate fluidStack() {
            return new FluidStackTemplate(fluidType(), amount);
        }

        ProcessingOutput output() {
            if (tag()) return ProcessingOutput.of(TagKey.create(Registries.ITEM, location()), amount);
            Item item = registered(id);
            if (damage <= 0) return ProcessingOutput.of(item, amount);
            return new ProcessingOutput(
                    Optional.of(item.builtInRegistryHolder()),
                    Optional.empty(),
                    amount,
                    DataComponentPatch.builder()
                            .set(DataComponents.DAMAGE, damage)
                            .build(),
                    1);
        }

        private Fluid fluidType() {
            Fluid fluid = BuiltInRegistries.FLUID.getValue(location());
            if (fluid == Fluids.EMPTY) throw new IllegalStateException("Unknown recipe fluid " + id);
            return fluid;
        }
    }

    static Part stack(String id, int amount) {
        return new Part(id, amount, false, true, -1);
    }

    static Part kept(String id, int amount) {
        return new Part(id, amount, false, false, -1);
    }

    static Part damaged(String id, int amount, int damage, boolean consume) {
        return new Part(id, amount, false, consume, damage);
    }

    static Part fluid(String id, int amount) {
        return new Part(id, amount, true, true, -1);
    }

    static ProcessingRecipe.WeightedOutput weighted(Part output, int weight) {
        return new ProcessingRecipe.WeightedOutput(output.output(), weight);
    }

    static void processing(
            RecipeOutput output,
            String path,
            String machine,
            int ticks,
            int energy,
            List<Part> inputs,
            List<Part> outputs) {
        processing(output, path, machine, ticks, energy, inputs, outputs, List.of(), 0);
    }

    static void processing(
            RecipeOutput output,
            String path,
            String machine,
            int ticks,
            int energy,
            List<Part> inputs,
            List<Part> outputs,
            List<ProcessingRecipe.WeightedOutput> weighted,
            int rolls) {
        output.accept(
                key(path),
                new ProcessingRecipe(
                        machine(machine),
                        ticks,
                        energy,
                        inputs.stream()
                                .filter(part -> !part.fluid() && part.consume())
                                .map(Part::ingredient)
                                .toList(),
                        inputs.stream()
                                .filter(part -> !part.fluid() && !part.consume())
                                .map(Part::ingredient)
                                .toList(),
                        inputs.stream()
                                .filter(Part::fluid)
                                .map(Part::fluidIngredient)
                                .toList(),
                        outputs.stream()
                                .filter(part -> !part.fluid())
                                .map(Part::output)
                                .toList(),
                        outputs.stream()
                                .filter(Part::fluid)
                                .map(Part::fluidStack)
                                .toList(),
                        weighted,
                        rolls),
                null);
    }

    static Identifier machine(String id) {
        MachineType type = MachineType.byId(id);
        if (type == null) throw new IllegalStateException("Unknown machine " + id);
        return type.identifier();
    }
}
