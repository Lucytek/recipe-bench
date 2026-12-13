package dev.recipebench.recipe;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.recipebench.RecipeBench;
import dev.recipebench.menu.RecipeBenchMenu;
import dev.recipebench.platform.Platform;
import net.minecraft.SharedConstants;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.TypedDataComponent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.pack.PackFormat;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.tags.TagKey;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.BlastingRecipe;
import net.minecraft.world.item.crafting.CookingBookCategory;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapedRecipePattern;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.item.crafting.SmokingRecipe;
import net.minecraft.world.item.crafting.display.SlotDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Legge e scrive le ricette nel datapack del mondo: world/datapacks/recipebench/data/recipebench/recipe/...
 * I file sono ricette Minecraft standard, generate con i codec del gioco (quindi sempre nel formato giusto per la versione).
 */
public final class RecipeStore {
    public static final String PACK_FOLDER = "recipebench";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    /** Dati di un oggetto da non considerare negli ingredienti: un'arma rovinata deve valere come una nuova. */
    private static final Set<DataComponentType<?>> IGNORED = Set.of(DataComponents.DAMAGE, DataComponents.REPAIR_COST);
    private static final Recipe.CommonInfo COMMON = new Recipe.CommonInfo(true);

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

    /** Una ricetta letta da file: il JSON (per il risultato) e la ricetta decodificata. */
    private record Loaded(JsonElement json, Recipe<?> recipe) {
    }

    private RecipeStore() {
    }

    // ---------------------------------------------------------------- percorsi

    private static Path packRoot(MinecraftServer server) {
        return server.getWorldPath(LevelResource.DATAPACK_DIR).resolve(PACK_FOLDER);
    }

