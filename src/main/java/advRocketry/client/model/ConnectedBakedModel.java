package advRocketry.client.model;

import com.mojang.math.Quadrant;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockModelRotation;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.cuboid.CuboidFace;
import net.minecraft.client.resources.model.cuboid.FaceBakery;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.DynamicBlockStateModel;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

public final class ConnectedBakedModel implements DynamicBlockStateModel {
    private static final Direction[] RIGHT = new Direction[6];
    private static final Direction[] DOWN = new Direction[6];

    static {
        axes(Direction.NORTH, Direction.WEST, Direction.DOWN);
        axes(Direction.SOUTH, Direction.EAST, Direction.DOWN);
        axes(Direction.WEST, Direction.SOUTH, Direction.DOWN);
        axes(Direction.EAST, Direction.NORTH, Direction.DOWN);
        axes(Direction.UP, Direction.EAST, Direction.SOUTH);
        axes(Direction.DOWN, Direction.EAST, Direction.NORTH);
    }

    private final BakedQuad[][][] quads;
    private final Material.Baked particle;
    private final boolean ambientOcclusion;
    private final Set<Identifier> connectWith;
    private final boolean insetTop;
    private final int materialFlags;

    ConnectedBakedModel(
            BakedQuad[][][] quads,
            Material.Baked particle,
            boolean ambientOcclusion,
            Set<Identifier> connectWith,
            boolean insetTop) {
        this.insetTop = insetTop;
        this.quads = quads;
        this.particle = particle;
        this.ambientOcclusion = ambientOcclusion;
        this.connectWith = connectWith;
        int flags = 0;
        for (BakedQuad[][] face : quads)
            for (BakedQuad[] quadrant : face)
                for (BakedQuad quad : quadrant) flags |= quad.materialInfo().flags();
        this.materialFlags = flags;
    }

    private static void axes(Direction face, Direction right, Direction down) {
        RIGHT[face.ordinal()] = right;
        DOWN[face.ordinal()] = down;
    }

    static BakedQuad[][][] bake(ModelBaker baker, Material.Baked[][] faceSprites, int tint, float height) {
        BakedQuad[][][] result = new BakedQuad[6][4][faceSprites[0].length];
        for (Direction face : Direction.values()) {
            Material.Baked[] sprites = faceSprites[face == Direction.UP ? 1 : face == Direction.DOWN ? 2 : 0];
            for (int quadrant = 0; quadrant < 4; quadrant++) {
                float u0 = (quadrant & 1) * 8, v0 = (quadrant >> 1) * 8, u1 = u0 + 8, v1 = v0 + 8;
                Vector3f[] box = box(face, u0, v0, u1, v1);
                box[0].y *= height / 16;
                box[1].y *= height / 16;
                CuboidFace.UVs uvs = new CuboidFace.UVs(
                        u0,
                        face.getAxis().isHorizontal() ? v0 * height / 16 : v0,
                        u1,
                        face.getAxis().isHorizontal() ? v1 * height / 16 : v1);
                for (int variant = 0; variant < sprites.length; variant++)
                    result[face.ordinal()][quadrant][variant] = FaceBakery.bakeQuad(
                            baker,
                            box[0],
                            box[1],
                            new CuboidFace(face, tint, "", uvs, Quadrant.R0),
                            sprites[variant],
                            face,
                            BlockModelRotation.IDENTITY,
                            null,
                            true,
                            0);
            }
        }
        return result;
    }

    static List<BakedQuad> itemQuads(BakedQuad[][][] quads) {
        List<BakedQuad> itemQuads = new ArrayList<>(24);
        for (Direction face : Direction.values())
            for (int quadrant = 0; quadrant < 4; quadrant++) itemQuads.add(quads[face.ordinal()][quadrant][0]);
        return itemQuads;
    }

