package dev.recipebench.recipe;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import dev.recipebench.RecipeBench;
import dev.recipebench.recipe.RecipeStore.Kind;
import net.minecraft.SharedConstants;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.pack.PackFormat;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/** I file delle ricette su disco: percorsi, lettura, scrittura e attivazione del datapack. */
final class RecipeFiles {
    private static final String PACK_FOLDER = "recipebench";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    /** Una ricetta letta da file: il JSON (per il risultato) e la ricetta decodificata. */
    record Loaded(JsonElement json, Recipe<?> recipe) {
    }

    private RecipeFiles() {
    }

    static Path packRoot(MinecraftServer server) {
        return server.getWorldPath(LevelResource.DATAPACK_DIR).resolve(PACK_FOLDER);
    }

    static Path kindDir(MinecraftServer server, Kind kind) {
        return packRoot(server).resolve("data").resolve(RecipeBench.MOD_ID).resolve("recipe").resolve(kind.folder);
    }

    static boolean exists(Path dir, Kind kind, String name) {
        return Files.exists(kind == Kind.COOKING ? dir.resolve(name) : dir.resolve(name + ".json"));
    }

    static void write(Path file, Recipe<?> recipe, RegistryOps<JsonElement> ops) throws IOException {
        JsonElement json = Recipe.DIRECT_CODEC.encodeStart(ops, recipe).getOrThrow(msg -> new IOException("Ricetta non valida: " + msg));
        Files.createDirectories(file.getParent());
        Files.writeString(file, GSON.toJson(json), StandardCharsets.UTF_8);
    }

    static Loaded read(Path file, RegistryOps<JsonElement> ops) throws IOException {
        JsonElement json = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
        Recipe<?> recipe = Recipe.DIRECT_CODEC.parse(ops, json)
                .getOrThrow(msg -> new IOException("Ricetta non leggibile (" + file.getFileName() + "): " + msg));
        return new Loaded(json, recipe);
    }

    static void deleteTree(Path dir) throws IOException {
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
    static void ensurePackMeta(MinecraftServer server) throws IOException {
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
    static void reload(MinecraftServer server) {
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