    private static Path kindDir(MinecraftServer server, Kind kind) {
        return packRoot(server).resolve("data").resolve(RecipeBench.MOD_ID).resolve("recipe").resolve(kind.folder);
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
        RegistryOps<JsonElement> ops = server.registryAccess().createSerializationContext(JsonOps.INSTANCE);
        HolderGetter<Item> items = server.registryAccess().lookupOrThrow(Registries.ITEM);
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
                Recipe<?> recipe = menu.shaped() ? shaped(grid, result, items) : shapeless(grid, result, items);
                name = chosen != null ? chosen : uniqueName(dir, baseName(result), false);
                write(dir.resolve(name + ".json"), recipe, ops);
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
                Ingredient ing = ingredient(in, items);
                ItemStackTemplate result = ItemStackTemplate.fromNonEmptyStack(out);
                float xp = menu.data(RecipeBenchMenu.D_XP) / 10f;
                int seconds = menu.data(RecipeBenchMenu.D_TIME);
                if ((mask & RecipeBenchMenu.COOK_SMELT) != 0) {
                    write(group.resolve("smelting.json"), new SmeltingRecipe(COMMON,
                            new AbstractCookingRecipe.CookingBookInfo(CookingBookCategory.MISC, ""), ing, result, xp, seconds * 20), ops);
                }
                if ((mask & RecipeBenchMenu.COOK_BLAST) != 0) {
                    write(group.resolve("blasting.json"), new BlastingRecipe(COMMON,
                            new AbstractCookingRecipe.CookingBookInfo(CookingBookCategory.BLOCKS, ""), ing, result, xp, seconds * 10), ops);
                }
                if ((mask & RecipeBenchMenu.COOK_SMOKE) != 0) {
                    write(group.resolve("smoking.json"), new SmokingRecipe(COMMON,
                            new AbstractCookingRecipe.CookingBookInfo(CookingBookCategory.FOOD, ""), ing, result, xp, seconds * 10), ops);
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
                AnvilRepairRecipe recipe = new AnvilRepairRecipe(item.getItem(), ingredient(material, items),
                        menu.data(RecipeBenchMenu.D_PCT), menu.data(RecipeBenchMenu.D_COST));
                name = chosen != null ? chosen : uniqueName(dir, baseName(item) + "_" + baseName(material), false);
                write(dir.resolve(name + ".json"), recipe, ops);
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
                AnvilRecipe recipe = new AnvilRecipe(ingredient(a, items), a.getCount(), ingredient(b, items), b.getCount(),
                        ItemStackTemplate.fromNonEmptyStack(c), menu.data(RecipeBenchMenu.D_COST));
                name = chosen != null ? chosen : uniqueName(dir, baseName(c), false);
                write(dir.resolve(name + ".json"), recipe, ops);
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
        RegistryOps<JsonElement> ops = server.registryAccess().createSerializationContext(JsonOps.INSTANCE);
        ContextMap ctx = SlotDisplayContext.fromLevel(server.overworld());
        Path dir = kindDir(server, kind);
        switch (kind) {
            case CRAFTING -> {
                menu.craft.clearContent();
                Loaded loaded = read(dir.resolve(name + ".json"), ops);
                Recipe<?> r = loaded.recipe();
                if (r instanceof ShapedRecipe sr) {
                    menu.setData(RecipeBenchMenu.D_SHAPED, 1);
                    List<Optional<Ingredient>> ings = sr.getIngredients();
                    for (int y = 0; y < sr.getHeight(); y++) {
                        for (int x = 0; x < sr.getWidth(); x++) {
                            Optional<Ingredient> ing = ings.get(y * sr.getWidth() + x);
                            menu.craft.setItem(y * 3 + x, ing.map(i -> display(i, ctx)).orElse(ItemStack.EMPTY));
                        }
                    }
                } else if (r instanceof ShapelessRecipe) {
                    menu.setData(RecipeBenchMenu.D_SHAPED, 0);
                    // la ricetta senza forma non espone i suoi ingredienti: si leggono dal file
                    List<Ingredient> ings = loaded.json().isJsonObject() && loaded.json().getAsJsonObject().has("ingredients")
                            ? Ingredient.CODEC.listOf().parse(ops, loaded.json().getAsJsonObject().get("ingredients"))
                            .result().orElse(List.of())
                            : List.of();
                    for (int i = 0; i < ings.size() && i < 9; i++) {
                        menu.craft.setItem(i, display(ings.get(i), ctx));
                    }
                }
                menu.craft.setItem(9, resultOf(loaded.json(), ops));
            }
            case COOKING -> {
                menu.cook.clearContent();
                Path group = dir.resolve(name);
                int mask = 0;
                AbstractCookingRecipe first = null;
                JsonElement firstJson = null;
                boolean firstIsSmelting = false;
                String[] files = {"smelting.json", "blasting.json", "smoking.json"};
                int[] bits = {RecipeBenchMenu.COOK_SMELT, RecipeBenchMenu.COOK_BLAST, RecipeBenchMenu.COOK_SMOKE};
                for (int i = 0; i < files.length; i++) {
                    Path p = group.resolve(files[i]);
                    Loaded loaded = Files.exists(p) ? read(p, ops) : null;
                    if (loaded != null && loaded.recipe() instanceof AbstractCookingRecipe cr) {
                        mask |= bits[i];
                        if (first == null) {
                            first = cr;
                            firstJson = loaded.json();
                            firstIsSmelting = i == 0;
                        }
                    }
                }
                if (first != null) {
                    menu.cook.setItem(0, display(first.input(), ctx));
                    menu.cook.setItem(1, resultOf(firstJson, ops));
                    menu.setData(RecipeBenchMenu.D_XP, Math.round(first.experience() * 10));
                    menu.setData(RecipeBenchMenu.D_TIME, Math.max(1, first.cookingTime() / (firstIsSmelting ? 20 : 10)));
                }
                menu.setData(RecipeBenchMenu.D_COOK, mask);
            }
            case ANVIL_REPAIR -> {
                menu.anvil.clearContent();
                if (read(dir.resolve(name + ".json"), ops).recipe() instanceof AnvilRepairRecipe r) {
                    menu.anvil.setItem(0, new ItemStack(r.item()));
                    menu.anvil.setItem(1, display(r.material(), ctx));
                    menu.setData(RecipeBenchMenu.D_PCT, r.repairPercent());
                    menu.setData(RecipeBenchMenu.D_COST, r.xpCost());
                }
            }
            case ANVIL -> {
                menu.anvil.clearContent();
                if (read(dir.resolve(name + ".json"), ops).recipe() instanceof AnvilRecipe r) {
                    menu.anvil.setItem(0, display(r.left(), ctx).copyWithCount(r.leftCount()));
                    menu.anvil.setItem(1, display(r.right(), ctx).copyWithCount(r.rightCount()));
                    menu.anvil.setItem(2, r.result().create());
                    menu.setData(RecipeBenchMenu.D_COST, r.xpCost());
                }
            }
        }
    }

    // ---------------------------------------------------------------- costruzione ricette

    private static ShapedRecipe shaped(List<ItemStack> grid, ItemStack result, HolderGetter<Item> items) {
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
                if (ItemStack.isSameItemSameComponents(keys.get(k), st)) {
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
        List<String> pattern = new ArrayList<>();
        for (int r = minR; r <= maxR; r++) {
            StringBuilder row = new StringBuilder();
            for (int c = minC; c <= maxC; c++) {
                row.append(cells[r * 3 + c]);
            }
            pattern.add(row.toString());
        }
        Map<Character, Ingredient> key = new LinkedHashMap<>();
        for (int k = 0; k < keys.size(); k++) {
            key.put((char) ('A' + k), ingredient(keys.get(k), items));
        }
        return new ShapedRecipe(COMMON, new CraftingRecipe.CraftingBookInfo(CraftingBookCategory.MISC, ""),
                ShapedRecipePattern.of(key, pattern), ItemStackTemplate.fromNonEmptyStack(result));
    }

    private static ShapelessRecipe shapeless(List<ItemStack> grid, ItemStack result, HolderGetter<Item> items) {
        List<Ingredient> list = new ArrayList<>();
        for (ItemStack st : grid) {
            if (!st.isEmpty()) {
                list.add(ingredient(st, items));
            }
        }
        return new ShapelessRecipe(COMMON, new CraftingRecipe.CraftingBookInfo(CraftingBookCategory.MISC, ""),
                ItemStackTemplate.fromNonEmptyStack(result), list);
    }

    /** Ingrediente dall'oggetto messo nel banco; se ha dati speciali (es. tipo di pozione) li richiede. */
    static Ingredient ingredient(ItemStack stack, HolderGetter<Item> items) {
        Identifier tag = RecipeBenchMenu.getTag(stack);
        if (tag != null) {
            return Ingredient.of(items.getOrThrow(TagKey.create(Registries.ITEM, tag)));
        }
        DataComponentPatch.Builder builder = DataComponentPatch.builder();
        boolean any = false;
        for (TypedDataComponent<?> c : stack.getComponentsPatch().split().added()) {
            if (IGNORED.contains(c.type())) {
                continue;
            }
            put(builder, c.type(), c.value());
            any = true;
        }
        return any ? Platform.INSTANCE.componentsIngredient(stack.getItem(), builder.build()) : Ingredient.of(stack.getItem());
    }

    @SuppressWarnings("unchecked")
    private static <T> void put(DataComponentPatch.Builder builder, DataComponentType<T> type, Object value) {
        builder.set(type, (T) value);
    }

    /** Oggetto da mostrare nel banco per un ingrediente salvato (se era un gruppo, lo ricorda). */
    private static ItemStack display(Ingredient ingredient, ContextMap ctx) {
        SlotDisplay slotDisplay = ingredient.display();
        ItemStack stack = slotDisplay.resolveForFirstStack(ctx);
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        stack = stack.copyWithCount(1);
        if (slotDisplay instanceof SlotDisplay.TagSlotDisplay tagDisplay) {
            Identifier tagId = tagDisplay.tag().unwrapKey().map(TagKey::location).orElse(null);
            if (tagId != null) {
                return RecipeBenchMenu.withTag(stack, tagId);
            }
        }
        return stack;
    }

    /** Il risultato scritto nel file della ricetta (campo "result"). */
    private static ItemStack resultOf(JsonElement json, RegistryOps<JsonElement> ops) {
        if (json == null || !json.isJsonObject() || !json.getAsJsonObject().has("result")) {
            return ItemStack.EMPTY;
        }
        return ItemStackTemplate.CODEC.parse(ops, json.getAsJsonObject().get("result")).result()
                .map(ItemStackTemplate::create).orElse(ItemStack.EMPTY);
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
            RegistryOps<JsonElement> ops = server.registryAccess().createSerializationContext(JsonOps.INSTANCE);
            Path dir = kindDir(server, kind);
            Loaded loaded = null;
            if (kind == Kind.COOKING) {
                for (String file : new String[]{"smelting.json", "blasting.json", "smoking.json"}) {
                    Path p = dir.resolve(name).resolve(file);
                    if (Files.exists(p)) {
                        loaded = read(p, ops);
                        break;
                    }
                }
            } else {
                loaded = read(dir.resolve(name + ".json"), ops);
            }
            if (loaded == null) {
                return ItemStack.EMPTY;
            }
            if (loaded.recipe() instanceof AnvilRepairRecipe r) {
                return new ItemStack(r.item());
            }
            ItemStack result = resultOf(loaded.json(), ops);
            return result.isEmpty() ? ItemStack.EMPTY : result.copyWithCount(1);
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

    private static void write(Path file, Recipe<?> recipe, RegistryOps<JsonElement> ops) throws IOException {
        JsonElement json = Recipe.DIRECT_CODEC.encodeStart(ops, recipe).getOrThrow(msg -> new IOException("Ricetta non valida: " + msg));
        Files.createDirectories(file.getParent());
        Files.writeString(file, GSON.toJson(json), StandardCharsets.UTF_8);
    }

    private static Loaded read(Path file, RegistryOps<JsonElement> ops) throws IOException {
        JsonElement json = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
        Recipe<?> recipe = Recipe.DIRECT_CODEC.parse(ops, json)
                .getOrThrow(msg -> new IOException("Ricetta non leggibile (" + file.getFileName() + "): " + msg));
        return new Loaded(json, recipe);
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

    /**
     * Scrive il pack.mcmeta del datapack con il formato di questa versione di Minecraft (min_format/max_format).
     * Se il file esiste ma dichiara un altro formato (es. un mondo creato con una versione precedente), viene aggiornato.
     */
    private static void ensurePackMeta(MinecraftServer server) throws IOException {
        Path meta = packRoot(server).resolve("pack.mcmeta");
        PackFormat format = SharedConstants.getCurrentVersion().packVersion(PackType.SERVER_DATA);
        String text = "{\n  \"pack\": {\n    \"min_format\": " + format.major() + ",\n    \"max_format\": " + format.major()
                + ",\n    \"description\": \"Recipes created with Recipe Bench\"\n  }\n}\n";
        if (Files.exists(meta) && Files.readString(meta, StandardCharsets.UTF_8).equals(text)) {
            return;
        }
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
