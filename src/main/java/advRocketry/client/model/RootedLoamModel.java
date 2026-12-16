package advRocketry.client.model;

import advRocketry.space.BiomeMaterials;
import java.util.List;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.DelegateBlockStateModel;
import net.neoforged.neoforge.client.model.standalone.SimpleUnbakedStandaloneModel;
import net.neoforged.neoforge.client.model.standalone.StandaloneModelKey;

public final class RootedLoamModel extends DelegateBlockStateModel {
    private static final List<String> SOIL_SUFFIXES = List.of("", "_1", "_2", "_3");
    private static final List<StandaloneModelKey<BlockStateModel>> SOIL_MODELS =
            SOIL_SUFFIXES.stream().map(RootedLoamModel::soilKey).toList();
    private final List<BlockStateModel> soil;
    private final int materialFlags;

    private RootedLoamModel(BlockStateModel exposed, List<BlockStateModel> soil) {
        super(exposed);
        this.soil = soil;
        int flags = exposed.materialFlags();
        for (BlockStateModel model : soil) flags |= model.materialFlags();
        this.materialFlags = flags;
    }

    private static StandaloneModelKey<BlockStateModel> soilKey(String suffix) {
        return new StandaloneModelKey<>(() -> "adv_rocketry:rooted_loam_covered" + suffix);
    }

    public static void registerModels(ModelEvent.RegisterStandalone event) {
        for (int i = 0; i < SOIL_SUFFIXES.size(); i++)
            event.register(
                    SOIL_MODELS.get(i),
                    SimpleUnbakedStandaloneModel.blockStateModel(
                            BiomeMaterials.id("block/rooted_loam_covered" + SOIL_SUFFIXES.get(i))));
    }

    public static void wrapModel(ModelEvent.ModifyBakingResult event) {
        var result = event.getBakingResult();
        List<BlockStateModel> soil = SOIL_MODELS.stream()
                .map(result.standaloneModels()::get)
                .filter(model -> model != null)
                .toList();
        if (soil.isEmpty()) return;
        Block loam = BiomeMaterials.block("rooted_loam");
        result.blockStateModels()
                .replaceAll((state, exposed) -> state.is(loam) ? new RootedLoamModel(exposed, soil) : exposed);
    }

    @Override
    public void collectParts(
            BlockAndTintGetter level,
            BlockPos pos,
            BlockState state,
            RandomSource random,
            List<BlockStateModelPart> parts) {
        BlockPos above = pos.above();
        BlockState cover = level.getBlockState(above);
        if (cover.canOcclude() && cover.isFaceSturdy(level, above, Direction.DOWN)) {
            soil.get(random.nextInt(soil.size())).collectParts(level, pos, state, random, parts);
            return;
        }
        delegate.collectParts(level, pos, state, random, parts);
    }

    @Override
    @BakedQuad.MaterialFlags
    public int materialFlags() {
        return materialFlags;
    }

    @Override
    @BakedQuad.MaterialFlags
    public int materialFlags(BlockAndTintGetter level, BlockPos pos, BlockState state) {
        return materialFlags;
    }
}
