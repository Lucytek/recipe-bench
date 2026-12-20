package dev.recipebench.menu;

import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.function.BooleanSupplier;

/** Casella del banco: tiene solo una copia dell'oggetto, che non viene consumato. */
public class GhostSlot extends Slot {
    public final boolean single;
    private final BooleanSupplier active;
    private final BooleanSupplier tagAllowed;
    private final String hint;
    private final String anvilRecipeHint;

    GhostSlot(Container container, int index, int x, int y, boolean single, BooleanSupplier active,
              BooleanSupplier tagAllowed, String hint, String anvilRecipeHint) {
        super(container, index, x, y);
        this.single = single;
        this.active = active;
        this.tagAllowed = tagAllowed;
        this.hint = hint;
        this.anvilRecipeHint = anvilRecipeHint;
    }

    /** Se in questo slot si puo' scegliere un gruppo di oggetti (gli ingredienti si', i risultati no). */
    public boolean tagAllowed() {
        return tagAllowed.getAsBoolean();
    }

    /** Chiave di traduzione del suggerimento mostrato passando sopra lo slot vuoto. */
    public String hintKey(boolean anvilRecipe) {
        return "gui.recipebench.hint." + (anvilRecipe ? anvilRecipeHint : hint);
    }

    @Override
    public boolean mayPlace(ItemStack stack) {
        return false;
    }

    @Override
    public boolean mayPickup(Player player) {
        return false;
    }

    @Override
    public boolean isActive() {
        return active.getAsBoolean();
    }
}
