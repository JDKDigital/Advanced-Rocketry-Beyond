package advRocketry.space;

import advRocketry.testing.GameTest;
import advRocketry.testing.GameTestHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;

@GameTestHolder("adv_rocketry")
public final class BiomeRevampTests {

    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void allProfilesGenerateNativeChunks(GameTestHelper h) {
        String[] profiles = {"temperate", "volcanic", "lunar", "fractured", "cavern"};
        String[] biomes = {"alien_forest", "volcanic", "moon", "crystalchasms", "deepswamp"};
        for (int i = 0; i < profiles.length; i++) {
            Planet p = new Planet(9910 + i, "Generation " + profiles[i]);
            p.noiseProfile = profiles[i];
            p.biomes.add(BiomeMaterials.id(biomes[i]));
            p.structures = false;
            if (i == 2 || i == 3) p.atmosphere = 0;
            if (i == 1) {
                p.temperature = 600;
                p.ocean = Identifier.withDefaultNamespace("lava");
            }
            var level = PlanetRuntime.create(h.getLevel().getServer(), p);
            long start = System.nanoTime();
            for (int x = 0; x < 2; x++)
                for (int z = 0; z < 2; z++) {
                    var chunk = level.getChunk(
                            (h.absolutePos(BlockPos.ZERO).getX() >> 4) + x,
                            (h.absolutePos(BlockPos.ZERO).getZ() >> 4) + z);
                    h.assertTrue(!chunk.isEmpty(), "Generated empty chunk for " + profiles[i]);
                }
            System.out.println(
                    "AR_BIOME_BENCH " + profiles[i] + " 4 chunks " + (System.nanoTime() - start) / 1000000 + "ms");
        }
        h.succeed();
    }
}
