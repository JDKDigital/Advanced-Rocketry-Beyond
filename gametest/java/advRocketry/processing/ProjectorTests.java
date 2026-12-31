package advRocketry.processing;

import advRocketry.multiblock.Multiblocks;
import advRocketry.testing.GameTest;
import advRocketry.testing.GameTestHolder;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.locks.LockSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

@GameTestHolder("adv_rocketry")
public final class ProjectorTests {

    @GameTest(template = "empty", timeoutTicks = 24000)
    public static void showcaseBlueprintsFormEveryCheckedStructure(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos origin = helper.absolutePos(new BlockPos(8, 3, 8)).atY(260);
        List<String> unchecked = new ArrayList<>();
        List<CompletableFuture<?>> light = new ArrayList<>();
        var sequence = helper.startSequence();
        for (Identifier id : Multiblocks.ids(level.registryAccess())) {
            var cells = ProjectorBlueprint.cells(level.registryAccess(), id, origin, Direction.NORTH);
            sequence.thenExecute(() -> {
                        BlueprintPlacer.place(level, cells, Direction.NORTH);
                        light.add(settled(level, cells));
                    })
                    .thenWaitUntil(() -> awaitLight(helper, light.getLast()))
                    .thenExecute(() -> {
                        var controller = level.getBlockEntity(origin);
                        if (BlueprintPlacer.checked(controller))
                            helper.assertTrue(
                                    BlueprintPlacer.formed(controller),
                                    id + " built from its projector blueprint did not form");
                        else unchecked.add(id.getPath());
                        for (var cell : cells)
                            level.setBlock(cell.position(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                        light.add(settled(level, cells));
                    })
                    .thenWaitUntil(() -> awaitLight(helper, light.getLast()));
        }
        sequence.thenExecute(() -> helper.assertTrue(
                        unchecked.equals(List.of("satellite_builder")),
                        "Unexpected structures without a formation check: " + unchecked))
                .thenSucceed();
    }

    private static void awaitLight(GameTestHelper helper, CompletableFuture<?> light) {
        if (!light.isDone()) LockSupport.parkNanos(5_000_000);
        helper.assertTrue(light.isDone(), "Light pending");
    }

    private static CompletableFuture<?> settled(ServerLevel level, List<ProjectorBlueprint.Cell> cells) {
        return CompletableFuture.allOf(cells.stream()
                .map(cell -> ChunkPos.containing(cell.position()))
                .distinct()
                .map(chunk -> level.getChunkSource().getLightEngine().waitForPendingTasks(chunk.x(), chunk.z()))
                .toArray(CompletableFuture[]::new));
    }
}
