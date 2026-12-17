package advRocketry.testing;

import com.mojang.serialization.MapCodec;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.clock.WorldClocks;

public final class NoonEnvironment implements TestEnvironmentDefinition<Long> {
    public static final MapCodec<NoonEnvironment> CODEC = MapCodec.unit(NoonEnvironment::new);

    private static long noonAfter(long ticks) {
        return ticks - Math.floorMod(ticks, 24000L) + 24000L + 6000L;
    }

    @Override
    public Long setup(ServerLevel level) {
        var clocks = level.getServer().clockManager();
        var clock = level.registryAccess().get(WorldClocks.OVERWORLD).orElseThrow();
        long previous = clocks.getInstance(clock).totalTicks();
        clocks.setTotalTicks(clock, noonAfter(previous));
        return previous;
    }

    @Override
    public void teardown(ServerLevel level, Long previous) {
        var clocks = level.getServer().clockManager();
        var clock = level.registryAccess().get(WorldClocks.OVERWORLD).orElseThrow();
        clocks.setTotalTicks(clock, previous + clocks.getInstance(clock).totalTicks() - noonAfter(previous));
    }

    @Override
    public MapCodec<NoonEnvironment> codec() {
        return CODEC;
    }
}
