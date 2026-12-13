package dev.recipebench.recipe;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.recipebench.RecipeBench;
import dev.recipebench.menu.RecipeBenchMenu;
import dev.recipebench.platform.Platform;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Legge e scrive le ricette nel datapack del mondo: world/datapacks/recipebench/data/recipebench/recipes/...
 * I file sono ricette Minecraft 1.20.1 standard (crafting_shaped/shapeless, smelting/blasting/smoking) piu' i due tipi
 * della mod (recipebench:anvil e recipebench:anvil_repair).
 */
public final class RecipeStore {
    public static final String PACK_FOLDER = "recipebench";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    /** Dati di un oggetto da non considerare negli ingredienti: un'arma rovinata deve valere come una nuova. */
    private static final Set<String> IGNORED = Set.of("Damage", "RepairCost", RecipeBenchMenu.TAG_KEY);

    public enum Kind {
        CRAFTING("crafting"), COOKING("cooking"), ANVIL_REPAIR("anvil_repair"), ANVIL("anvil");
        final String folder;

        Kind(String folder) {
            this.folder = folder;
        }
    }

    /** Errore da mostrare al giocatore. */
    public static final class BenchException extends Exception {
        public final Component message;

        public BenchException(String key, Object... args) {
            super(key);
            this.message = Component.translatable(key, args);
        }
    }

    private RecipeStore() {
    }

    // ---------------------------------------------------------------- percorsi

    private static Path packRoot(MinecraftServer server) {
        return server.getWorldPath(LevelResource.DATAPACK_DIR).resolve(PACK_FOLDER);
    }

    private static Path kindDir(MinecraftServer server, Kind kind) {
        // 1.20.1: la cartella delle ricette si chiama "recipes" (al plurale)
        return packRoot(server).resolve("data").resolve(RecipeBench.MOD_ID).resolve("recipes").resolve(kind.folder);
    }

    // ---------------------------------------------------------------- elenco

