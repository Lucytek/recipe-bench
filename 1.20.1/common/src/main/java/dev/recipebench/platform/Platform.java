package dev.recipebench.platform;

import dev.recipebench.network.BenchNet;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.Ingredient;

import java.util.ServiceLoader;

/**
 * Le poche cose che Fabric e Forge fanno in modo diverso.
 */
public interface Platform {
    Platform INSTANCE = ServiceLoader.load(Platform.class, Platform.class.getClassLoader())
            .findFirst()
            .orElseThrow(() -> new IllegalStateException("Recipe Bench: nessuna implementazione di Platform trovata"));

    /**
     * Ingrediente che accetta solo l'oggetto con questi dati NBT (es. boccetta d'acqua invece di una pozione qualsiasi).
     * Il confronto e' parziale: l'oggetto deve contenere almeno questi dati.
     */
    Ingredient nbtIngredient(Item item, CompoundTag nbt);

    /** Invia un messaggio dal client al server (da chiamare solo sul client). */
    void sendToServer(BenchNet.Payload payload);

    /** Invia un messaggio dal server a un giocatore. */
    void sendToPlayer(ServerPlayer player, BenchNet.Payload payload);
}
