package advRocketry.datagen;

import advRocketry.Main;
import advRocketry.client.model.ConnectedModelLoader;
import com.mojang.math.Quadrant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.client.data.models.BlockModelGenerators;
import net.minecraft.client.data.models.MultiVariant;
import net.minecraft.client.data.models.blockstates.BlockModelDefinitionGenerator;
import net.minecraft.client.data.models.blockstates.MultiPartGenerator;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelDispatcher;
import net.minecraft.client.renderer.block.dispatch.Variant;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.random.Weighted;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.neoforged.neoforge.client.model.generators.loaders.ObjModelBuilder;

abstract class ModBlockStateHelpers {
    private record Spec(String model, int x, int y) {}

    private record StateGenerator(Block block, Map<String, BlockStateModel.Unbaked> variants)
            implements BlockModelDefinitionGenerator {
        @Override
        public BlockStateModelDispatcher create() {
            return new BlockStateModelDispatcher(
                    Optional.of(new BlockStateModelDispatcher.SimpleModelSelectors(variants)), Optional.empty());
        }
    }

    final BlockModelGenerators generators;
    private final Map<Identifier, ModelJson> models = new LinkedHashMap<>();
    private final Set<Identifier> connectedModels = new HashSet<>();
    private final Map<Block, Map<String, List<Spec>>> variants = new LinkedHashMap<>();
    private final List<MultiPartGenerator> multiparts = new ArrayList<>();

    ModBlockStateHelpers(BlockModelGenerators generators) {
        this.generators = generators;
    }

    static Identifier location(String path) {
        return path.contains(":") ? Identifier.parse(path) : Identifier.fromNamespaceAndPath(Main.MODID, path);
    }

    abstract void registerStatesAndModels();

    void run() {
        registerStatesAndModels();
        models.forEach((id, model) -> generators.modelOutput.accept(id, model::toJson));
        variants.forEach((block, states) -> {
            Map<String, BlockStateModel.Unbaked> resolved = new LinkedHashMap<>();
            states.forEach((key, specs) -> resolved.put(key, unbaked(specs)));
            generators.blockStateOutput.accept(new StateGenerator(block, resolved));
        });
        multiparts.forEach(generators.blockStateOutput);
    }

    ModelJson getBuilder(String path) {
        return models.computeIfAbsent(location(path), id -> new ModelJson());
    }

    void model(String path, String parent, String renderType, boolean ambientOcclusion, String... textures) {
        ModelJson builder = getBuilder(path).parent(location(parent).toString());
        for (int index = 0; index < textures.length; index += 2)
            builder.texture(textures[index], textureLocation(textures[index + 1]));
        if ("minecraft:translucent".equals(renderType)) builder.forceTranslucent();
        if (!ambientOcclusion) builder.ao(false);
    }

    static String textureLocation(String value) {
        return value.startsWith("#") ? value : location(value).toString();
    }

    ModelJson obj(String path, String model, String particle) {
        ModelJson builder = getBuilder(path)
                .parent("minecraft:block/block")
                .texture("particle", textureLocation(particle))
                .texture("texture", textureLocation(particle))
                .loader(new ObjModelBuilder()
                        .modelLocation(location(model))
                        .flipV(true)
                        .automaticCulling(false));
        return builder;
    }

    void connected(String path, String folder, int tint, String... connectWith) {
        String renderType = path.endsWith("_crystal_block") ? "minecraft:translucent" : null;
        connectedWithRenderType(path, folder, tint, renderType, connectWith);
    }

    void connectedWithRenderType(String path, String folder, int tint, String renderType, String... connectWith) {
        ModelJson builder = getBuilder(path)
                .parent("minecraft:block/cube_all")
                .texture("all", textureLocation(folder + "/base"))
                .texture("particle", textureLocation(folder + "/base"));
        if ("minecraft:translucent".equals(renderType)) builder.forceTranslucent();
        for (String variant : new String[] {"base", "horizontal", "vertical", "corner", "center"})
            builder.texture(variant, textureLocation(folder + "/" + variant));
        ConnectedModelBuilder loader = new ConnectedModelBuilder().tint(tint);
        if (path.equals("block/solar_panel") || path.equals("block/solar_array_panel")) loader.height(2);
        for (String block : connectWith) loader.connectWith(block);
        builder.loader(loader);
        connectedModels.add(location(path));
    }

    void connectedEnds(String path, String folder) {
        ModelJson builder = getBuilder(path);
        for (String face : new String[] {"up", "down"})
            for (String variant : new String[] {"base", "horizontal", "vertical", "corner", "center"})
                builder.texture(face + "_" + variant, textureLocation(folder + "/" + face + "/" + variant));
    }

    void states(String name, Map<String, int[]> rotations, String... models) {
        Block block = BuiltInRegistries.BLOCK.getValue(location(name));
        Map<String, List<Spec>> states = variants.computeIfAbsent(block, key -> new LinkedHashMap<>());
        for (int index = 0; index < models.length; index += 2)
            for (var rotation : rotations.entrySet())
                for (BlockState state : block.getStateDefinition().getPossibleStates())
                    if (matches(state, models[index]) && matches(state, rotation.getKey()))
                        states.put(
                                key(state),
                                List.of(new Spec(models[index + 1], rotation.getValue()[0], rotation.getValue()[1])));
    }

    void weighted(String name, String... modelPaths) {
        Block block = BuiltInRegistries.BLOCK.getValue(location(name));
        Map<String, List<Spec>> states = variants.computeIfAbsent(block, key -> new LinkedHashMap<>());
        List<Spec> specs = new ArrayList<>();
        for (String path : modelPaths) specs.add(new Spec(path, 0, 0));
        for (BlockState state : block.getStateDefinition().getPossibleStates()) states.put(key(state), specs);
    }

    MultiPartGenerator multipart(Block block) {
        MultiPartGenerator generator = MultiPartGenerator.multiPart(block);
        multiparts.add(generator);
        return generator;
    }

    static MultiVariant rotated(String model, int x, int y) {
        return new MultiVariant(WeightedList.of(variant(new Spec(model, x, y))));
    }

    private BlockStateModel.Unbaked unbaked(List<Spec> specs) {
        if (specs.size() == 1 && connectedModels.contains(location(specs.get(0).model())))
            return new ConnectedModelLoader.BlockModel(location(specs.get(0).model()));
        List<Weighted<Variant>> list = new ArrayList<>();
        for (Spec spec : specs) list.add(new Weighted<>(variant(spec), 1));
        return new MultiVariant(WeightedList.of(list)).toUnbaked();
    }

    private static Variant variant(Spec spec) {
        return new Variant(location(spec.model()))
                .withXRot(Quadrant.values()[spec.x() / 90 % 4])
                .withYRot(Quadrant.values()[spec.y() / 90 % 4]);
    }

    private static String key(BlockState state) {
        return state.getValues()
                .sorted(Comparator.comparing(value -> value.property().getName()))
                .map(Property.Value::toString)
                .collect(Collectors.joining(","));
    }

    private static boolean matches(BlockState state, String properties) {
        if (properties.isEmpty()) return true;
        for (String pair : properties.split(",")) {
            String[] parts = pair.split("=");
            if (!hasValue(state, state.getBlock().getStateDefinition().getProperty(parts[0]), parts[1])) return false;
        }
        return true;
    }

    private static <T extends Comparable<T>> boolean hasValue(BlockState state, Property<T> property, String value) {
        return state.getValue(property).equals(property.getValue(value).orElseThrow());
    }
}
