package advRocketry;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.tags.TagKey;

public final class TestTags {
    private TestTags() {}

    public interface Binding extends AutoCloseable {
        @Override
        void close();
    }

    @SafeVarargs
    public static <T> Binding add(Registry<T> registry, TagKey<T> tag, Holder<T>... extra) {
        Map<TagKey<T>, List<Holder<T>>> original = new LinkedHashMap<>();
        registry.getTags()
                .forEach(named -> original.put(named.key(), named.stream().toList()));
        Map<TagKey<T>, List<Holder<T>>> modified = new LinkedHashMap<>(original);
        List<Holder<T>> merged = new ArrayList<>(original.getOrDefault(tag, List.of()));
        merged.addAll(List.of(extra));
        modified.put(tag, merged);
        rebind(registry, modified);
        return () -> {
            Map<TagKey<T>, List<Holder<T>>> restored = new LinkedHashMap<>(original);
            restored.putIfAbsent(tag, List.of());
            rebind(registry, restored);
        };
    }

    @SuppressWarnings("deprecation")
    private static <T> void rebind(Registry<T> registry, Map<TagKey<T>, List<Holder<T>>> tags) {
        MappedRegistry<T> mapped = (MappedRegistry<T>) registry;
        mapped.unfreeze(true);
        try {
            mapped.bindTags(tags);
        } finally {
            mapped.freeze();
        }
    }
}
