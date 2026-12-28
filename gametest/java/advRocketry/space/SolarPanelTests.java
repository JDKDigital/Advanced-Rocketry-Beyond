package advRocketry.space;

import advRocketry.orbit.OrbitalBlockEntity;
import advRocketry.orbit.OrbitalRegistry;
import advRocketry.orbit.SolarArrayLogic;
import advRocketry.processing.MachinePorts;
import advRocketry.processing.PortBlockEntity;
import advRocketry.testing.GameTest;
import advRocketry.testing.GameTestHolder;
import advRocketry.testing.NoonEnvironment;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.clock.WorldClocks;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;

@GameTestHolder("adv_rocketry")
public final class SolarPanelTests {
    @GameTest(template = "empty")
    public static void thinPanelsHoldWaterAndGenerateUnderWater(GameTestHelper helper) {
        NoonEnvironment.during(helper.getLevel(), () -> {
            var level = helper.getLevel();
            BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2)).atY(240);
            for (var block : new Block[] {MachinePorts.SOLAR_PANEL.get(), OrbitalRegistry.SOLAR_ARRAY_PANEL.get()}) {
                var state = block.defaultBlockState();
                level.setBlock(pos, state, 2);
                helper.assertTrue(
                        state.getShape(level, pos).max(Direction.Axis.Y) == .125, "Panel must be 1/8 block tall");
                helper.assertTrue(
                        ((SimpleWaterloggedBlock) block).placeLiquid(level, pos, state, Fluids.WATER.getSource(false)),
                        "Panel must accept water");
                helper.assertTrue(level.getFluidState(pos).getType() == Fluids.WATER, "Waterlogging lost source water");
                ((SimpleWaterloggedBlock) block).pickupBlock(null, level, pos, level.getBlockState(pos));
                helper.assertTrue(
                        !level.getBlockState(pos).getValue(BlockStateProperties.WATERLOGGED),
                        "Bucket did not remove water");
            }
            level.setBlock(
                    pos,
                    MachinePorts.SOLAR_PANEL.get().defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true),
                    2);
            for (int y = 1; y <= 3; y++) level.setBlock(pos.above(y), Blocks.WATER.defaultBlockState(), 2);
            helper.assertTrue(
                    SolarPower.canSeeSkyThroughWater(level, pos.above()), "Water above sea level obstructed sunlight");
            PortBlockEntity panel = (PortBlockEntity) level.getBlockEntity(pos);
            panel.tick();
            helper.assertTrue(panel.energyStorage.getEnergyStored() > 0, "Submerged panel did not generate energy");
            level.setBlock(pos.above(4), Blocks.STONE.defaultBlockState(), 2);
            int energy = panel.energyStorage.getEnergyStored();
            panel.tick();
            helper.assertTrue(
                    !SolarPower.canSeeSkyThroughWater(level, pos.above())
                            && panel.energyStorage.getEnergyStored() == energy,
                    "Solid roof must block generation");
            for (int y = 0; y <= 4; y++) level.removeBlock(pos.above(y), false);
            helper.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void arrayCountsOnlyExposedPanels(GameTestHelper helper) {
        NoonEnvironment.during(helper.getLevel(), () -> {
            var level = helper.getLevel();
            BlockPos pos = helper.absolutePos(new BlockPos(6, 2, 6)).atY(245);
            for (int z = 0; z <= 21; z++) level.getChunkAt(pos.south(z));
            level.setBlock(pos, OrbitalRegistry.SOLAR_ARRAY.get().defaultBlockState(), 2);
            level.setBlock(
                    pos.east(), MachinePorts.BLOCK_ENERGY_OUTPUT_BLOCK.get().defaultBlockState(), 2);
            level.setBlock(
                    pos.west(), MachinePorts.BLOCK_ENERGY_OUTPUT_BLOCK.get().defaultBlockState(), 2);
            level.setBlock(
                    pos.south(),
                    OrbitalRegistry.SOLAR_ARRAY_PANEL
                            .get()
                            .defaultBlockState()
                            .setValue(BlockStateProperties.WATERLOGGED, true),
                    2);
            level.setBlock(pos.south().above(), Blocks.WATER.defaultBlockState(), 2);
            level.setBlock(pos.south(2), OrbitalRegistry.SOLAR_ARRAY_PANEL.get().defaultBlockState(), 2);
            level.setBlock(pos.south(2).above(2), Blocks.STONE.defaultBlockState(), 2);
            level.setBlock(pos.south(3), Blocks.WATER.defaultBlockState(), 2);
            var array = (OrbitalBlockEntity) level.getBlockEntity(pos);
            SolarArrayLogic.tick(array);
            helper.assertTrue(
                    array.powerMadeLastTick == SolarPower.perPanel(level, pos),
                    "Shaded panel counted, or submerged panel excluded");
            for (int z = 0; z <= 2; z++)
                for (int y = 0; y <= 2; y++) level.removeBlock(pos.south(z).above(y), false);
            level.removeBlock(pos.south(3), false);
            level.removeBlock(pos.east(), false);
            level.removeBlock(pos.west(), false);
            helper.succeed();
        });
    }

