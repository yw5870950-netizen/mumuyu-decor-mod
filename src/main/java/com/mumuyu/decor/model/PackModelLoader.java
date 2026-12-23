package com.mumuyu.decor.model;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import net.minecraftforge.client.model.geometry.IGeometryLoader;

public class PackModelLoader implements IGeometryLoader<PackModelGeometry> {
    @Override
    public PackModelGeometry read(JsonObject json, JsonDeserializationContext ctx) throws JsonParseException {
        String pack = json.has("pack") ? json.get("pack").getAsString() : "minecraft";
        String model = json.has("model") ? json.get("model").getAsString() : "";
        float scale = json.has("scale") ? json.get("scale").getAsFloat() : 1f;
        float[] rot = { 0, 0, 0 };
        if (json.has("rotation") && json.get("rotation").isJsonArray()) {
            var a = json.getAsJsonArray("rotation");
            for (int i = 0; i < 3 && i < a.size(); i++) rot[i] = a.get(i).getAsFloat();
        }
        return new PackModelGeometry(pack, model, scale, rot);
    }
}
