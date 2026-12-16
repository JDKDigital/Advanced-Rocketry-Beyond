package advRocketry.processing;

import advRocketry.orbit.LegacyArtifactIds;
import advRocketry.testing.CraftingProbe;
import advRocketry.testing.GameTest;
import advRocketry.testing.GameTestHolder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;

@GameTestHolder("adv_rocketry")
public final class OriginalRecipeParityTests {
    private static JsonArray fixture(String name) throws Exception {
        try (var reader = new InputStreamReader(
                Objects.requireNonNull(OriginalRecipeParityTests.class.getResourceAsStream("/" + name)),
                StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonArray();
        }
    }

    @GameTest(template = "empty")
    public static void originalProcessingDefinitions(GameTestHelper helper) throws Exception {
        var rows = fixture("original-processing-recipes.json");
        for (var entry : rows) {
            var row = entry.getAsJsonArray();
            String name = row.get(0).getAsString();
            var original = row.get(1).getAsJsonObject();
            var holder = ProcessingRecipes.byId(helper.getLevel(), Identifier.parse("adv_rocketry:processing/" + name))
                    .orElseThrow();
            var recipe = (ProcessingRecipe) holder.value();
            helper.assertTrue(
                    recipe.ticks() == original.get("time").getAsInt()
                            && recipe.energy() == original.get("energy").getAsInt(),
                    "Processing cost changed: " + name);
            List<String> machines = List.of(
                    "cuttingmachine",
                    "precisionassembler",
                    "precisionlaseretcher",
                    "chemicalreactor",
                    "rollingmachine",
                    "electrolyser",
                    "electricarcfurnace");
            List<String> nativeMachines = List.of(
                    "cutting_machine",
                    "precision_assembler",
                    "precision_laser_etcher",
                    "chemical_reactor",
                    "rolling_machine",
                    "electrolyzer",
                    "electric_arc_furnace");
            helper.assertTrue(
                    recipe.machine()
                            .id()
                            .equals(nativeMachines.get(machines.indexOf(
                                    original.get("type").getAsString().split(":")[1]))),
                    "Processing machine changed: " + name);
            checkInputs(helper, name, original, recipe);
            checkOutputs(helper, name, original, recipe);
        }
        helper.assertTrue(rows.size() == 37, "Incomplete original processing inventory");
        helper.succeed();
    }

    private static List<JsonObject> entries(JsonObject original, String suffix) {
        List<JsonObject> entries = new ArrayList<>();
        for (String prefix : List.of("item", "fluid")) {
            var value = original.get(prefix + suffix);
            if (value == null) continue;
            JsonArray array = new JsonArray();
            if (value.isJsonArray()) array = value.getAsJsonArray();
            else array.add(value);
            for (var element : array) entries.add(element.getAsJsonObject());
        }
        return entries;
    }

    private static int count(JsonObject expected) {
        String key = expected.has("fluid") ? "amount" : "count";
        return expected.has(key) ? expected.get(key).getAsInt() : 1;
    }

    private static Fluid fluid(JsonObject expected) {
        String id = expected.get("fluid").getAsString().toLowerCase(Locale.ROOT);
        if (id.equals("rocketfuel")) id = "rocket_fuel";
        if (!id.contains(":")) id = (id.equals("water") || id.equals("lava") ? "minecraft:" : "adv_rocketry:") + id;
        return BuiltInRegistries.FLUID.getValue(Identifier.parse(id));
    }

    private static ItemStack item(JsonObject expected) {
        if (expected.has("ore")) {
            var tag = TagKey.create(
                    Registries.ITEM,
                    LegacyOreEntries.oreDictionary(expected.get("ore").getAsString()));
            return BuiltInRegistries.ITEM
                    .get(tag)
                    .flatMap(set -> set.stream().findFirst())
                    .map(ItemStack::new)
                    .orElse(ItemStack.EMPTY);
        }
        var id = Identifier.parse(expected.get("item").getAsString().toLowerCase(Locale.ROOT));
        int metadata = expected.has("data") ? expected.get("data").getAsInt() : 0;
        boolean cartridge = id.getPath().equals("carbonscrubbercartridge");
        var resolved = LegacyArtifactIds.resolve(id, cartridge ? 0 : metadata);
        if (resolved == null) return ItemStack.EMPTY;
        ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.getValue(resolved));
        if (cartridge) stack.setDamageValue(metadata);
        return stack;
    }

