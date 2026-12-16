package advRocketry.orbit;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;

public record BiomeSelection(Identifier biome) {
    public static final Codec<BiomeSelection> CODEC = Identifier.CODEC.xmap(BiomeSelection::new, BiomeSelection::biome);
    public static final StreamCodec<ByteBuf, BiomeSelection> STREAM_CODEC =
            Identifier.STREAM_CODEC.map(BiomeSelection::new, BiomeSelection::biome);
}