    public static List<String> list(MinecraftServer server, Kind kind) {
        Path dir = kindDir(server, kind);
        if (!Files.isDirectory(dir)) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(dir)) {
            if (kind == Kind.COOKING) {
                return files.filter(Files::isDirectory).map(p -> p.getFileName().toString()).sorted().toList();
            }
            return files.map(p -> p.getFileName().toString())
                    .filter(n -> n.endsWith(".json"))
                    .map(n -> n.substring(0, n.length() - 5))
                    .sorted().toList();
        } catch (IOException e) {
            RecipeBench.LOG.error("Impossibile leggere {}", dir, e);
            return List.of();
        }
    }

    // ---------------------------------------------------------------- salvataggio

    /**
     * Salva lo stato del banco come ricetta.
     *
     * @param existing  nome della ricetta da sovrascrivere, o null per crearne una nuova
     * @param requested nome scelto dal giocatore (gia' ripulito con {@link #sanitize}), o null per generarlo
     * @return il nome della ricetta salvata
     */
    public static String save(MinecraftServer server, RecipeBenchMenu menu, Kind kind, String existing, String requested)
            throws BenchException, IOException {
        Path dir = kindDir(server, kind);
        if (requested != null && !requested.equals(existing) && exists(dir, kind, requested)) {
            throw new BenchException("message.recipebench.name_taken", displayName(requested));
        }
        // se il giocatore ha scelto un nome si usa quello; altrimenti si tiene il nome attuale o se ne genera uno
        String chosen = requested != null ? requested : existing;
        String name;
        switch (kind) {
            case CRAFTING -> {
                List<ItemStack> grid = new ArrayList<>();
                for (int i = 0; i < 9; i++) {
                    grid.add(menu.craft.getItem(i));
                }
                ItemStack result = menu.craft.getItem(9);
                if (grid.stream().allMatch(ItemStack::isEmpty)) {
                    throw new BenchException("message.recipebench.need_ingredient");
                }
                if (result.isEmpty()) {
                    throw new BenchException("message.recipebench.need_result");
                }
                JsonObject recipe = menu.shaped() ? shaped(grid, result) : shapeless(grid, result);
                name = chosen != null ? chosen : uniqueName(dir, baseName(result), false);
                write(dir.resolve(name + ".json"), recipe);
            }
            case COOKING -> {
                ItemStack in = menu.cook.getItem(0);
                ItemStack out = menu.cook.getItem(1);
                int mask = menu.data(RecipeBenchMenu.D_COOK);
                if (in.isEmpty()) {
                    throw new BenchException("message.recipebench.need_input");
                }
                if (out.isEmpty()) {
                    throw new BenchException("message.recipebench.need_result");
                }
                if (mask == 0) {
                    throw new BenchException("message.recipebench.need_furnace");
                }
                name = chosen != null ? chosen : uniqueName(dir, baseName(out), true);
                Path group = dir.resolve(name);
                deleteTree(group);
                JsonElement ing = ingredient(in);
                float xp = menu.data(RecipeBenchMenu.D_XP) / 10f;
                int seconds = menu.data(RecipeBenchMenu.D_TIME);
                if ((mask & RecipeBenchMenu.COOK_SMELT) != 0) {
                    write(group.resolve("smelting.json"), cooking("minecraft:smelting", "misc", ing, out, xp, seconds * 20));
                }
                if ((mask & RecipeBenchMenu.COOK_BLAST) != 0) {
                    write(group.resolve("blasting.json"), cooking("minecraft:blasting", "blocks", ing, out, xp, seconds * 10));
                }
                if ((mask & RecipeBenchMenu.COOK_SMOKE) != 0) {
                    write(group.resolve("smoking.json"), cooking("minecraft:smoking", "food", ing, out, xp, seconds * 10));
                }
            }
            case ANVIL_REPAIR -> {
                ItemStack item = menu.anvil.getItem(0);
                ItemStack material = menu.anvil.getItem(1);
                if (item.isEmpty()) {
                    throw new BenchException("message.recipebench.need_repair_item");
                }
                if (material.isEmpty()) {
                    throw new BenchException("message.recipebench.need_material");
                }
                if (!item.isDamageableItem()) {
                    throw new BenchException("message.recipebench.not_damageable");
                }
                JsonObject recipe = new JsonObject();
                recipe.addProperty("type", RecipeBench.MOD_ID + ":anvil_repair");
                recipe.addProperty("item", JsonUtil.itemId(item.getItem()));
                recipe.add("material", ingredient(material));
                recipe.addProperty("repair_percent", menu.data(RecipeBenchMenu.D_PCT));
                recipe.addProperty("xp_cost", menu.data(RecipeBenchMenu.D_COST));
                name = chosen != null ? chosen : uniqueName(dir, baseName(item) + "_" + baseName(material), false);
                write(dir.resolve(name + ".json"), recipe);
            }
            case ANVIL -> {
                ItemStack a = menu.anvil.getItem(0);
                ItemStack b = menu.anvil.getItem(1);
                ItemStack c = menu.anvil.getItem(2);
                if (a.isEmpty() || b.isEmpty()) {
                    throw new BenchException("message.recipebench.need_ab");
                }
                if (c.isEmpty()) {
                    throw new BenchException("message.recipebench.need_result");
                }
                JsonObject recipe = new JsonObject();
                recipe.addProperty("type", RecipeBench.MOD_ID + ":anvil");
                recipe.add("left", ingredient(a));
                recipe.addProperty("left_count", a.getCount());
                recipe.add("right", ingredient(b));
                recipe.addProperty("right_count", b.getCount());
                recipe.add("result", JsonUtil.stackToJson(c));
                recipe.addProperty("xp_cost", menu.data(RecipeBenchMenu.D_COST));
                name = chosen != null ? chosen : uniqueName(dir, baseName(c), false);
                write(dir.resolve(name + ".json"), recipe);
            }
            default -> throw new IllegalStateException();
        }
        // ricetta rinominata: si toglie il file col vecchio nome
        if (existing != null && !existing.equals(name)) {
            if (kind == Kind.COOKING) {
                deleteTree(dir.resolve(existing));
            } else {
                Files.deleteIfExists(dir.resolve(existing + ".json"));
            }
        }
        ensurePackMeta(server);
        reload(server);
        return name;
    }

    public static void delete(MinecraftServer server, Kind kind, String name) throws IOException {
        Path dir = kindDir(server, kind);
        if (kind == Kind.COOKING) {
            deleteTree(dir.resolve(name));
        } else {
            Files.deleteIfExists(dir.resolve(name + ".json"));
        }
        reload(server);
    }

    // ---------------------------------------------------------------- caricamento nel banco

    public static void load(MinecraftServer server, RecipeBenchMenu menu, Kind kind, String name) throws IOException {
        Path dir = kindDir(server, kind);
        try {
            switch (kind) {
                case CRAFTING -> {
                    menu.craft.clearContent();
                    JsonObject r = read(dir.resolve(name + ".json"));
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
                case COOKING -> {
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
                            JsonObject cr = read(p);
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
                case ANVIL_REPAIR -> {
                    menu.anvil.clearContent();
                    JsonObject r = read(dir.resolve(name + ".json"));
                    menu.anvil.setItem(0, new ItemStack(JsonUtil.item(GsonHelper.getAsString(r, "item"))));
                    menu.anvil.setItem(1, display(r.get("material")));
                    menu.setData(RecipeBenchMenu.D_PCT, GsonHelper.getAsInt(r, "repair_percent", 25));
                    menu.setData(RecipeBenchMenu.D_COST, GsonHelper.getAsInt(r, "xp_cost", 1));
                }
                case ANVIL -> {
                    menu.anvil.clearContent();
                    JsonObject r = read(dir.resolve(name + ".json"));
                    menu.anvil.setItem(0, display(r.get("left")).copyWithCount(GsonHelper.getAsInt(r, "left_count", 1)));
                    menu.anvil.setItem(1, display(r.get("right")).copyWithCount(GsonHelper.getAsInt(r, "right_count", 1)));
                    menu.anvil.setItem(2, JsonUtil.stackFromJson(r.get("result")));
                    menu.setData(RecipeBenchMenu.D_COST, GsonHelper.getAsInt(r, "xp_cost", 1));
                }
            }
        } catch (RuntimeException e) {
            throw new IOException("Ricetta non leggibile (" + name + "): " + e.getMessage(), e);
        }
    }

    // ---------------------------------------------------------------- costruzione ricette

    private static JsonObject shaped(List<ItemStack> grid, ItemStack result) {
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

    private static JsonObject shapeless(List<ItemStack> grid, ItemStack result) {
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
    private static JsonObject cooking(String type, String category, JsonElement ingredient, ItemStack out, float xp, int time) {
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
        ResourceLocation tag = RecipeBenchMenu.getTag(stack);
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
                return RecipeBenchMenu.withTag(stack, tag);
            }
        }
        return stack;
    }

    // ---------------------------------------------------------------- nomi e icone

    /**
     * Trasforma il nome scritto dal giocatore in un nome di file valido per Minecraft
     * ("Pozione del Salto" diventa "pozione_del_salto"). Restituisce null se non resta niente.
     */
    public static String sanitize(String raw) {
        if (raw == null) {
            return null;
        }
        String s = Normalizer.normalize(raw, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        s = s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_+|_+$", "");
        if (s.length() > 48) {
            s = s.substring(0, 48).replaceAll("_+$", "");
        }
        return s.isEmpty() ? null : s;
    }

    /** Nome da mostrare: "pozione_del_salto" diventa "pozione del salto". */
    public static String displayName(String name) {
        return name.replace('_', ' ');
    }

    private static boolean exists(Path dir, Kind kind, String name) {
        return Files.exists(kind == Kind.COOKING ? dir.resolve(name) : dir.resolve(name + ".json"));
    }

    /** L'oggetto che la ricetta produce (o ripara), da mostrare come icona nella lista. */
    public static ItemStack icon(MinecraftServer server, Kind kind, String name) {
        try {
            Path dir = kindDir(server, kind);
            JsonObject recipe = null;
            if (kind == Kind.COOKING) {
                for (String file : new String[]{"smelting.json", "blasting.json", "smoking.json"}) {
                    Path p = dir.resolve(name).resolve(file);
                    if (Files.exists(p)) {
                        recipe = read(p);
                        break;
                    }
                }
            } else {
                recipe = read(dir.resolve(name + ".json"));
            }
            if (recipe == null) {
                return ItemStack.EMPTY;
            }
            if (kind == Kind.ANVIL_REPAIR) {
                return new ItemStack(JsonUtil.item(GsonHelper.getAsString(recipe, "item")));
            }
            return JsonUtil.stackFromJson(recipe.get("result")).copyWithCount(1);
        } catch (Exception e) {
            return ItemStack.EMPTY;
        }
    }

    // ---------------------------------------------------------------- file

    private static String baseName(ItemStack stack) {
        String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        return path.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "_");
    }

    private static String uniqueName(Path dir, String base, boolean folder) {
        String name = base;
        int n = 2;
        while (Files.exists(folder ? dir.resolve(name) : dir.resolve(name + ".json"))) {
            name = base + "_" + n++;
        }
        return name;
    }

    private static void write(Path file, JsonObject recipe) throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, GSON.toJson(recipe), StandardCharsets.UTF_8);
    }

    private static JsonObject read(Path file) throws IOException {
        JsonElement json = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
        if (!json.isJsonObject()) {
            throw new IOException("Ricetta non leggibile (" + file.getFileName() + ")");
        }
        return json.getAsJsonObject();
    }

    private static void deleteTree(Path dir) throws IOException {
        if (!Files.exists(dir)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(dir)) {
            for (Path p : walk.sorted(Comparator.reverseOrder()).toList()) {
                Files.delete(p);
            }
        }
    }

    private static void ensurePackMeta(MinecraftServer server) throws IOException {
        Path meta = packRoot(server).resolve("pack.mcmeta");
        if (Files.exists(meta)) {
            return;
        }
        int format = SharedConstants.getCurrentVersion().getPackVersion(PackType.SERVER_DATA);
        String text = "{\n  \"pack\": {\n    \"pack_format\": " + format
                + ",\n    \"description\": \"Recipes created with Recipe Bench\"\n  }\n}\n";
        Files.createDirectories(meta.getParent());
        Files.writeString(meta, text, StandardCharsets.UTF_8);
    }

    /** Ricarica le ricette e si assicura che il datapack della mod sia attivo (come /datapack enable). */
    private static void reload(MinecraftServer server) {
        PackRepository repo = server.getPackRepository();
        repo.reload();
        List<String> selected = new ArrayList<>(repo.getSelectedIds());
        String id = "file/" + PACK_FOLDER;
        if (!selected.contains(id) && repo.getAvailableIds().contains(id)) {
            selected.add(id);
        }
        server.reloadResources(selected).exceptionally(t -> {
            RecipeBench.LOG.error("Ricaricamento delle ricette fallito", t);
            return null;
        });
    }
}
