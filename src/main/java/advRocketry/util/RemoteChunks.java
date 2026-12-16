package advRocketry.util;

import advRocketry.AdvancedRocketryConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;

/** Short leases for remote work; renewed only while requested and never saved across restarts. */
public final class RemoteChunks {
    private static final TicketType TICKET = new TicketType(60L, TicketType.FLAG_LOADING | TicketType.FLAG_SIMULATION);

    private RemoteChunks() {}

    public static boolean ready(ServerLevel level, BlockPos pos, int radius, String system, String owner) {
        boolean enabled = AdvancedRocketryConfig.chunkLoading(system);
        boolean loaded = true;
        int minX = (pos.getX() - radius) >> 4, maxX = (pos.getX() + radius) >> 4;
        int minZ = (pos.getZ() - radius) >> 4, maxZ = (pos.getZ() + radius) >> 4;
        for (int x = minX; x <= maxX; x++)
            for (int z = minZ; z <= maxZ; z++) {
                ChunkPos chunk = new ChunkPos(x, z);
                if (enabled) level.getChunkSource().addTicketWithRadius(TICKET, chunk, 2);
                loaded &= level.hasChunk(x, z);
            }
        return loaded;
    }
}
