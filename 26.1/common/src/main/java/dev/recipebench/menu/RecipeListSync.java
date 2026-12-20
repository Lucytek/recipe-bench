package dev.recipebench.menu;

import dev.recipebench.network.BenchNet;
import dev.recipebench.platform.Platform;
import dev.recipebench.recipe.RecipeStore;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.List;

/** Manda l'elenco delle ricette salvate ai giocatori che hanno un banco aperto. */
final class RecipeListSync {
    private RecipeListSync() {
    }

    /** Dopo un salvataggio o un'eliminazione aggiorna tutti i giocatori che hanno un banco aperto. */
    static void broadcast(MinecraftServer server) {
        if (server == null) {
            return;
        }
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p.containerMenu instanceof RecipeBenchMenu menu) {
                menu.refreshEntries();
                send(server, menu.player);
            }
        }
    }

    /** Manda al giocatore l'elenco di tutte le ricette salvate, per la lista accanto al banco. */
    static void send(MinecraftServer server, Player player) {
        if (server == null || !(player instanceof ServerPlayer sp)) {
            return;
        }
        List<BenchNet.Entry> list = new ArrayList<>();
        for (RecipeStore.Kind kind : RecipeStore.Kind.values()) {
            for (String name : RecipeStore.list(server, kind)) {
                list.add(new BenchNet.Entry(kind.ordinal(), name, RecipeStore.icon(server, kind, name)));
            }
        }
        Platform.INSTANCE.sendToPlayer(sp, new BenchNet.ListPayload(list));
    }
}
