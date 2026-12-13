package dev.recipebench.recipe;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonSyntaxException;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Lettura/scrittura degli oggetti nel formato JSON delle ricette 1.20.1: {"item": "...", "count": n, "nbt": "{...}"}.
 * ("nbt" e' lo stesso campo usato da Forge per i risultati delle ricette.)
 */
public final class JsonUtil {
    private JsonUtil() {
    }

    public static Item item(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        if (rl == null) {
            throw new JsonSyntaxException("Invalid item id '" + id + "'");
        }
        Item item = BuiltInRegistries.ITEM.getOptional(rl).orElseThrow(() -> new JsonSyntaxException("Unknown item '" + id + "'"));
        if (item == Items.AIR) {
            throw new JsonSyntaxException("Empty item '" + id + "'");
        }
        return item;
    }

    public static String itemId(Item item) {
        return BuiltInRegistries.ITEM.getKey(item).toString();
    }

    public static ItemStack stackFromJson(JsonElement element) {
        if (element.isJsonPrimitive()) {
            return new ItemStack(item(element.getAsString()));
        }
        JsonObject json = GsonHelper.convertToJsonObject(element, "item");
        String id = json.has("item") ? GsonHelper.getAsString(json, "item") : GsonHelper.getAsString(json, "id");
        ItemStack stack = new ItemStack(item(id), Math.max(1, GsonHelper.getAsInt(json, "count", 1)));
        if (json.has("nbt")) {
            stack.setTag(nbt(json.get("nbt")));
        }
        return stack;
    }

    public static CompoundTag nbt(JsonElement element) {
        try {
            String text = element.isJsonPrimitive() ? element.getAsString() : element.toString();
            return TagParser.parseTag(text);
        } catch (CommandSyntaxException e) {
            throw new JsonParseException("Invalid NBT: " + e.getMessage());
        }
    }

    public static JsonObject stackToJson(ItemStack stack) {
        JsonObject json = new JsonObject();
        json.addProperty("item", itemId(stack.getItem()));
        json.addProperty("count", stack.getCount());
        CompoundTag tag = stack.getTag();
        if (tag != null && !tag.isEmpty()) {
            json.addProperty("nbt", tag.toString());
        }
        return json;
    }
}
