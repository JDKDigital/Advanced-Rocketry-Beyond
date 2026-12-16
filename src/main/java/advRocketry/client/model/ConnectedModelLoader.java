package advRocketry.client.model;

import advRocketry.Main;
import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.client.renderer.block.dispatch.BlockModelRotation;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.SingleVariant;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelDebugName;
import net.minecraft.client.resources.model.ResolvedModel;
import net.minecraft.client.resources.model.SimpleModelWrapper;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.QuadCollection;
import net.minecraft.client.resources.model.geometry.UnbakedGeometry;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.client.resources.model.sprite.TextureSlots;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterBlockStateModels;
import net.neoforged.neoforge.client.model.AbstractUnbakedModel;
import net.neoforged.neoforge.client.model.StandardModelParameters;
import net.neoforged.neoforge.client.model.UnbakedModelLoader;
import net.neoforged.neoforge.client.model.block.CustomUnbakedBlockStateModel;

public final class ConnectedModelLoader implements UnbakedModelLoader<ConnectedModelLoader.Geometry> {
    public static final Identifier ID = Identifier.fromNamespaceAndPath(Main.MODID, "connected");
    static final String[] VARIANTS = {"base", "horizontal", "vertical", "corner", "center"};
    private static final ConnectedModelLoader INSTANCE = new ConnectedModelLoader();

    private ConnectedModelLoader() {}

    public static void registerLoader(ModelEvent.RegisterLoaders event) {
        event.register(ID, INSTANCE);
    }

    public static void registerBlockStates(RegisterBlockStateModels event) {
        event.registerModel(ID, BlockModel.MAP_CODEC);
    }

    @Override
    public Geometry read(JsonObject json, JsonDeserializationContext context) {
        List<Identifier> connectWith = new ArrayList<>();
        if (json.has("connect_with"))
            for (JsonElement element : json.getAsJsonArray("connect_with"))
                connectWith.add(Identifier.parse(element.getAsString()));
        int tint = json.has("tint_index") ? json.get("tint_index").getAsInt() : -1;
        float height = json.has("height") ? json.get("height").getAsFloat() : 16;
        if (!Float.isFinite(height) || height <= 0 || height > 16)
            throw new IllegalArgumentException("Connected model height must be in (0,16]");
        return new Geometry(StandardModelParameters.parse(json, context), Set.copyOf(connectWith), tint, height);
    }

    private static Material.Baked[][] sprites(TextureSlots slots, ModelBaker baker, ModelDebugName name) {
        Material.Baked[] sides = sprites(slots, baker, name, "", null);
        return new Material.Baked[][] {
            sides, sprites(slots, baker, name, "up_", sides), sprites(slots, baker, name, "down_", sides)
        };
    }

    private static Material.Baked[] sprites(
            TextureSlots slots, ModelBaker baker, ModelDebugName name, String prefix, Material.Baked[] fallback) {
        if (fallback != null && slots.getMaterial(prefix + VARIANTS[0]) == null) return fallback;
        Material.Baked[] variants = new Material.Baked[VARIANTS.length];
        for (int i = 0; i < VARIANTS.length; i++)
            variants[i] = baker.materials().resolveSlot(slots, prefix + VARIANTS[i], name);
        return variants;
    }

    private static Material.Baked particle(
            TextureSlots slots, ModelBaker baker, ModelDebugName name, Material.Baked fallback) {
        Material particle = slots.getMaterial("particle");
        return particle == null ? fallback : baker.materials().get(particle, name);
    }

    public static final class Geometry extends AbstractUnbakedModel {
        private final Set<Identifier> connectWith;
        private final int tint;
        private final float height;

        Geometry(StandardModelParameters parameters, Set<Identifier> connectWith, int tint, float height) {
            super(parameters);
            this.connectWith = connectWith;
            this.tint = tint;
            this.height = height;
        }

        @Override
        public UnbakedGeometry geometry() {
            return (slots, baker, state, name) -> {
                BakedQuad[][][] quads = ConnectedBakedModel.bake(baker, sprites(slots, baker, name), tint, height);
                QuadCollection.Builder builder = new QuadCollection.Builder();
                for (BakedQuad quad : ConnectedBakedModel.itemQuads(quads)) builder.addUnculledFace(quad);
                return builder.build();
            };
        }

        BlockStateModel bakeBlock(ModelBaker baker, ResolvedModel model) {
            TextureSlots slots = model.getTopTextureSlots();
            Material.Baked[][] sprites = sprites(slots, baker, model);
            return new ConnectedBakedModel(
                    ConnectedBakedModel.bake(baker, sprites, tint, height),
                    particle(slots, baker, model, sprites[0][0]),
                    model.getTopAmbientOcclusion(),
                    connectWith,
                    height < 16);
        }
    }

    public record BlockModel(Identifier model) implements CustomUnbakedBlockStateModel {
        public static final MapCodec<BlockModel> MAP_CODEC = RecordCodecBuilder.mapCodec(
                instance -> instance.group(Identifier.CODEC.fieldOf("model").forGetter(BlockModel::model))
                        .apply(instance, BlockModel::new));

        @Override
        public BlockStateModel bake(ModelBaker baker) {
            ResolvedModel resolved = baker.getModel(model);
            if (resolved.wrapped() instanceof Geometry geometry) return geometry.bakeBlock(baker, resolved);
            return new SingleVariant(SimpleModelWrapper.bake(baker, resolved, BlockModelRotation.IDENTITY));
        }

        @Override
        public void resolveDependencies(Resolver resolver) {
            resolver.markDependency(model);
        }

        @Override
        public MapCodec<? extends CustomUnbakedBlockStateModel> codec() {
            return MAP_CODEC;
        }
    }
}
