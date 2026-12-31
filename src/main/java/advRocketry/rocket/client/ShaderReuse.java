package advRocketry.rocket.client;

import com.mojang.logging.LogUtils;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.Identifier;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.jspecify.annotations.Nullable;

public final class ShaderReuse {
    private record Hooks(
            Map<Object, Object> pipelines,
            Method currentDimension,
            Method currentPack,
            Field folders,
            Field folderNames,
            Method destroy) {}

    private static final int KEPT_TICKS = 100;
    private static @Nullable Hooks hooks;
    private static boolean unavailable;
    private static @Nullable Object kept;
    private static @Nullable Object keptPack;
    private static int keptTicks;

    private ShaderReuse() {}

    public static void unload(LevelEvent.Unload event) {
        Minecraft client = Minecraft.getInstance();
        if (unavailable || kept != null || !ArrivalView.aboard() || event.getLevel() != client.level) return;
        ClientLevel next =
                client.getConnection() == null ? null : client.getConnection().getLevel();
        if (next == null || next == client.level) return;
        if (!ModList.get().isLoaded("iris")) {
            unavailable = true;
            return;
        }
        try {
            if (hooks == null) hooks = find();
            Object pack = ((Optional<?>) hooks.currentPack.invoke(null)).orElse(null);
            if (pack == null) return;
            Object from = hooks.currentDimension.invoke(null);
            Identifier target = next.dimension().identifier();
            Object to = from.getClass()
                    .getConstructor(String.class, String.class)
                    .newInstance(target.getNamespace(), target.getPath());
            if (Objects.equals(folder(pack, from), folder(pack, to))) {
                kept = hooks.pipelines.remove(from);
                keptPack = pack;
                keptTicks = KEPT_TICKS;
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            fail(error);
        }
    }

    public static void tick(ClientTickEvent.Post event) {
        if (kept == null || --keptTicks > 0 && Minecraft.getInstance().level != null) return;
        discard();
    }

    private static void discard() {
        Object unused = kept;
        kept = null;
        try {
            hooks.destroy.invoke(unused);
        } catch (ReflectiveOperationException | RuntimeException error) {
            fail(error);
        }
    }

    private static boolean samePack() {
        try {
            return ((Optional<?>) hooks.currentPack.invoke(null)).orElse(null) == keptPack;
        } catch (ReflectiveOperationException error) {
            fail(error);
            return false;
        }
    }

    private static @Nullable Object folder(Object pack, Object dimension) throws ReflectiveOperationException {
        Map<?, ?> folders = (Map<?, ?>) hooks.folders.get(pack);
        Object named = folders.get(dimension);
        if (named != null && ((List<?>) hooks.folderNames.get(pack)).contains(named)) return named;
        return folders.get(
                dimension.getClass().getConstructor(String.class, String.class).newInstance("*", "*"));
    }

    @SuppressWarnings("unchecked")
    private static Hooks find() throws ReflectiveOperationException {
        Class<?> iris = Class.forName("net.irisshaders.iris.Iris");
        Class<?> pack = Class.forName("net.irisshaders.iris.shaderpack.ShaderPack");
        Object manager = iris.getMethod("getPipelineManager").invoke(null);
        Hooks found = new Hooks(
                (Map<Object, Object>)
                        open(manager.getClass(), "pipelinesPerDimension").get(manager),
                iris.getMethod("getCurrentDimension"),
                iris.getMethod("getCurrentPack"),
                open(pack, "dimensionMap"),
                open(pack, "dimensionIds"),
                Class.forName("net.irisshaders.iris.pipeline.WorldRenderingPipeline")
                        .getMethod("destroy"));
        Field factory = open(manager.getClass(), "pipelineFactory");
        Function<Object, Object> create = (Function<Object, Object>) factory.get(manager);
        factory.set(manager, (Function<Object, Object>) dimension -> {
            if (kept != null && !samePack()) discard();
            Object pipeline = kept;
            kept = null;
            return pipeline != null ? pipeline : create.apply(dimension);
        });
        return found;
    }

    private static Field open(Class<?> owner, String name) throws ReflectiveOperationException {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static void fail(Throwable error) {
        unavailable = true;
        LogUtils.getLogger().warn("Compiled shaders cannot be kept between dimensions", error);
    }
}
