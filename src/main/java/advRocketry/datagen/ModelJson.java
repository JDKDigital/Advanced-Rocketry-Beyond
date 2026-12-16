package advRocketry.datagen;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import net.minecraft.core.Direction;
import net.neoforged.neoforge.client.model.generators.template.CustomLoaderBuilder;

final class ModelJson {
    private String parent;
    private Boolean ambientOcclusion;
    private boolean forceTranslucent;
    private CustomLoaderBuilder loader;
    private final Map<String, String> textures = new LinkedHashMap<>();
    private final List<Element> elements = new ArrayList<>();
    private final JsonObject display = new JsonObject();

    ModelJson parent(String parent) {
        this.parent = parent;
        return this;
    }

    ModelJson texture(String key, String value) {
        textures.put(key, value);
        return this;
    }

    ModelJson ao(boolean value) {
        ambientOcclusion = value;
        return this;
    }

    ModelJson forceTranslucent() {
        forceTranslucent = true;
        return this;
    }

    ModelJson loader(CustomLoaderBuilder loader) {
        this.loader = loader;
        return this;
    }

    ModelJson display(String context, float[] rotation, float[] translation, float scale) {
        JsonObject transform = new JsonObject();
        transform.add("rotation", array(rotation));
        transform.add("translation", array(translation));
        transform.add("scale", array(new float[] {scale, scale, scale}));
        display.add(context, transform);
        return this;
    }

    Element element() {
        Element element = new Element(this);
        elements.add(element);
        return element;
    }

    JsonObject toJson() {
        JsonObject json = new JsonObject();
        if (parent != null) json.addProperty("parent", parent);
        if (ambientOcclusion != null) json.addProperty("ambientocclusion", ambientOcclusion);
        if (!textures.isEmpty()) {
            JsonObject object = new JsonObject();
            textures.forEach((key, value) -> {
                if (forceTranslucent && !value.startsWith("#")) {
                    JsonObject material = new JsonObject();
                    material.addProperty("sprite", value);
                    material.addProperty("force_translucent", true);
                    object.add(key, material);
                } else object.addProperty(key, value);
            });
            json.add("textures", object);
        }
        if (!display.isEmpty()) json.add("display", display);
        if (!elements.isEmpty()) {
            JsonArray array = new JsonArray();
            for (Element element : elements) array.add(element.toJson());
            json.add("elements", array);
        }
        if (loader != null) return loader.toJson(json);
        return json;
    }

    private static JsonArray array(float... values) {
        JsonArray array = new JsonArray();
        for (float value : values) {
            if ((int) value == value) array.add((int) value);
            else array.add(value);
        }
        return array;
    }

    static final class Element {
        private final ModelJson model;
        private float[] from = {0, 0, 0};
        private float[] to = {16, 16, 16};
        private final Map<Direction, Face> faces = new EnumMap<>(Direction.class);

        private Element(ModelJson model) {
            this.model = model;
        }

        Element from(float x, float y, float z) {
            from = new float[] {x, y, z};
            return this;
        }

        Element to(float x, float y, float z) {
            to = new float[] {x, y, z};
            return this;
        }

        Face face(Direction direction) {
            return faces.computeIfAbsent(direction, key -> new Face(this));
        }

        Element allFaces(BiConsumer<Direction, Face> action) {
            for (Direction direction : Direction.values()) action.accept(direction, face(direction));
            return this;
        }

        ModelJson end() {
            return model;
        }

        private JsonObject toJson() {
            JsonObject json = new JsonObject();
            json.add("from", array(from));
            json.add("to", array(to));
            JsonObject object = new JsonObject();
            faces.forEach((direction, face) -> object.add(direction.getSerializedName(), face.toJson()));
            json.add("faces", object);
            return json;
        }
    }

    static final class Face {
        private final Element element;
        private float[] uv;
        private String texture;
        private Direction cullface;
        private int tintIndex = -1;

        private Face(Element element) {
            this.element = element;
        }

        Face uvs(float u1, float v1, float u2, float v2) {
            uv = new float[] {u1, v1, u2, v2};
            return this;
        }

        Face texture(String texture) {
            this.texture = texture;
            return this;
        }

        Face cullface(Direction direction) {
            cullface = direction;
            return this;
        }

        Face tintindex(int index) {
            tintIndex = index;
            return this;
        }

        Element end() {
            return element;
        }

        private JsonObject toJson() {
            JsonObject json = new JsonObject();
            if (uv != null) json.add("uv", array(uv));
            json.addProperty("texture", texture);
            if (cullface != null) json.addProperty("cullface", cullface.getSerializedName());
            if (tintIndex != -1) json.addProperty("tintindex", tintIndex);
            return json;
        }
    }
}
