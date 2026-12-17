package advRocketry.util;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Function;
import net.minecraft.network.FriendlyByteBuf;

public final class Buffers {
    private Buffers() {}

    public static <B extends FriendlyByteBuf, T> void writeList(
            B buffer, Collection<T> values, BiConsumer<? super B, ? super T> writer) {
        buffer.writeVarInt(values.size());
        for (T value : values) writer.accept(buffer, value);
    }

    public static <B extends FriendlyByteBuf, T> List<T> readList(B buffer, Function<? super B, ? extends T> reader) {
        int size = buffer.readVarInt();
        List<T> values = new ArrayList<>(Math.min(size, 65536));
        for (int i = 0; i < size; i++) values.add(reader.apply(buffer));
        return values;
    }
}