    private static ItemStack tankInput(String name, JsonObject entry, ItemStack original) {
        if (!entry.has("ore") || !entry.get("ore").getAsString().startsWith("sheet")) return original;
        String sheet =
                switch (name) {
                    case "lowpressuretank" -> "aluminum_sheet";
                    case "highpressuretank" -> "titanium_sheet";
                    case "pressuretank" -> "steel_sheet";
                    case "superhighpressuretank" -> "titanium_iridium_sheet";
                    default -> null;
                };
        return sheet == null
                ? original
                : new ItemStack(
                        BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath("adv_rocketry", sheet)),
                        count(entry));
    }

    private static void checkInputs(GameTestHelper helper, String name, JsonObject original, ProcessingRecipe recipe) {
        var expected = entries(original, "ingredients");
        List<SizedIngredient> items = new ArrayList<>(recipe.requiredItems());
        List<SizedFluidIngredient> fluids = new ArrayList<>(recipe.fluidInputs());
        helper.assertTrue(expected.size() == items.size() + fluids.size(), "Ingredient count changed: " + name);
        for (var entry : expected) {
            if (entry.has("fluid")) {
                FluidStack stack = new FluidStack(fluid(entry), count(entry));
                var match = fluids.stream()
                        .filter(ingredient -> ingredient.amount() == stack.getAmount() && ingredient.test(stack))
                        .findFirst();
                helper.assertTrue(match.isPresent(), "Fluid input changed: " + name);
                fluids.remove(match.get());
            } else {
                ItemStack stack = item(entry).copyWithCount(count(entry));
                ItemStack expectedStack = tankInput(name, entry, stack);
                var match = items.stream()
                        .filter(ingredient -> ingredient.count() == count(entry)
                                && !expectedStack.isEmpty()
                                && ingredient.ingredient().test(expectedStack))
                        .findFirst();
                helper.assertTrue(match.isPresent(), "Item input changed: " + name + " " + entry);
                items.remove(match.get());
            }
        }
    }

    private static void checkOutputs(GameTestHelper helper, String name, JsonObject original, ProcessingRecipe recipe) {
        var expected = entries(original, "results");
        List<ProcessingOutput> items = new ArrayList<>(recipe.outputs());
        List<FluidStack> fluids = new ArrayList<>(recipe.fluidOutputs());
        helper.assertTrue(expected.size() == items.size() + fluids.size(), "Result count changed: " + name);
        for (var entry : expected) {
            if (entry.has("fluid")) {
                Fluid fluid = fluid(entry);
                var match = fluids.stream()
                        .filter(stack -> stack.is(fluid) && stack.getAmount() == count(entry))
                        .findFirst();
                helper.assertTrue(match.isPresent(), "Fluid result changed: " + name);
                fluids.remove(match.get());
            } else {
                ItemStack stack = item(entry);
                var match = items.stream()
                        .filter(output -> output.count() == count(entry)
                                && !stack.isEmpty()
                                && (entry.has("ore")
                                        ? stack.typeHolder()
                                                .tags()
                                                .anyMatch(tag -> output.stack().is(tag))
                                        : output.matches(stack)))
                        .findFirst();
                helper.assertTrue(match.isPresent(), "Item result changed: " + name + " " + entry);
                items.remove(match.get());
            }
        }
    }

    @GameTest(template = "empty")
    public static void originalCraftingOutputs(GameTestHelper helper) throws Exception {
        var rows = fixture("original-crafting-outputs.json");
        for (var entry : rows) {
            var row = entry.getAsJsonArray();
            String name = row.get(1).getAsString();
            if (name.equals("advbipropellantengine")
                    || name.equals("bipropellantengine")
                    || name.equals("blockbipropellantfueltank")
                    || name.equals("blockoxidizerfueltank")) {
                helper.assertTrue(
                        ProcessingRecipes.byId(helper.getLevel(), Identifier.parse("adv_rocketry:legacy/" + name))
                                .isEmpty(),
                        "Retired rocket recipe is still available: " + name);
                continue;
            }
            var original = row.get(2).getAsJsonObject();
            var expected = LegacyArtifactIds.resolve(
                    Identifier.parse(original.get("item").getAsString().toLowerCase(Locale.ROOT)),
                    original.has("data") ? original.get("data").getAsInt() : 0);
            helper.assertTrue(expected != null, "Original output does not resolve: " + name);
            var recipe = ProcessingRecipes.byId(helper.getLevel(), Identifier.parse("adv_rocketry:legacy/" + name))
                    .orElseThrow();
            var crafting = (CraftingRecipe) recipe.value();
            var probe = CraftingProbe.input(crafting);
            helper.assertTrue(probe != null, "Original recipe has no available ingredients: " + name);
            var actual = crafting.assemble(probe);
            helper.assertTrue(
                    BuiltInRegistries.ITEM.getKey(actual.getItem()).equals(expected),
                    "Original output changed: " + name + " expected " + expected + " got " + actual);
            helper.assertTrue(
                    actual.getCount()
                            == (original.has("count") ? original.get("count").getAsInt() : 1),
                    "Original output count changed: " + name);
        }
        helper.assertTrue(rows.size() == 140, "Incomplete original recipe inventory");
        helper.succeed();
    }
}
