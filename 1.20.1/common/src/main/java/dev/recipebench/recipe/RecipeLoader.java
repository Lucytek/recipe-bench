package dev.recipebench.recipe;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.recipebench.menu.GhostTags;
import dev.recipebench.menu.RecipeBenchMenu;
import dev.recipebench.recipe.RecipeStore.Kind;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Riapre nel banco una ricetta salvata, per modificarla. */
public final class RecipeLoader {
    private RecipeLoader() {
    }

    public static void load(MinecraftServer server, RecipeBenchMenu menu, Kind kind, String name) throws IOException {
        Path dir = RecipeFiles.kindDir(server, kind);
        try {
            switch (kind) {
                case CRAFTING -> loadCrafting(menu, dir, name);
                case COOKING -> loadCooking(menu, dir, name);
                case ANVIL_REPAIR -> loadAnvilRepair(menu, dir, name);
                case ANVIL -> loadAnvil(menu, dir, name);
            }
        } catch (RuntimeException e) {
            throw new IOException("Ricetta non leggibile (" + name + "): " + e.getMessage(), e);
        }
    }

    private static void loadCrafting(RecipeBenchMenu menu, Path dir, String name) throws IOException {
        menu.craft.clearContent();
        JsonObject r = RecipeFiles.read(dir.resolve(name + ".json"));
        String type = GsonHelper.getAsString(r, "type");
        if (type.endsWith("crafting_shaped")) {
            menu.setData(RecipeBenchMenu.D_SHAPED, 1);
            JsonArray pattern = GsonHelper.getAsJsonArray(r, "pattern");
            JsonObject key = GsonHelper.getAsJsonObject(r, "key");
            for (int y = 0; y < pattern.size() && y < 3; y++) {
                String row = pattern.get(y).getAsString();
                for (int x = 0; x < row.length() && x < 3; x++) {
                    String symbol = String.valueOf(row.charAt(x));
                    if (!symbol.equals(" ") && key.has(symbol)) {
                        menu.craft.setItem(y * 3 + x, display(key.get(symbol)));
                    }
                }
            }
        } else if (type.endsWith("crafting_shapeless")) {
            menu.setData(RecipeBenchMenu.D_SHAPED, 0);
            JsonArray ings = GsonHelper.getAsJsonArray(r, "ingredients");
            for (int i = 0; i < ings.size() && i < 9; i++) {
                menu.craft.setItem(i, display(ings.get(i)));
            }
        }
        menu.craft.setItem(9, JsonUtil.stackFromJson(r.get("result")));
    }

    private static void loadCooking(RecipeBenchMenu menu, Path dir, String name) throws IOException {
        menu.cook.clearContent();
        Path group = dir.resolve(name);
        int mask = 0;
        JsonObject first = null;
        boolean firstIsSmelting = false;
        String[] files = {"smelting.json", "blasting.json", "smoking.json"};
        int[] bits = {RecipeBenchMenu.COOK_SMELT, RecipeBenchMenu.COOK_BLAST, RecipeBenchMenu.COOK_SMOKE};
        for (int i = 0; i < files.length; i++) {
            Path p = group.resolve(files[i]);
            if (Files.exists(p)) {
                JsonObject cr = RecipeFiles.read(p);
                mask |= bits[i];
                if (first == null) {
                    first = cr;
                    firstIsSmelting = i == 0;
                }
            }
        }
        if (first != null) {
            menu.cook.setItem(0, display(first.get("ingredient")));
            menu.cook.setItem(1, JsonUtil.stackFromJson(first.get("result")));
            menu.setData(RecipeBenchMenu.D_XP, Math.round(GsonHelper.getAsFloat(first, "experience", 0) * 10));
            int time = GsonHelper.getAsInt(first, "cookingtime", firstIsSmelting ? 200 : 100);
            menu.setData(RecipeBenchMenu.D_TIME, Math.max(1, time / (firstIsSmelting ? 20 : 10)));
        }
        menu.setData(RecipeBenchMenu.D_COOK, mask);
    }

    private static void loadAnvilRepair(RecipeBenchMenu menu, Path dir, String name) throws IOException {
        menu.anvil.clearContent();
        JsonObject r = RecipeFiles.read(dir.resolve(name + ".json"));
        menu.anvil.setItem(0, new ItemStack(JsonUtil.item(GsonHelper.getAsString(r, "item"))));
        menu.anvil.setItem(1, display(r.get("material")));
        menu.setData(RecipeBenchMenu.D_PCT, GsonHelper.getAsInt(r, "repair_percent", 25));
        menu.setData(RecipeBenchMenu.D_COST, GsonHelper.getAsInt(r, "xp_cost", 1));
    }

    private static void loadAnvil(RecipeBenchMenu menu, Path dir, String name) throws IOException {
        menu.anvil.clearContent();
        JsonObject r = RecipeFiles.read(dir.resolve(name + ".json"));
        menu.anvil.setItem(0, display(r.get("left")).copyWithCount(GsonHelper.getAsInt(r, "left_count", 1)));
        menu.anvil.setItem(1, display(r.get("right")).copyWithCount(GsonHelper.getAsInt(r, "right_count", 1)));
        menu.anvil.setItem(2, JsonUtil.stackFromJson(r.get("result")));
        menu.setData(RecipeBenchMenu.D_COST, GsonHelper.getAsInt(r, "xp_cost", 1));
    }

    /** Oggetto da mostrare nel banco per un ingrediente salvato (se era un gruppo, lo ricorda). */
    private static ItemStack display(JsonElement json) {
        if (json == null) {
            return ItemStack.EMPTY;
        }
        Ingredient ingredient = Ingredient.fromJson(json);
        ItemStack[] items = ingredient.getItems();
        if (items.length == 0) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = items[0].copyWithCount(1);
        if (json.isJsonObject() && json.getAsJsonObject().has("tag")) {
            ResourceLocation tag = ResourceLocation.tryParse(json.getAsJsonObject().get("tag").getAsString());
            if (tag != null) {
                return GhostTags.withTag(stack, tag);
            }
        }
        return stack;
    }
}
