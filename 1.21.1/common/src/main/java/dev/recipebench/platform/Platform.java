package dev.recipebench.platform;

import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.Ingredient;

import java.util.ServiceLoader;

/**
 * Le poche cose che Fabric e NeoForge fanno in modo diverso.
 */
public interface Platform {
    Platform INSTANCE = ServiceLoader.load(Platform.class, Platform.class.getClassLoader())
            .findFirst()
            .orElseThrow(() -> new IllegalStateException("Recipe Bench: nessuna implementazione di Platform trovata"));

    /**
     * Ingrediente che accetta solo l'oggetto con questi dati (es. boccetta d'acqua invece di una pozione qualsiasi).
     */
    Ingredient componentsIngredient(Item item, DataComponentPatch components);

    /** Invia un messaggio dal client al server (da chiamare solo sul client). */
    void sendToServer(CustomPacketPayload payload);

    /** Invia un messaggio dal server a un giocatore. */
    void sendToPlayer(ServerPlayer player, CustomPacketPayload payload);
}
