package advRocketry.datagen;

import advRocketry.Main;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.data.PackOutput;
import net.minecraft.data.tags.TagAppender;
import net.minecraft.data.tags.TagsProvider;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;

public final class ModTagProvider<T> extends TagsProvider<T> {
    private final Consumer<ModTagProvider<T>> content;

    public ModTagProvider(
            PackOutput output,
            ResourceKey<? extends Registry<T>> registry,
            CompletableFuture<HolderLookup.Provider> lookup,
            Consumer<ModTagProvider<T>> content) {
        super(output, registry, lookup, Main.MODID);
        this.content = content;
    }

    @Override
    protected void addTags(HolderLookup.Provider registries) {
        content.accept(this);
    }

    private TagAppender<ResourceKey<T>, T> tag(TagKey<T> tag) {
        return TagAppender.<T>forBuilder(getOrCreateRawBuilder(tag));
    }

    public TagKey<T> key(String id) {
        return TagKey.create(registryKey, Identifier.parse(id));
    }

    public void values(String tag, String... ids) {
        values(key(tag), ids);
    }

    public void values(TagKey<T> tag, String... ids) {
        TagAppender<ResourceKey<T>, T> appender = tag(tag);
        for (String id : ids)
            if (id.startsWith("#")) appender.addTag(key(id.substring(1)));
            else appender.add(ResourceKey.create(registryKey, Identifier.parse(id)));
    }

    public void optional(String tag, String... ids) {
        TagAppender<ResourceKey<T>, T> appender = tag(key(tag));
        for (String id : ids)
            if (id.startsWith("#")) appender.addOptionalTag(key(id.substring(1)));
            else appender.addOptional(ResourceKey.create(registryKey, Identifier.parse(id)));
    }

    public boolean contains(Identifier id, String... tagIds) {
        for (String tagId : tagIds)
            if (getOrCreateRawBuilder(key(tagId)).build().stream()
                    .anyMatch(entry -> entry.toString().equals(id.toString()))) return true;
        return false;
    }

    public void value(TagKey<T> tag, Identifier id) {
        tag(tag).add(ResourceKey.create(registryKey, id));
    }
}
