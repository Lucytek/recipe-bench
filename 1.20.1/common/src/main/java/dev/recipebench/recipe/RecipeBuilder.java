package dev.recipebench.recipe;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.recipebench.menu.GhostTags;
import dev.recipebench.platform.Platform;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Costruisce le ricette a partire dagli oggetti messi nel banco. */
final class RecipeBuilder {
    /** Dati di un oggetto da non considerare negli ingredienti: un'arma rovinata deve valere come una nuova. */
    private static final Set<String> IGNORED = Set.of("Damage", "RepairCost", GhostTags.TAG_KEY);

    private RecipeBuilder() {
    }

    static JsonObject shaped(List<ItemStack> grid, ItemStack result) {
        List<ItemStack> keys = new ArrayList<>();
        char[] cells = new char[9];
        for (int i = 0; i < 9; i++) {
            ItemStack st = grid.get(i);
            if (st.isEmpty()) {
                cells[i] = ' ';
                continue;
            }
            int found = -1;
            for (int k = 0; k < keys.size(); k++) {
                if (ItemStack.isSameItemSameTags(keys.get(k), st)) {
                    found = k;
                    break;
                }
            }
            if (found < 0) {
                keys.add(st);
                found = keys.size() - 1;
            }
            cells[i] = (char) ('A' + found);
        }
        int minR = 3, maxR = -1, minC = 3, maxC = -1;
        for (int i = 0; i < 9; i++) {
            if (cells[i] != ' ') {
                minR = Math.min(minR, i / 3);
                maxR = Math.max(maxR, i / 3);
                minC = Math.min(minC, i % 3);
                maxC = Math.max(maxC, i % 3);
            }
        }
        JsonArray pattern = new JsonArray();
        for (int r = minR; r <= maxR; r++) {
            StringBuilder row = new StringBuilder();
            for (int c = minC; c <= maxC; c++) {
                row.append(cells[r * 3 + c]);
            }
            pattern.add(row.toString());
        }
        JsonObject key = new JsonObject();
        for (int k = 0; k < keys.size(); k++) {
            key.add(String.valueOf((char) ('A' + k)), ingredient(keys.get(k)));
        }
        JsonObject json = new JsonObject();
        json.addProperty("type", "minecraft:crafting_shaped");
        json.addProperty("category", "misc");
        json.add("key", key);
        json.add("pattern", pattern);
        json.add("result", JsonUtil.stackToJson(result));
        json.addProperty("show_notification", true);
        return json;
    }

    static JsonObject shapeless(List<ItemStack> grid, ItemStack result) {
        JsonArray list = new JsonArray();
        for (ItemStack st : grid) {
            if (!st.isEmpty()) {
                list.add(ingredient(st));
            }
        }
        JsonObject json = new JsonObject();
        json.addProperty("type", "minecraft:crafting_shapeless");
        json.addProperty("category", "misc");
        json.add("ingredients", list);
        json.add("result", JsonUtil.stackToJson(result));
        return json;
    }

    /**
     * Ricetta di cottura. Il risultato e' scritto come semplice id (formato vanilla 1.20.1) se e' un solo oggetto senza
     * dati; altrimenti come oggetto {"item","count","nbt"} (letto nativamente da Forge, e dalla mixin della mod su Fabric).
     */
    static JsonObject cooking(String type, String category, JsonElement ingredient, ItemStack out, float xp, int time) {
        JsonObject json = new JsonObject();
        json.addProperty("type", type);
        json.addProperty("category", category);
        json.add("ingredient", ingredient);
        CompoundTag tag = out.getTag();
        if (out.getCount() == 1 && (tag == null || tag.isEmpty())) {
            json.addProperty("result", JsonUtil.itemId(out.getItem()));
        } else {
            json.add("result", JsonUtil.stackToJson(out));
        }
        json.addProperty("experience", xp);
        json.addProperty("cookingtime", time);
        return json;
    }

    /** Ingrediente (in JSON) dall'oggetto messo nel banco; se ha dati speciali (es. tipo di pozione) li richiede. */
    static JsonElement ingredient(ItemStack stack) {
        ResourceLocation tag = GhostTags.getTag(stack);
        if (tag != null) {
            JsonObject json = new JsonObject();
            json.addProperty("tag", tag.toString());
            return json;
        }
        CompoundTag nbt = stack.getTag() == null ? new CompoundTag() : stack.getTag().copy();
        for (String key : IGNORED) {
            nbt.remove(key);
        }
        if (!nbt.isEmpty()) {
            return Platform.INSTANCE.nbtIngredient(stack.getItem(), nbt).toJson();
        }
        JsonObject json = new JsonObject();
        json.addProperty("item", JsonUtil.itemId(stack.getItem()));
        return json;
    }
}
