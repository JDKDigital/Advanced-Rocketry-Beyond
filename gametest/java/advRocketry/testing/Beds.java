package advRocketry.testing;

import com.mojang.datafixers.util.Either;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.AbstractBedBlock;

public final class Beds {
    private Beds() {}

    public static Either<Player.BedSleepingProblem, Unit> sleep(ServerPlayer player, BlockPos pos) {
        var level = player.level();
        var state = level.getBlockState(pos);
        var bed = (AbstractBedBlock) state.getBlock();
        return player.startSleepInBed(bed, state, bed.getBedRule(level, pos), pos);
    }
}
