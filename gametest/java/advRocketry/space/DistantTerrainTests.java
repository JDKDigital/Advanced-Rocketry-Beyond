package advRocketry.space;

import advRocketry.testing.GameTest;
import advRocketry.testing.GameTestHolder;
import com.mojang.logging.LogUtils;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.network.connection.ConnectionType;

@GameTestHolder("adv_rocketry")
public final class DistantTerrainTests {

    @GameTest(template = "empty")
    public static void distantTerrainFitsItsNetworkBudget(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        List<DistantTerrainRing.Surface> palette = new ArrayList<>();
        for (int entry = 0; entry < DistantTerrainRing.PALETTE_LIMIT; entry++)
            palette.add(new DistantTerrainRing.Surface(1 << 20, 1 << 14));
        var ring = new DistantTerrainRing(
                level.dimension().identifier(),
                0,
                0,
                0,
                new short[DistantTerrainRing.COUNT],
                new byte[DistantTerrainRing.COUNT],
                palette);
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess(), ConnectionType.NEOFORGE);
        DistantTerrainRing.CODEC.encode(buffer, ring);
        int largest = buffer.readableBytes();
        buffer.release();
        LogUtils.getLogger().info("The largest terrain ring takes {} bytes", largest);
        helper.assertTrue(
                largest * DistantTerrainRing.RINGS * 2 <= 256 * 1024,
                "Leaving one world for another sends " + largest * DistantTerrainRing.RINGS * 2 + " bytes");
        helper.succeed();
    }
}
