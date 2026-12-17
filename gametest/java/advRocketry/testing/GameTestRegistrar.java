package advRocketry.testing;

import advRocketry.Main;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Rotation;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.gametest.GameTestHooks;
import net.neoforged.neoforge.registries.RegisterEvent;

@EventBusSubscriber(modid = Main.MODID)
public final class GameTestRegistrar {
    private static final String NAMESPACE_PROPERTY = "neoforge.enabledGameTestNamespaces";
    private static List<Entry> entries;

    private GameTestRegistrar() {}

    private record Entry(
            Identifier testId,
            ResourceKey<Consumer<GameTestHelper>> function,
            Method method,
            Identifier structure,
            int ticks,
            String batch) {}

    @SubscribeEvent
    public static void registerFunctions(RegisterEvent event) {
        if (!GameTestHooks.isGametestEnabled()) {
            return;
        }
        if (event.getRegistryKey().equals(Registries.TEST_ENVIRONMENT_DEFINITION_TYPE)) {
            event.register(
                    Registries.TEST_ENVIRONMENT_DEFINITION_TYPE,
                    Identifier.fromNamespaceAndPath(Main.MODID, "noon"),
                    () -> NoonEnvironment.CODEC);
        }
        if (!event.getRegistryKey().equals(Registries.TEST_FUNCTION)) {
            return;
        }
        for (Entry entry : entries()) {
            event.register(Registries.TEST_FUNCTION, entry.function().identifier(), () -> invoker(entry.method()));
        }
    }

    @SubscribeEvent
    public static void registerTests(RegisterGameTestsEvent event) {
        Map<String, Holder<TestEnvironmentDefinition<?>>> environments = new HashMap<>();
        Holder<TestEnvironmentDefinition<?>> base = event.registerEnvironment(
                Identifier.fromNamespaceAndPath(Main.MODID, "default"), new NoonEnvironment());
        environments.put("", base);
        for (Entry entry : entries()) {
            Holder<TestEnvironmentDefinition<?>> environment = environments.computeIfAbsent(
                    entry.batch(),
                    batch -> event.registerEnvironment(
                            Identifier.fromNamespaceAndPath(Main.MODID, "batch_" + batch), new NoonEnvironment()));
            event.registerTest(
                    entry.testId(),
                    new FunctionGameTestInstance(
                            entry.function(),
                            new TestData<>(
                                    environment,
                                    Level.OVERWORLD,
                                    entry.structure(),
                                    entry.ticks(),
                                    0,
                                    true,
                                    Rotation.NONE,
                                    false,
                                    1,
                                    1,
                                    true,
                                    0)));
        }
    }

    private static Consumer<GameTestHelper> invoker(Method method) {
        return helper -> {
            helper.testInfo.getTestInstanceBlockEntity().removeBarriers();
            try {
                method.invoke(null, helper);
            } catch (InvocationTargetException e) {
                Throwable cause = e.getCause();
                if (cause instanceof RuntimeException runtime) {
                    throw runtime;
                }
                if (cause instanceof Error error) {
                    throw error;
                }
                throw new IllegalStateException(cause);
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        };
    }

    private static synchronized List<Entry> entries() {
        if (entries == null) {
            entries = scan();
        }
        return entries;
    }

    private static List<Entry> scan() {
        Set<String> enabled = enabledNamespaces();
        Set<String> classNames = new HashSet<>();
        String holderName = GameTestHolder.class.getName();
        for (var data : ModList.get().getAllScanData()) {
            data.getAnnotations().stream()
                    .filter(annotation ->
                            annotation.annotationType().getClassName().equals(holderName))
                    .forEach(annotation -> classNames.add(annotation.clazz().getClassName()));
        }
        List<String> sorted = new ArrayList<>(classNames);
        sorted.sort(String::compareTo);
        List<Entry> found = new ArrayList<>();
        Set<Identifier> used = new HashSet<>();
        for (String className : sorted) {
            Class<?> type;
            try {
                type = Class.forName(className, false, GameTestRegistrar.class.getClassLoader());
            } catch (ClassNotFoundException e) {
                throw new IllegalStateException("Game test class is not loadable: " + className, e);
            }
            GameTestHolder holder = type.getAnnotation(GameTestHolder.class);
            if (holder == null || (enabled != null && !enabled.contains(holder.value()))) {
                continue;
            }
            Method[] methods = type.getDeclaredMethods();
            Arrays.sort(methods, (a, b) -> a.getName().compareTo(b.getName()));
            for (Method method : methods) {
                GameTest test = method.getAnnotation(GameTest.class);
                if (test == null) {
                    continue;
                }
                if (!Modifier.isStatic(method.getModifiers())) {
                    throw new IllegalStateException("Game test method must be static: " + method);
                }
                method.setAccessible(true);
                String name = snake(type.getSimpleName()) + "." + snake(method.getName());
                Identifier id = Identifier.fromNamespaceAndPath(holder.value(), name);
                if (!used.add(id)) {
                    throw new IllegalStateException("Duplicate game test id " + id);
                }
                String template = test.template();
                Identifier structure = template.contains(":")
                        ? Identifier.parse(template)
                        : Identifier.fromNamespaceAndPath(holder.value(), template);
                ResourceKey<Consumer<GameTestHelper>> function = ResourceKey.create(Registries.TEST_FUNCTION, id);
                found.add(new Entry(id, function, method, structure, test.timeoutTicks(), test.batch()));
            }
        }
        return found;
    }

    private static Set<String> enabledNamespaces() {
        String value = System.getProperty(NAMESPACE_PROPERTY);
        if (value == null || value.isBlank()) {
            return null;
        }
        Set<String> result = new HashSet<>();
        for (String part : value.split(",")) {
            if (!part.isBlank()) {
                result.add(part.trim());
            }
        }
        return result;
    }

    private static String snake(String name) {
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (Character.isUpperCase(c)) {
                if (i > 0
                        && (Character.isLowerCase(name.charAt(i - 1))
                                || Character.isDigit(name.charAt(i - 1))
                                || (i + 1 < name.length() && Character.isLowerCase(name.charAt(i + 1))))) {
                    builder.append('_');
                }
                builder.append(Character.toLowerCase(c));
            } else {
                builder.append(c);
            }
        }
        return builder.toString().toLowerCase(Locale.ROOT);
    }
}
