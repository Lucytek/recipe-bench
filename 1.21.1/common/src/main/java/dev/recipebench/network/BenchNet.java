package dev.recipebench.network;

import dev.recipebench.RecipeBench;
import dev.recipebench.menu.RecipeBenchMenu;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * I due messaggi di rete della mod:
 * - dal client al server: "salva con questo nome" e "apri questa ricetta della lista";
 * - dal server al client: l'elenco di tutte le ricette salvate, per la lista a sinistra.
 */
public final class BenchNet {
    public static final int ACTION_SAVE = 0, ACTION_SELECT = 1;
    public static final int NAME_MAX = 40;

    /** Elenco ricevuto dal server (usato solo dal client). */
    public static volatile List<Entry> clientEntries = List.of();

    private BenchNet() {
    }

    public record ActionPayload(int action, int kind, String name) implements CustomPacketPayload {
        public static final Type<ActionPayload> TYPE = new Type<>(RecipeBench.id("action"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ActionPayload> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, ActionPayload::action,
                ByteBufCodecs.VAR_INT, ActionPayload::kind,
                ByteBufCodecs.stringUtf8(256), ActionPayload::name,
                ActionPayload::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record Entry(int kind, String name, ItemStack icon) {
        static final StreamCodec<RegistryFriendlyByteBuf, Entry> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Entry::kind,
                ByteBufCodecs.STRING_UTF8, Entry::name,
                ItemStack.OPTIONAL_STREAM_CODEC, Entry::icon,
                Entry::new);
    }

    public record ListPayload(List<Entry> entries) implements CustomPacketPayload {
        public static final Type<ListPayload> TYPE = new Type<>(RecipeBench.id("list"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ListPayload> CODEC =
                Entry.CODEC.apply(ByteBufCodecs.list()).map(ListPayload::new, ListPayload::entries);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * Oggetto preso dal pannello del creativo: finisce "in mano" (place=false) oppure direttamente
     * nella prima casella libera del banco (place=true, con Shift). Un oggetto vuoto svuota la mano.
     */
    public record PickPayload(ItemStack stack, boolean place) implements CustomPacketPayload {
        public static final Type<PickPayload> TYPE = new Type<>(RecipeBench.id("pick"));
        public static final StreamCodec<RegistryFriendlyByteBuf, PickPayload> CODEC = StreamCodec.composite(
                ItemStack.OPTIONAL_STREAM_CODEC, PickPayload::stack,
                ByteBufCodecs.BOOL, PickPayload::place,
                PickPayload::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Lato server: solo in creativa (come il vero inventario del creativo) e solo con il banco aperto. */
    public static void handlePick(PickPayload payload, Player player) {
        if (!(player.containerMenu instanceof RecipeBenchMenu menu) || !RecipeBenchMenu.canUse(player) || !player.isCreative()) {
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
        if (!(player.containerMenu instanceof RecipeBenchMenu menu) || !RecipeBenchMenu.canUse(player)) {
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
