// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.orbit;

import advRocketry.DataRegistries;
import advRocketry.util.IdOrTag;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.items.IItemHandler;

/** Original asteroid definitions, seeded surveys and research-weighted harvests. */
public final class AsteroidCatalog {
    public record Ore(Identifier item, float weight) {
        public static final Codec<Ore> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                        Identifier.CODEC.fieldOf("item").forGetter(Ore::item),
                        ExtraCodecs.POSITIVE_FLOAT.fieldOf("weight").forGetter(Ore::weight))
                .apply(instance, Ore::new));
    }

    public record SurveyEntry(Identifier item, int count, int midpoint, int variability) {}

    public record Definition(
            int distance,
            int mass,
            float massVariability,
            float richness,
            float richnessVariability,
            float probability,
            float timeMultiplier,
            Identifier base,
            List<Ore> ores,
            List<IdOrTag> requiredArtifacts) {
        public Definition(
                int distance,
                int mass,
                float massVariability,
                float richness,
                float richnessVariability,
                float probability,
                float timeMultiplier,
                Identifier base,
                List<Ore> ores) {
            this(
                    distance,
                    mass,
                    massVariability,
                    richness,
                    richnessVariability,
                    probability,
                    timeMultiplier,
                    base,
                    ores,
                    List.of());
        }

        private static final Codec<Float> NON_NEGATIVE = Codec.floatRange(0, Float.MAX_VALUE);
        public static final Codec<Definition> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                        ExtraCodecs.NON_NEGATIVE_INT.fieldOf("distance").forGetter(Definition::distance),
                        ExtraCodecs.POSITIVE_INT.fieldOf("mass").forGetter(Definition::mass),
                        NON_NEGATIVE.optionalFieldOf("mass_variability", 0f).forGetter(Definition::massVariability),
                        NON_NEGATIVE.optionalFieldOf("richness", 0f).forGetter(Definition::richness),
                        NON_NEGATIVE
                                .optionalFieldOf("richness_variability", 0f)
                                .forGetter(Definition::richnessVariability),
                        NON_NEGATIVE.optionalFieldOf("probability", 0f).forGetter(Definition::probability),
                        NON_NEGATIVE.optionalFieldOf("time_multiplier", 1f).forGetter(Definition::timeMultiplier),
                        Identifier.CODEC
                                .optionalFieldOf("base", Identifier.withDefaultNamespace("cobblestone"))
                                .forGetter(Definition::base),
                        Ore.CODEC.listOf().optionalFieldOf("ores", List.of()).forGetter(Definition::ores),
                        IdOrTag.CODEC
                                .listOf()
                                .optionalFieldOf("required_artifacts", List.of())
                                .forGetter(Definition::requiredArtifacts))
                .apply(instance, Definition::new));

        public Asteroid named(Identifier id) {
            return new Asteroid(
                    id.toString(),
                    id.toLanguageKey("asteroid"),
                    distance,
                    mass,
                    massVariability,
                    richness,
                    richnessVariability,
                    probability,
                    timeMultiplier,
                    base,
                    ores,
                    requiredArtifacts);
        }
    }

    public record Asteroid(
            String id,
            String name,
            int distance,
            int mass,
            float massVariability,
            float richness,
            float richnessVariability,
            float probability,
            float timeMultiplier,
            Identifier base,
            List<Ore> ores,
            List<IdOrTag> requiredArtifacts) {
        public Component displayName() {
            return Component.translatable(name);
        }

        public boolean unlocked(IItemHandler artifacts) {
            for (IdOrTag requirement : requiredArtifacts) {
                int found = 0;
                for (int slot = 0; slot < artifacts.getSlots(); slot++) {
                    ItemStack stack = artifacts.getStackInSlot(slot);
                    if (requirement.matches(stack)) found += stack.getCount();
                }
                if (found < requirement.count()) return false;
            }
            return true;
        }
    }

    private AsteroidCatalog() {}

    public static List<Asteroid> types(RegistryAccess registries) {
        return registries
                .lookup(DataRegistries.ASTEROID)
                .map(registry -> registry.entrySet().stream()
                        .sorted(Comparator.comparing(entry -> entry.getKey().identifier()))
                        .map(entry -> entry.getValue().named(entry.getKey().identifier()))
                        .toList())
                .orElse(List.of());
    }

    public static boolean usesArtifacts(RegistryAccess registries) {
        for (Asteroid asteroid : types(registries))
            if (!asteroid.requiredArtifacts().isEmpty()) return true;
        return false;
    }

    public static boolean isArtifact(RegistryAccess registries, ItemStack stack) {
        if (stack.isEmpty()) return false;
        for (Asteroid asteroid : types(registries))
            for (IdOrTag requirement : asteroid.requiredArtifacts()) if (requirement.matches(stack)) return true;
        return false;
    }

    public static Asteroid get(RegistryAccess registries, String id) {
        Identifier key = Identifier.tryParse(id);
        if (key == null) return null;
        return registries
                .lookup(DataRegistries.ASTEROID)
                .flatMap(registry -> registry.getOptional(key))
                .map(definition -> definition.named(key))
                .orElse(null);
    }

    public static CompoundTag save(Asteroid asteroid) {
        CompoundTag tag = new CompoundTag();
        tag.putString("id", asteroid.id());
        tag.putString("name", asteroid.name());
        tag.putInt("distance", asteroid.distance());
        tag.putInt("mass", asteroid.mass());
        tag.putFloat("mass_variability", asteroid.massVariability());
        tag.putFloat("richness", asteroid.richness());
        tag.putFloat("richness_variability", asteroid.richnessVariability());
        tag.putFloat("probability", asteroid.probability());
        tag.putFloat("time_multiplier", asteroid.timeMultiplier());
        tag.putString("base", asteroid.base().toString());
        ListTag ores = new ListTag();
        for (Ore ore : asteroid.ores()) {
            CompoundTag data = new CompoundTag();
            data.putString("item", ore.item().toString());
            data.putFloat("weight", ore.weight());
            ores.add(data);
        }
        tag.put("ores", ores);
        if (!asteroid.requiredArtifacts().isEmpty())
            tag.put("required_artifacts", IdOrTag.save(asteroid.requiredArtifacts()));
        return tag;
    }

    public static Asteroid load(CompoundTag tag) {
        List<Ore> ores = new ArrayList<>();
        for (Tag entry : tag.getListOrEmpty("ores")) {
            CompoundTag ore = (CompoundTag) entry;
            ores.add(new Ore(Identifier.parse(ore.getStringOr("item", "")), ore.getFloatOr("weight", 0F)));
        }
        return new Asteroid(
                tag.getStringOr("id", ""),
                tag.getStringOr("name", ""),
                tag.getIntOr("distance", 0),
                tag.getIntOr("mass", 0),
                tag.getFloatOr("mass_variability", 0F),
                tag.getFloatOr("richness", 0F),
                tag.getFloatOr("richness_variability", 0F),
                tag.getFloatOr("probability", 0F),
                tag.getFloatOr("time_multiplier", 0F),
                Identifier.parse(tag.getStringOr("base", "")),
                List.copyOf(ores),
                IdOrTag.load(tag.getListOrEmpty("required_artifacts")));
    }

    public static List<ItemStack> harvest(Asteroid asteroid, long seed, int compositionData, int massData) {
        Random bonusRandom = new Random(seed ^ 0x9e3779b97f4a7c15L);
        List<ItemStack> results = new ArrayList<>();
        for (SurveyEntry entry : survey(asteroid, seed, 0, 0)) {
            int count = entry.count();
            if (bonusRandom.nextFloat() < compositionData / (float) AsteroidChipItem.MAX_DATA)
                count = (int) (count * 1.25f);
            if (bonusRandom.nextFloat() < massData / (float) AsteroidChipItem.MAX_DATA) count = (int) (count * 1.25f);
            add(results, entry.item(), count);
        }
        return results;
    }

    public static List<SurveyEntry> survey(Asteroid asteroid, long seed, int compositionData, int massData) {
        Random random = new Random(seed);
        float uncertainty = 1 - (Math.clamp(compositionData, 0, 2000) + Math.clamp(massData, 0, 2000)) / 4000f;
        int mass = Math.max(1, (int) (asteroid.mass()
                + (random.nextFloat() * asteroid.massVariability() - asteroid.massVariability() / 2)
                        * asteroid.mass()));
        int oreCount = (int) Math.clamp(
                mass
                        * (asteroid.richness()
                                + random.nextFloat() * asteroid.richnessVariability()
                                - asteroid.richnessVariability() / 2),
                0,
                mass);
        List<SurveyEntry> results = new ArrayList<>();
        if (asteroid.ores().isEmpty()) oreCount = 0;
        int baseCount = mass - oreCount;
        int baseVariance = (int) (uncertainty * baseCount);
        int baseOffset = (int) (baseVariance * random.nextFloat() - uncertainty * baseVariance / 2);
        results.add(new SurveyEntry(
                asteroid.base(), baseCount, Math.max(baseVariance, baseCount + baseOffset), baseVariance));
        float totalWeight = 0;
        for (Ore ore : asteroid.ores()) totalWeight += ore.weight();
        int[] counts = new int[asteroid.ores().size()];
        for (int i = 0; i < oreCount; i++) {
            float choice = random.nextFloat();
            float lower = 0;
            for (int ore = 0; ore < counts.length; ore++) {
                float upper = lower + asteroid.ores().get(ore).weight() / totalWeight;
                if (choice >= lower && choice <= upper) {
                    counts[ore]++;
                    break;
                }
                lower = upper;
            }
        }
        for (int i = 0; i < counts.length; i++) {
            int count = counts[i];
            if (count <= 0) continue;
            int variance = (int) (uncertainty * random.nextFloat() * count);
            int offset = (int) (variance * random.nextFloat() - variance / 2f);
            results.add(new SurveyEntry(
                    asteroid.ores().get(i).item(), count, Math.max(variance, count + offset), variance));
        }
        return results;
    }

    private static void add(List<ItemStack> results, Identifier id, int amount) {
        Item item = BuiltInRegistries.ITEM.getOptional(id).orElse(Items.AIR);
        if (item == Items.AIR || amount <= 0) return;
        int maximum = item.getDefaultMaxStackSize();
        while (amount > 0) {
            int count = Math.min(amount, maximum);
            results.add(new ItemStack(item, count));
            amount -= count;
        }
    }
}
