package advRocketry.util;

import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;

public final class ComponentText {
    private ComponentText() {}

    public static Component read(String json, HolderLookup.Provider registries) {
        if (json.isEmpty()) return Component.empty();
        try {
            JsonElement element = JsonParser.parseString(json);
            return ComponentSerialization.CODEC
                    .parse(registries.createSerializationContext(JsonOps.INSTANCE), element)
                    .result()
                    .orElseGet(() -> Component.literal(json));
        } catch (JsonParseException invalid) {
            return Component.literal(json);
        }
    }

    public static String write(Component component, HolderLookup.Provider registries) {
        return ComponentSerialization.CODEC
                .encodeStart(registries.createSerializationContext(JsonOps.INSTANCE), component)
                .getOrThrow()
                .toString();
    }
}
