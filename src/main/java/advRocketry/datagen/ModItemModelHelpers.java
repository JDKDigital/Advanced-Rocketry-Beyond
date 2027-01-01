package advRocketry.datagen;

import advRocketry.Main;
import advRocketry.life.SpaceSuitItem;
import advRocketry.life.client.SpaceSuitModel;
import advRocketry.processing.ProcessingRegistry;
import advRocketry.processing.client.ProcessingClient;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiConsumer;
import net.minecraft.client.data.models.ItemModelOutput;
import net.minecraft.client.data.models.model.ItemModelUtils;
import net.minecraft.client.data.models.model.ModelInstance;
import net.minecraft.client.renderer.item.EmptyModel;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.client.model.item.DynamicFluidContainerModel;

abstract class ModItemModelHelpers {
    private final ItemModelOutput itemOutput;
    private final BiConsumer<Identifier, ModelInstance> modelOutput;
    private final Map<Identifier, ModelJson> models = new LinkedHashMap<>();
    private final Set<Item> defined = new HashSet<>();

    ModItemModelHelpers(ItemModelOutput itemOutput, BiConsumer<Identifier, ModelInstance> modelOutput) {
        this.itemOutput = itemOutput;
        this.modelOutput = modelOutput;
    }

    static Identifier location(String path) {
        return path.contains(":") ? Identifier.parse(path) : Identifier.fromNamespaceAndPath(Main.MODID, path);
    }

    abstract void registerModels();

    void run() {
        registerModels();
        models.forEach((id, model) -> modelOutput.accept(id, model::toJson));
    }

    ModelJson getBuilder(String path) {
        return models.computeIfAbsent(location(path), id -> new ModelJson());
    }

    void define(String itemPath, ItemModel.Unbaked model) {
        Identifier id = location(itemPath);
        if (!BuiltInRegistries.ITEM.containsKey(id)) return;
        Item item = BuiltInRegistries.ITEM.getValue(id);
        if (defined.add(item)) itemOutput.accept(item, model);
    }

    void model(String path, String parent, String renderType, boolean ambientOcclusion, String... textures) {
        ModelJson builder = getBuilder(path).parent(location(parent).toString());
        for (int index = 0; index < textures.length; index += 2)
            builder.texture(textures[index], ModBlockStateHelpers.textureLocation(textures[index + 1]));
        if ("minecraft:translucent".equals(renderType)) builder.forceTranslucent();
        if (!ambientOcclusion) builder.ao(false);
        if (path.startsWith("item/")) define(path.substring(5), plain(path.substring(5), location(path)));
    }

    void existing(String name) {
        define(name, plain(name, location("item/" + name)));
    }

    private static ItemModel.Unbaked plain(String itemPath, Identifier model) {
        boolean jetpack = itemPath.equals("jetpack") || itemPath.equals("electric_jetpack");
        if (jetpack || BuiltInRegistries.ITEM.getValue(location(itemPath)) instanceof SpaceSuitItem) {
            var base = ItemModelUtils.plainModel(model);
            var primary = suitColor(model.withSuffix("_primary"), false);
            return jetpack || itemPath.equals("space_helmet") || itemPath.equals("space_chestplate")
                    ? ItemModelUtils.composite(base, primary, suitColor(model.withSuffix("_secondary"), true))
                    : ItemModelUtils.composite(base, primary);
        }
        return ProcessingRegistry.COLORS.containsKey(itemPath) && ProcessingRegistry.PART_ITEMS.containsKey(itemPath)
                ? ItemModelUtils.tintedModel(model, new ProcessingClient.PartTint())
                : ItemModelUtils.plainModel(model);
    }

    private static ItemModel.Unbaked suitColor(Identifier model, boolean secondary) {
        var tint = new SpaceSuitModel.Tint(secondary);
        return ItemModelUtils.conditional(tint, ItemModelUtils.tintedModel(model, tint), new EmptyModel.Unbaked());
    }

    void bucket(String path, String fluid) {
        Fluid value = BuiltInRegistries.FLUID.getValue(Identifier.parse(fluid));
        DynamicFluidContainerModel.Textures textures = new DynamicFluidContainerModel.Textures(
                Optional.empty(),
                Optional.of(new Material(Identifier.withDefaultNamespace("item/bucket"))),
                Optional.of(new Material(Identifier.fromNamespaceAndPath("neoforge", "item/mask/bucket_fluid"))),
                Optional.empty());
        define(path.substring(5), new DynamicFluidContainerModel.Unbaked(textures, value, true, true, true));
    }
}
