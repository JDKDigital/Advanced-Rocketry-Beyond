package advRocketry.space;

import advRocketry.ModTags;
import advRocketry.processing.ProcessingFluids;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;

/** Continuous landforms for cold worlds. All fields use absolute block coordinates. */
final class ColdWorldGeology {
    private ColdWorldGeology() {}

    private static double ramp(double value) {
        return PlanetLandforms.smooth(Math.clamp(value, 0, 1));
    }

    static double hydrocarbonHeight(long seed, int sea, double x, double z) {
        // Warp the drainage districts before measuring distance to their closed basin.
        double along = Math.IEEEremainder(x + 135 * PlanetLandforms.field(seed, 601, x, z, 310), 640);
        double across = Math.IEEEremainder(z + 110 * PlanetLandforms.field(seed, 607, x, z, 285), 560);
        double reach = Math.abs(along);
        double basin = Math.hypot(along / 108, across / 74);
        double hills = PlanetLandforms.field(seed, 613, x, z, 190);
        double dunes = 4 * Math.cos(z / 8 + x / 36 + 4 * hills);
        double upland = 25 + 12 * hills + dunes;
        double valley = PlanetLandforms.mix(-13, upland, ramp((basin - .52) / 1.15));

        // A trunk and two tributaries converge at the lake. The channel bed climbs inland.
        double branch = Math.max(0, reach - 114) * .52;
        double channel = Math.min(Math.abs(across), Math.abs(Math.abs(across) - branch));
        double banks = (1 - ramp(channel / 18)) * (1 - ramp((reach - 215) / 92));
        double bed = -8 + reach * .095;
        return sea + Math.min(valley, PlanetLandforms.mix(upland, bed, banks));
    }

    private static double fracture(long seed, double x, double z) {
        return PlanetGlaciers.fracture(seed, x, z);
    }

    private static double chaos(long seed, double x, double z) {
        return ramp((PlanetLandforms.field(seed, 617, x, z, 180) - .12) / .35);
    }

    static double iceHeight(long seed, int sea, double x, double z) {
        double fault = fracture(seed, x, z);
        double ridges = 10 * (1 - ramp(Math.abs(fault - .075) / .06));
        double tilt = x * .021 + z * .012 + PlanetLandforms.field(seed, 619, x, z, 66);
        double plate = tilt - Math.floor(tilt);
        return sea
                + 22
                + 5 * PlanetLandforms.field(seed, 631, x, z, 245)
                + ridges
                + chaos(seed, x, z) * (14 * plate - 7);
    }

    static void finishIce(ChunkAccess chunk, long seed, int sea) {
        var cursor = new BlockPos.MutableBlockPos();
        var brine = BuiltInRegistries.BLOCK
                .get(ModTags.SUBSURFACE_BRINE)
                .flatMap(set -> set.stream().findFirst())
                .map(holder -> holder.value().defaultBlockState())
                .orElseGet(() ->
                        ProcessingFluids.DEFINITIONS.get("brine").block.get().defaultBlockState());
        for (int dx = 0; dx < 16; dx++) {
            for (int dz = 0; dz < 16; dz++) {
                int x = chunk.getPos().getMinBlockX() + dx, z = chunk.getPos().getMinBlockZ() + dz;
                int top = chunk.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, dx, dz);
                if (top <= chunk.getMinY()) continue;
                if (fracture(seed, x, z) < .018) {
                    chunk.setBlockState(
                            cursor.set(x, top, z),
                            Blocks.DYED_TERRACOTTA.pick(DyeColor.BROWN).defaultBlockState(),
                            3);
                }
                double lens = chaos(seed, x, z) * PlanetLandforms.field(seed, 641, x, z, 44);
                int depth = (int) (7 * ramp((lens - .16) / .55));
                int roof = Math.min(sea - 5, top - 12);
                if (depth == 0 || roof - depth <= chunk.getMinY()) continue;
                for (int dy = 0; dy < depth; dy++) {
                    chunk.setBlockState(cursor.set(x, roof - dy, z), brine, 3);
                }
                chunk.setBlockState(cursor.set(x, roof - depth, z), Blocks.CALCITE.defaultBlockState(), 3);
            }
        }
    }
}
