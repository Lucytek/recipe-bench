package dev.recipebench.recipe;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;

import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.Locale;

/** Nomi delle ricette: da quello scritto dal giocatore al nome del file e viceversa. */
public final class RecipeNames {
    private RecipeNames() {
    }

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

    static String baseName(ItemStack stack) {
        String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        return path.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "_");
    }

    static String uniqueName(Path dir, String base, boolean folder) {
        String name = base;
        int n = 2;
        while (Files.exists(folder ? dir.resolve(name) : dir.resolve(name + ".json"))) {
            name = base + "_" + n++;
        }
        return name;
    }
}
