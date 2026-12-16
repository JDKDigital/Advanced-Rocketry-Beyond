package advRocketry.datagen;

import advRocketry.client.model.ConnectedModelLoader;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.neoforged.neoforge.client.model.generators.template.CustomLoaderBuilder;

final class ConnectedModelBuilder extends CustomLoaderBuilder {
    private final JsonArray connectWith = new JsonArray();
    private int tint = -1;
    private float height = 16;

    ConnectedModelBuilder() {
        super(ConnectedModelLoader.ID, false);
    }

    ConnectedModelBuilder height(float value) {
        height = value;
        return this;
    }

    ConnectedModelBuilder tint(int tint) {
        this.tint = tint;
        return this;
    }

    ConnectedModelBuilder connectWith(String block) {
        connectWith.add(block);
        return this;
    }

    @Override
    protected CustomLoaderBuilder copyInternal() {
        ConnectedModelBuilder builder = new ConnectedModelBuilder();
        builder.tint = tint;
        builder.height = height;
        builder.connectWith.addAll(connectWith);
        return builder;
    }

    @Override
    public JsonObject toJson(JsonObject json) {
        json = super.toJson(json);
        if (height != 16) json.addProperty("height", height);
        if (tint >= 0) json.addProperty("tint_index", tint);
        if (!connectWith.isEmpty()) json.add("connect_with", connectWith);
        return json;
    }
}