    private static Vector3f[] box(Direction face, float u0, float v0, float u1, float v1) {
        return switch (face) {
            case NORTH -> new Vector3f[] {new Vector3f(16 - u1, 16 - v1, 0), new Vector3f(16 - u0, 16 - v0, 16)};
            case SOUTH -> new Vector3f[] {new Vector3f(u0, 16 - v1, 0), new Vector3f(u1, 16 - v0, 16)};
            case WEST -> new Vector3f[] {new Vector3f(0, 16 - v1, u0), new Vector3f(16, 16 - v0, u1)};
            case EAST -> new Vector3f[] {new Vector3f(0, 16 - v1, 16 - u1), new Vector3f(16, 16 - v0, 16 - u0)};
            case UP -> new Vector3f[] {new Vector3f(u0, 0, v0), new Vector3f(u1, 16, v1)};
            case DOWN -> new Vector3f[] {new Vector3f(u0, 0, 16 - v1), new Vector3f(u1, 16, 16 - v0)};
        };
    }

    private byte[] variants(BlockAndTintGetter level, BlockPos pos, BlockState state) {
        byte[] variants = new byte[24];
        for (Direction face : Direction.values()) {
            Direction right = RIGHT[face.ordinal()], down = DOWN[face.ordinal()];
            for (int quadrant = 0; quadrant < 4; quadrant++) {
                Direction side = (quadrant & 1) == 0 ? right.getOpposite() : right;
                Direction vertical = (quadrant >> 1) == 0 ? down.getOpposite() : down;
                boolean h = connects(level, pos, state, face, pos.relative(side));
                boolean v = connects(level, pos, state, face, pos.relative(vertical));
                boolean d = connects(level, pos, state, face, pos.relative(side).relative(vertical));
                variants[face.ordinal() * 4 + quadrant] = (byte) (!h && !v ? 0 : h && !v ? 1 : !h ? 2 : d ? 4 : 3);
            }
        }
        return variants;
    }

    private boolean connects(BlockAndTintGetter level, BlockPos pos, BlockState state, Direction face, BlockPos other) {
        return matches(state, level.getBlockState(other)) && !matches(state, level.getBlockState(other.relative(face)));
    }

    private boolean matches(BlockState self, BlockState other) {
        return other.getRenderShape() == RenderShape.MODEL
                && (other.getBlock() == self.getBlock()
                        || connectWith.contains(BuiltInRegistries.BLOCK.getKey(other.getBlock())));
    }

    private record GeometryKey(ByteBuffer variants, ConnectedBakedModel model) {}

    @Override
    public @Nullable Object createGeometryKey(
            BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) {
        return new GeometryKey(ByteBuffer.wrap(variants(level, pos, state)), this);
    }

    @Override
    public void collectParts(
            BlockAndTintGetter level,
            BlockPos pos,
            BlockState state,
            RandomSource random,
            List<BlockStateModelPart> parts) {
        byte[] variants = variants(level, pos, state);
        List<List<BakedQuad>> bySide = new ArrayList<>(7);
        for (int i = 0; i < 7; i++) bySide.add(List.of());
        for (Direction side : Direction.values()) {
            if (insetTop && side == Direction.UP) continue;
            List<BakedQuad> result = new ArrayList<>(4);
            for (int quadrant = 0; quadrant < 4; quadrant++)
                result.add(quads[side.ordinal()][quadrant][variants[side.ordinal() * 4 + quadrant]]);
            bySide.set(side.ordinal(), result);
        }
        if (insetTop) {
            List<BakedQuad> top = new ArrayList<>(4);
            for (int quadrant = 0; quadrant < 4; quadrant++)
                top.add(quads[Direction.UP.ordinal()][quadrant][variants[Direction.UP.ordinal() * 4 + quadrant]]);
            bySide.set(6, top);
        }
        parts.add(new Part(bySide, ambientOcclusion, particle, materialFlags));
    }

    @Override
    public Material.Baked particleMaterial() {
        return particle;
    }

    @Override
    @BakedQuad.MaterialFlags
    public int materialFlags() {
        return materialFlags;
    }

    private record Part(
            List<List<BakedQuad>> bySide,
            boolean useAmbientOcclusion,
            Material.Baked particleMaterial,
            @BakedQuad.MaterialFlags int materialFlags)
            implements BlockStateModelPart {
        @Override
        public List<BakedQuad> getQuads(@Nullable Direction direction) {
            return bySide.get(direction == null ? 6 : direction.ordinal());
        }
    }
}
