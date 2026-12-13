package dev.recipebench.network;

import dev.recipebench.RecipeBench;
import dev.recipebench.menu.RecipeBenchMenu;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * I messaggi di rete della mod:
 * - dal client al server: "salva con questo nome", "apri questa ricetta della lista" e "oggetto preso dal pannello";
 * - dal server al client: l'elenco di tutte le ricette salvate, per la lista a destra.
 */
public final class BenchNet {
    public static final int ACTION_SAVE = 0, ACTION_SELECT = 1;
    public static final int NAME_MAX = 40;

    public static final ResourceLocation ACTION_ID = RecipeBench.id("action");
    public static final ResourceLocation LIST_ID = RecipeBench.id("list");
    public static final ResourceLocation PICK_ID = RecipeBench.id("pick");

    /** Elenco ricevuto dal server (usato solo dal client). */
    public static volatile List<Entry> clientEntries = List.of();

    private BenchNet() {
    }

    /** Un messaggio della mod: ha un canale (id) e sa scriversi in un buffer. */
    public interface Payload {
        ResourceLocation id();

        void write(FriendlyByteBuf buf);
    }

    public record ActionPayload(int action, int kind, String name) implements Payload {
        public static ActionPayload read(FriendlyByteBuf buf) {
            return new ActionPayload(buf.readVarInt(), buf.readVarInt(), buf.readUtf(256));
        }

        @Override
        public void write(FriendlyByteBuf buf) {
            buf.writeVarInt(action);
            buf.writeVarInt(kind);
            buf.writeUtf(name, 256);
        }

        @Override
        public ResourceLocation id() {
            return ACTION_ID;
        }
    }

    public record Entry(int kind, String name, ItemStack icon) {
        static Entry read(FriendlyByteBuf buf) {
            return new Entry(buf.readVarInt(), buf.readUtf(), buf.readItem());
        }

        void write(FriendlyByteBuf buf) {
            buf.writeVarInt(kind);
            buf.writeUtf(name);
            buf.writeItem(icon);
        }
    }

    public record ListPayload(List<Entry> entries) implements Payload {
        public static ListPayload read(FriendlyByteBuf buf) {
            int n = buf.readVarInt();
            List<Entry> list = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                list.add(Entry.read(buf));
            }
            return new ListPayload(list);
        }

        @Override
        public void write(FriendlyByteBuf buf) {
            buf.writeVarInt(entries.size());
            for (Entry e : entries) {
                e.write(buf);
            }
        }

        @Override
        public ResourceLocation id() {
            return LIST_ID;
        }
    }

    /**
     * Oggetto preso dal pannello del creativo: finisce "in mano" (place=false) oppure direttamente
     * nella prima casella libera del banco (place=true, con Shift). Un oggetto vuoto svuota la mano.
     */
    public record PickPayload(ItemStack stack, boolean place) implements Payload {
        public static PickPayload read(FriendlyByteBuf buf) {
            return new PickPayload(buf.readItem(), buf.readBoolean());
        }

        @Override
        public void write(FriendlyByteBuf buf) {
            buf.writeItem(stack);
            buf.writeBoolean(place);
        }

        @Override
        public ResourceLocation id() {
            return PICK_ID;
        }
    }

    /** Lato server: solo in creativa (come il vero inventario del creativo) e solo con il banco aperto. */
    public static void handlePick(PickPayload payload, Player player) {
        if (player == null || !(player.containerMenu instanceof RecipeBenchMenu menu) || !RecipeBenchMenu.canUse(player) || !player.isCreative()) {
            return;
        }
        ItemStack stack = payload.stack().isEmpty() ? ItemStack.EMPTY : payload.stack().copyWithCount(1);
        if (payload.place()) {
            menu.copyToFirstFree(stack);
        } else {
            menu.setCarried(stack);
        }
    }

    /** Lato server: esegue il comando se il giocatore ha il banco aperto ed e' operatore. */
    public static void handleAction(ActionPayload payload, Player player) {
        if (player == null || !(player.containerMenu instanceof RecipeBenchMenu menu) || !RecipeBenchMenu.canUse(player)) {
            return;
        }
        String name = payload.name().length() > NAME_MAX ? payload.name().substring(0, NAME_MAX) : payload.name();
        switch (payload.action()) {
            case ACTION_SAVE -> menu.saveNamed(player, name);
            case ACTION_SELECT -> menu.select(player, payload.kind(), name);
            default -> {
            }
        }
    }

    /** Lato client: arriva l'elenco aggiornato. */
    public static void handleList(ListPayload payload) {
        clientEntries = List.copyOf(payload.entries());
    }
}