    private static void turnTo(
            ServerLevel level, Planet planet, long rotation, long localTime, GameTestHelper helper, String message) {
        var clocks = level.getServer().clockManager();
        var overworldClock = level.registryAccess().get(WorldClocks.OVERWORLD).orElseThrow();
        long scaled = (long) Math.floor(clocks.getTotalTicks(overworldClock) * 24000d / rotation);
        planet.rotationPeriod = rotation;
        planet.dayTimeOffset = localTime - Math.floorMod(scaled, 24000L);
        PlanetClock.sync(level, planet, () -> {});
        var clock = level.dimensionType().defaultClock().orElseThrow();
        helper.assertTrue(
                clocks.getRate(clock) == (float) (24000d / rotation),
                "Planet clock rate does not match a rotation period of " + rotation);
        helper.assertTrue(SolarPower.daylight(level, BlockPos.ZERO) == (localTime == 6000), message);
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void solarFollowsPlanetRotationWithoutPlayers(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var galaxy = GalaxyData.get(server);
        var planet = new Planet(8105, "Solar clock");
        galaxy.planets.put(planet.id, planet);
        galaxy.setDirty();
        var level = PlanetRuntime.create(server, planet);
        var clocks = server.clockManager();
        var clock = level.dimensionType().defaultClock().orElseThrow();
        helper.assertTrue(level.players().isEmpty(), "Solar test planet has players");
        long[] fastNoon = {0};
        long[] fastNoonAt = {0};
        helper.startSequence()
                .thenExecute(() -> turnTo(level, planet, 48000, 6000, helper, "Slow planet should be at noon"))
                .thenExecuteAfter(
                        2, () -> turnTo(level, planet, 48000, 18000, helper, "Slow planet should be at midnight"))
                .thenExecuteAfter(2, () -> {
                    turnTo(level, planet, 12000, 6000, helper, "Fast planet should be at noon");
                    fastNoon[0] = clocks.getTotalTicks(clock);
                    fastNoonAt[0] = level.getGameTime();
                })
                .thenExecuteAfter(45, () -> {
                    long elapsed = level.getGameTime() - fastNoonAt[0];
                    long turned = clocks.getTotalTicks(clock) - fastNoon[0];
                    helper.assertTrue(
                            Math.abs(turned - 2 * elapsed) <= 4,
                            "Fast planet turned " + turned + " ticks in " + elapsed + " game ticks");
                    helper.assertTrue(SolarPower.daylight(level, BlockPos.ZERO), "Fast planet left daylight too early");
                    turnTo(level, planet, 12000, 18000, helper, "Fast planet should be at midnight");
                })
                .thenSucceed();
    }
}
