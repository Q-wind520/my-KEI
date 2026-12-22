package top.qwind.mykei.tool.game;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.core.BlockPos;
import top.qwind.mykei.action.ActionArgs;
import top.qwind.mykei.tool.ToolSupport;

final class ContainerToolSupport {
    private ContainerToolSupport() {
    }

    static String posString(BlockPos pos) {
        return "(" + pos.getX() + "," + pos.getY() + "," + pos.getZ() + ")";
    }

    static JsonObject posProperty() {
        return BlockToolSchema.posProperty();
    }

    static JsonObject intProperty(String description) {
        JsonObject o = new JsonObject();
        o.addProperty("type", "integer");
        o.addProperty("description", description);
        return o;
    }

    static JsonObject requiredSchema(String... fields) {
        JsonObject schema = ToolSupport.objectSchema();
        JsonArray required = new JsonArray();
        for (String field : fields) {
            required.add(field);
        }
        schema.add("required", required);
        return schema;
    }
}
