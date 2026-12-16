package advRocketry.life;

import advRocketry.testing.GameTest;
import advRocketry.testing.GameTestHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;

@GameTestHolder("adv_rocketry")
public final class VentVolumeTests {
    @GameTest(template = "empty", batch = "pressure", timeoutTicks = 600)
    public static void overlappingVentsShareBudgetThroughBreachAndRepair(GameTestHelper h) {
        var level = h.getLevel();
        BlockPos base = new BlockPos(2500008, 180, 2500008);
        for (int x = 0; x <= 3; x++)
            for (int z = 0; z <= 3; z++) level.setChunkForced((base.getX() >> 4) + x, (base.getZ() >> 4) + z, true);
        for (BlockPos cell : BlockPos.betweenClosed(base, base.offset(41, 33, 41))) {
            int x = cell.getX() - base.getX(), y = cell.getY() - base.getY(), z = cell.getZ() - base.getZ();
            if (x == 0 || x == 41 || y == 0 || y == 33 || z == 0 || z == 41)
                level.setBlock(cell, Blocks.IRON_BLOCK.defaultBlockState(), 18);
        }
        var vents = new OxygenBlockEntity[2];
        for (int i = 0; i < vents.length; i++) {
            vents[i] = new OxygenBlockEntity(
                    base.offset(i * 41, 16, 20), LifeSupportRegistry.VENT.get().defaultBlockState());
            vents[i].setLevel(level);
        }
        BlockPos hatch = base.offset(20, 33, 20);
        var sequence = h.startSequence();
        for (int phase = 0; phase < 3; phase++) {
            boolean breached = phase == 1;
            int expected = breached ? 0 : 51200;
            long[] maxNanos = {0};
            int[] ticks = {0};
            boolean[] done = new boolean[2];
            sequence.thenExecute(() ->
                            level.setBlock(hatch, (breached ? Blocks.AIR : Blocks.IRON_BLOCK).defaultBlockState(), 3))
                    .thenWaitUntil(() -> {
                        long start = System.nanoTime();
                        for (int i = 0; i < vents.length; i++) {
                            if (done[i]) continue;
                            SealedRooms.advance(vents[i]);
                            done[i] = !vents[i].scanning() && vents[i].roomSize() == expected;
                        }
                        ticks[0]++;
                        maxNanos[0] = Math.max(maxNanos[0], System.nanoTime() - start);
                        h.assertTrue(
                                done[0] && done[1],
                                "Expected " + expected + " cells, observed " + vents[0].roomSize() + " and "
                                        + vents[1].roomSize() + " after " + ticks[0] + " slices");
                        h.assertTrue(ticks[0] > 1, "A large-room recheck finished in a single tick");
                        System.out.println("VENT_RESCAN expected=" + expected + " ticks=" + ticks[0] + " worstMicros="
                                + maxNanos[0] / 1000);
                    });
        }
        sequence.thenExecute(() -> {
                    for (var vent : vents) vent.setRemoved();
                    for (int x = 0; x <= 3; x++)
                        for (int z = 0; z <= 3; z++)
                            level.setChunkForced((base.getX() >> 4) + x, (base.getZ() >> 4) + z, false);
                })
                .thenSucceed();
    }

    @GameTest(template = "empty")
    public static void originalVolumeAndRadiusAreIndependent(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos base = helper.absolutePos(new BlockPos(2, 2, 2));
        for (BlockPos pos : BlockPos.betweenClosed(base, base.offset(10, 2, 2)))
            level.setBlock(pos, Blocks.IRON_BLOCK.defaultBlockState(), 3);
        for (int x = 1; x < 10; x++) level.setBlock(base.offset(x, 1, 1), Blocks.AIR.defaultBlockState(), 3);
        BlockPos start = base.offset(1, 1, 1);
        helper.assertTrue(
                SealedRooms.scan(level, start, start, 3, true).size() == 9,
                "Volume mode rejected a sealed narrow room extending beyond radius");
        helper.assertTrue(
                SealedRooms.scan(level, start, start, 3, false).isEmpty(),
                "Radius mode accepted air outside its sphere");
        helper.assertTrue(SealedRooms.scan(level, start, start, 1, true).isEmpty(), "Volume cap ignored sphere volume");
        helper.assertTrue(
                SealedRooms.scan(level, start, start, 2, true).size() == 9,
                "Volume mode used cube volume instead of sphere volume");
        level.setBlock(base.offset(10, 1, 1), Blocks.AIR.defaultBlockState(), 3);
        helper.assertTrue(
                SealedRooms.scan(level, start, start, 3, true).isEmpty(),
                "Open tunnel remained breathable in volume mode");
        helper.succeed();
    }
}
