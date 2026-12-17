package advRocketry.space;

import advRocketry.testing.GameTest;
import advRocketry.testing.GameTestHolder;
import com.mojang.serialization.JsonOps;
import java.util.HashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;

@GameTestHolder("frontier_review")
public final class CavernTests {
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void vaultsRespectGravityToggleAndSavedFields(GameTestHelper h) {
        long seed = 18724;
        int added = 0, vertical = 0;
        h.assertTrue(
                !PlanetGeology.enabled(6, "cavern") && PlanetGeology.enabled(7, "cavern"),
                "Cavern version gate failed");
        var fresh = new PlanetDensity(seed, "cavern", 63, false, true, "density", false, 1, true);
        var copy = PlanetDensity.CODEC
                .codec()
                .parse(
                        JsonOps.INSTANCE,
                        PlanetDensity.CODEC
                                .codec()
                                .encodeStart(JsonOps.INSTANCE, fresh)
                                .getOrThrow())
                .getOrThrow();
        var old = new PlanetDensity(seed, "cavern", 63, false, true, "density");
        for (int x = -512; x <= 512; x += 32)
            for (int z = -512; z <= 512; z += 32) {
                if (Math.abs(PlanetCaverns.moisture(seed, x, 30, z) - PlanetCaverns.moisture(seed, x, 170, z)) > .15)
                    vertical++;
                for (int y = -60; y < 280; y += 8) {
                    double legacy = PlanetLandforms.density(seed, "cavern", 63, false, true, x, y, z);
                    double now = PlanetCaverns.density(seed, 63, 1, true, x, y, z);
                    if (now < 0 && legacy > 0) added++;
                    h.assertTrue(
                            PlanetCaverns.density(seed, 63, 3, true, x, y, z) >= now, "Gravity enlarged a chamber");
                    h.assertTrue(
                            PlanetCaverns.density(seed, 63, 1, false, x, y, z)
                                    == PlanetLandforms.density(seed, "cavern", 63, false, false, x, y, z),
                            "Cave toggle ignored");
                    var point = new int[] {x, y, z};
                    h.assertTrue(old.compute(point[0], point[1], point[2]) == legacy, "Old cavern changed");
                    h.assertTrue(
                            fresh.compute(point[0], point[1], point[2]) == copy.compute(point[0], point[1], point[2]),
                            "Cavern codec changed terrain");
                }
            }
        h.assertTrue(added > 1000 && vertical > 50, "Missing chambers or vertical habitats");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void realVaultsAndLushHabitatsRemain(GameTestHelper h) {
        Planet p = new Planet(9950, "Vault review");
        p.terrain = TerrainType.CAVE;
        p.structures = false;
        p.volcanoes = false;
        p.geodes = false;
        p.biomes.add(BiomeMaterials.id("alien_forest"));
        var level = PlanetRuntime.create(h.getLevel().getServer(), p);
        var generator = (PlanetTerrain) level.getChunkSource().getGenerator();
        long seed = generator.terrainSeed();
        var habitats = new HashSet<String>();
        int layered = 0;
        BlockPos target = null;
        for (int x = -1024; x <= 1024; x += 32)
            for (int z = -1024; z <= 1024; z += 32) {
                String lower = "";
                for (int y : new int[] {30, 100, 180}) {
                    var biome = ((PlanetBiomeSource) generator.getBiomeSource())
                            .getNoiseBiome(x >> 2, y >> 2, z >> 2, null);
                    String name = biome.unwrapKey().orElseThrow().identifier().toString();
                    habitats.add(name);
                    if (!lower.isEmpty() && !lower.equals(name)) layered++;
                    lower = name;
                }
                if (target == null) {
                    int floor = (int) PlanetCaverns.floor(seed, 63, 1, x, z);
                    boolean clear = true;
                    for (int y = floor + 6; y < floor + 30; y++)
                        if (PlanetCaverns.density(seed, 63, 1, true, x, y, z) >= -.03) clear = false;
                    if (clear) target = new BlockPos(x, floor + 15, z);
                }
            }
        h.assertTrue(
                habitats.contains("minecraft:lush_caves")
                        && habitats.contains("adv_rocketry:root_caverns")
                        && habitats.contains("adv_rocketry:fungal_caverns"),
                "Missing lush/root/fungal habitats: " + habitats);
        h.assertTrue(layered > 50, "Cave habitats did not change vertically");
        h.assertTrue(target != null, "No vault found");
        level.getChunkAt(target);
        int open = 0;
        for (int y = target.getY() - 8; y < target.getY() + 12; y++) if (level.isEmptyBlock(target.atY(y))) open++;
        h.assertTrue(open >= 16, "Vault not open in real chunk: " + open);
        System.out.println("CAVERN_CHUNK " + target + " open=" + open + " habitats=" + habitats);
        h.succeed();
    }
}
