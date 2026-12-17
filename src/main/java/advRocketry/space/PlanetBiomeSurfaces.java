package advRocketry.space;

import advRocketry.Main;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.material.MaterialRules;
import net.minecraft.world.level.levelgen.material.condition.BiomeCondition;
import net.minecraft.world.level.levelgen.material.rule.BandlandsRule;
import net.minecraft.world.level.levelgen.material.rule.BlockRule;
import net.minecraft.world.level.levelgen.material.rule.ConditionRule;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;
import net.minecraft.world.level.levelgen.material.rule.OreVeinRule;
import net.minecraft.world.level.levelgen.material.rule.SequenceRule;

/** Reuse installed biome surface materials without importing dimension terrain or bedrock roofs. */
public final class PlanetBiomeSurfaces {
    private PlanetBiomeSurfaces() {}

    public static List<MaterialRule> rules(RegistryAccess registries, List<Holder<Biome>> biomes) {
        var settings = registries.lookupOrThrow(Registries.NOISE_SETTINGS);
        var ops = registries.createSerializationContext(JsonOps.INSTANCE);
        Map<ResourceKey<NoiseGeneratorSettings>, List<Holder<Biome>>> groups = new LinkedHashMap<>();
        List<MaterialRule> result = new ArrayList<>();
        for (Holder<Biome> biome : biomes) {
            var key = biome.unwrapKey().orElseThrow();
            if (key.identifier().getNamespace().equals(Main.MODID)) continue;
            var dimension = biome.is(BiomeTags.IS_NETHER)
                    ? NoiseGeneratorSettings.NETHER
                    : biome.is(BiomeTags.IS_END) ? NoiseGeneratorSettings.END : NoiseGeneratorSettings.OVERWORLD;
            groups.computeIfAbsent(dimension, id -> new ArrayList<>()).add(biome);
        }
        for (var group : groups.entrySet()) {
            MaterialRule source = withoutBedrock(
                    settings.getOrThrow(group.getKey()).value().materialRule().value(), ops);
            if (source == null) continue;
            result.add(MaterialRules.ifTrue(new BiomeCondition(HolderSet.direct(group.getValue())), source));
        }
        return List.copyOf(result);
    }

    private static MaterialRule withoutBedrock(MaterialRule rule, DynamicOps<JsonElement> ops) {
        return switch (rule) {
            case MaterialRule.HolderHolder(Holder<MaterialRule> holder) -> withoutBedrock(holder.value(), ops);
            case BlockRule block -> block.resultState().is(Blocks.BEDROCK) ? null : block;
            case OreVeinRule ignored -> null;
            case BandlandsRule bands -> bands;
            case ConditionRule condition -> {
                MaterialRule child = withoutBedrock(condition.thenRun(), ops);
                yield child == null ? null : new ConditionRule(condition.ifTrue(), child);
            }
            case SequenceRule sequence -> {
                List<MaterialRule> children = new ArrayList<>();
                for (MaterialRule child : sequence.sequence()) {
                    MaterialRule filtered = withoutBedrock(child, ops);
                    if (filtered != null) children.add(filtered);
                }
                yield children.isEmpty() ? null : new SequenceRule(List.copyOf(children));
            }
            default -> {
                JsonElement filtered = withoutBedrock(
                        MaterialRule.DIRECT_CODEC.encodeStart(ops, rule).getOrThrow());
                yield filtered == null
                        ? null
                        : MaterialRule.DIRECT_CODEC.parse(ops, filtered).getOrThrow();
            }
        };
    }

    private static boolean bedrock(JsonElement state) {
        JsonElement name = state.isJsonObject() ? state.getAsJsonObject().get("Name") : state;
        return name != null && name.isJsonPrimitive() && name.getAsString().equals("minecraft:bedrock");
    }

    private static JsonElement withoutBedrock(JsonElement value) {
        if (value.isJsonArray()) {
            JsonArray array = new JsonArray();
            for (JsonElement child : value.getAsJsonArray()) {
                JsonElement filtered = withoutBedrock(child);
                if (filtered != null) array.add(filtered);
            }
            return array;
        }
        if (!value.isJsonObject()) return value;
        JsonObject rule = value.getAsJsonObject().deepCopy();
        if (rule.has("result_state") && bedrock(rule.get("result_state"))) return null;
        if (rule.has("then_run")) {
            JsonElement child = withoutBedrock(rule.get("then_run"));
            if (child == null) return null;
            rule.add("then_run", child);
        }
        if (rule.has("sequence")) {
            JsonArray children = new JsonArray();
            for (JsonElement child : rule.getAsJsonArray("sequence")) {
                JsonElement filtered = withoutBedrock(child);
                if (filtered != null) children.add(filtered);
            }
            if (children.isEmpty()) return null;
            rule.add("sequence", children);
        }
        // TerraBlender and other providers can wrap rule maps under their own codec fields.
        for (String key : List.copyOf(rule.keySet())) {
            if (key.equals("then_run") || key.equals("sequence")) continue;
            JsonElement child = withoutBedrock(rule.get(key));
            if (child == null) {
                if (rule.has("type")) return null;
                rule.remove(key);
            } else rule.add(key, child);
        }
        return rule;
    }
}
