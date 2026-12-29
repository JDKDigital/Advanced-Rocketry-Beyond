package advRocketry.orbit;

import advRocketry.Main;
import advRocketry.space.GalaxyData;
import advRocketry.testing.GameTest;
import advRocketry.testing.GameTestHolder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;

@GameTestHolder("adv_rocketry")
public final class AdvancementTests {

    private static AdvancementHolder advancement(ServerPlayer player, String id) {
        return player.level()
                .getServer()
                .getAdvancements()
                .get(Identifier.fromNamespaceAndPath(Main.MODID, "normal/" + id));
    }

    private static final Pattern BANNED = Pattern.compile(
            "[\u2013\u2014]|\\blanded\\b|\\blands\\b|\\bwir(e|es|ed|ing)\\b|\\bsilent(ly)?\\b|\\bquiet(ly)?\\b|\\blives"
                    + " in\\b",
            Pattern.CASE_INSENSITIVE);

    private static JsonObject language() {
        var stream = Main.class.getResourceAsStream("/assets/adv_rocketry/lang/en_us.json");
        if (stream == null) throw new AssertionError("English language file is not on the classpath");
        try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        } catch (IOException exception) {
            throw new AssertionError("Could not read the English language file", exception);
        }
    }

    private static List<String> strings(JsonElement element) {
        List<String> values = new ArrayList<>();
        if (element.isJsonPrimitive()) values.add(element.getAsString());
        else if (element.isJsonArray())
            for (JsonElement entry : element.getAsJsonArray())
                if (entry.isJsonPrimitive()) values.add(entry.getAsString());
        return values;
    }

    private static boolean dimensionExists(MinecraftServer server, String id) {
        var location = Identifier.parse(id);
        if (server.getLevel(ResourceKey.create(Registries.DIMENSION, location)) != null) return true;
        for (var planet : GalaxyData.get(server).planets.values()) if (location.equals(planet.dimension)) return true;
        return false;
    }

    private static void inspect(MinecraftServer server, String id, JsonElement element, List<String> failures) {
        if (element.isJsonArray()) {
            for (JsonElement entry : element.getAsJsonArray()) inspect(server, id, entry, failures);
            return;
        }
        if (!element.isJsonObject()) return;
        for (var entry : element.getAsJsonObject().entrySet()) {
            String name = entry.getKey();
            JsonElement value = entry.getValue();
            switch (name) {
                case "items" -> {
                    for (String item : strings(value))
                        if (!BuiltInRegistries.ITEM.containsKey(Identifier.parse(item)))
                            failures.add(id + " criterion item " + item + " is not registered");
                }
                case "blocks" -> {
                    for (String block : strings(value))
                        if (!BuiltInRegistries.BLOCK.containsKey(Identifier.parse(block)))
                            failures.add(id + " criterion block " + block + " is not registered");
                }
                case "to", "from" -> {
                    for (String dimension : strings(value))
                        if (!dimensionExists(server, dimension))
                            failures.add(id + " criterion dimension " + dimension + " does not exist");
                }
                case "vehicle" -> {
                    if (value.isJsonObject() && value.getAsJsonObject().has("type"))
                        for (String type : strings(value.getAsJsonObject().get("type")))
                            if (!BuiltInRegistries.ENTITY_TYPE.containsKey(Identifier.parse(type)))
                                failures.add(id + " vehicle entity " + type + " is not registered");
                }
                case "trigger" -> {
                    String trigger = value.getAsString();
                    if (!BuiltInRegistries.TRIGGER_TYPES.containsKey(Identifier.parse(trigger)))
                        failures.add(id + " uses unknown trigger " + trigger);
                    if (trigger.equals("minecraft:impossible")) failures.add(id + " can only be granted by command");
                }
                default -> {}
            }
            inspect(server, id, value, failures);
        }
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void everyAdvancementResolvesAgainstRegistriesAndLanguage(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var lang = language();
        var files = server.getResourceManager()
                .listResources(
                        "advancement",
                        location -> location.getNamespace().equals(Main.MODID)
                                && location.getPath().endsWith(".json"));
        List<String> failures = new ArrayList<>();
        Set<Identifier> ids = new HashSet<>();
        List<String> roots = new ArrayList<>();
        for (var file : files.entrySet()) {
            String path = file.getKey().getPath();
            var id = Identifier.fromNamespaceAndPath(
                    Main.MODID, path.substring("advancement/".length(), path.length() - 5));
            ids.add(id);
            JsonObject json;
            try (var reader = file.getValue().openAsReader()) {
                json = JsonParser.parseReader(reader).getAsJsonObject();
            } catch (IOException | RuntimeException exception) {
                failures.add(id + " could not be read: " + exception.getMessage());
                continue;
            }
            var loaded = server.getAdvancements().get(id);
            if (loaded == null) failures.add(id + " did not load");
            var display = json.getAsJsonObject("display");
            if (display == null) {
                failures.add(id + " has no display");
                continue;
            }
            var icon =
                    Identifier.parse(display.getAsJsonObject("icon").get("id").getAsString());
            if (!BuiltInRegistries.ITEM.containsKey(icon) || BuiltInRegistries.ITEM.getValue(icon) == Items.AIR)
                failures.add(id + " icon " + icon + " is not an item");
            for (String field : new String[] {"title", "description"}) {
                String key = display.getAsJsonObject(field).get("translate").getAsString();
                if (!lang.has(key)) failures.add(id + " " + field + " key " + key + " is missing");
                else if (BANNED.matcher(lang.get(key).getAsString()).find())
                    failures.add(id + " " + field + " uses a banned word or dash: " + lang.get(key));
            }
            if (display.has("hidden")
                    && display.get("hidden").getAsBoolean()
                    && !id.getPath().equals("normal/beer")) failures.add(id + " is hidden");
            if (json.has("parent")) {
                var parent = Identifier.parse(json.get("parent").getAsString());
                if (server.getAdvancements().get(parent) == null)
                    failures.add(id + " parent " + parent + " does not exist");
                else if (loaded != null && !loaded.value().parent().equals(Optional.of(parent)))
                    failures.add(id + " loaded with a different parent");
            } else roots.add(id.toString());
            if (!json.has("criteria") || json.getAsJsonObject("criteria").size() == 0)
                failures.add(id + " has no criteria");
            else inspect(server, id.toString(), json.get("criteria"), failures);
        }
        if (!roots.equals(List.of(Main.MODID + ":normal/root"))) failures.add("Expected a single root, found " + roots);
        if (ids.size() < 45) failures.add("Only " + ids.size() + " advancement files were found");
        for (var holder : server.getAdvancements().getAllAdvancements())
            if (holder.id().getNamespace().equals(Main.MODID) && !ids.contains(holder.id()))
                failures.add(holder.id() + " loaded without a matching file");
        helper.assertTrue(failures.isEmpty(), String.join("; ", failures));
        helper.succeed();
    }
}
