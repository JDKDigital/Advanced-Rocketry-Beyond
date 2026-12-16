package advRocketry.space;

import advRocketry.testing.GameTest;
import advRocketry.testing.GameTestHolder;
import java.util.ArrayDeque;
import java.util.HashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;

@GameTestHolder("coastal_review")
public final class CoastalTests {
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void oceanSpiresStayAnchoredAndRejectObstacles(GameTestHelper h) {
        var level = h.getLevel();
        BlockPos base = h.absolutePos(new BlockPos(40, 85, 40));
        for (int seed = 0; seed < 4; seed++) {
            for (int x = -6; x <= 6; x++)
                for (int z = -6; z <= 6; z++)
                    for (int y = -5; y < 50; y++)
                        level.setBlock(
                                base.offset(x, y, z),
                                (y < (x < 0 ? -3 : 0) ? Blocks.STONE : y < 16 ? Blocks.WATER : Blocks.AIR)
                                        .defaultBlockState(),
                                2);
            level.setBlock(base.above(2), Blocks.DIAMOND_BLOCK.defaultBlockState(), 2);
            h.assertTrue(
                    !PlanetVegetation.oceanSpire(level, base, base.getY() + 16, RandomSource.create(seed)),
                    "Spire overwrote obstacle");
            h.assertTrue(level.getBlockState(base).is(Blocks.WATER), "Rejected spire left partial rock");
            level.setBlock(base.above(2), Blocks.WATER.defaultBlockState(), 2);
            h.assertTrue(
                    PlanetVegetation.oceanSpire(level, base, base.getY() + 16, RandomSource.create(seed)),
                    "Spire rejected valid sloping seabed");
            var rock = new HashSet<BlockPos>();
            for (int x = -6; x <= 6; x++)
                for (int z = -6; z <= 6; z++)
                    for (int y = -4; y < 45; y++) {
                        var at = base.offset(x, y, z);
                        var state = level.getBlockState(at);
                        if (state.is(BiomeMaterials.block("wet_slate"))
                                || state.is(BiomeMaterials.block("banded_stone"))) rock.add(at);
                    }
            var reached = new HashSet<BlockPos>();
            var queue = new ArrayDeque<BlockPos>();
            queue.add(base);
            while (!queue.isEmpty()) {
                var at = queue.remove();
                if (!rock.contains(at) || !reached.add(at)) continue;
                for (var direction : Direction.values()) queue.add(at.relative(direction));
            }
            h.assertTrue(rock.size() > 100 && reached.size() == rock.size(), "Disconnected spire geometry");
            for (int x = -3; x <= 3; x++)
                for (int z = -3; z <= 3; z++)
                    if (x * x + z * z <= 9) {
                        var at = base.offset(x, 0, z);
                        while (rock.contains(at)) at = at.below();
                        h.assertTrue(level.getBlockState(at).is(Blocks.STONE), "Floating foundation");
                    }
        }
        h.succeed();
    }
}
