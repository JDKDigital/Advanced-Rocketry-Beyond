package advRocketry.rocket;

import advRocketry.util.AssemblyFailure;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;

public final class AssemblyAccess {
    private AssemblyAccess() {}

    public static void checkBreak(ServerLevel level, List<BlockPos> positions, ServerPlayer player) {
        BreakDebug.assemblyCheck = true;
        try {
            checkEach(level, positions, player);
        } finally {
            BreakDebug.assemblyCheck = false;
        }
    }

    private static void checkEach(ServerLevel level, List<BlockPos> positions, ServerPlayer player) {
        for (BlockPos pos : positions)
            if (player == null
                    || !level.hasChunkAt(pos)
                    || !level.mayInteract(player, pos)
                    || !player.mayBuild()
                    || NeoForge.EVENT_BUS
                            .post(new BreakBlockEvent(level, pos, level.getBlockState(pos), player))
                            .isCanceled())
                throw new AssemblyFailure(
                        Component.translatable("message.adv_rocketry.assembly.protected", pos.toShortString()));
    }
}
