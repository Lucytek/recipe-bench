package dev.recipebench.recipe;

import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;

/** I due oggetti messi nell'incudine (sinistra e destra), come contenitore per le ricette. */
public class AnvilInput extends SimpleContainer {
    public AnvilInput(ItemStack left, ItemStack right) {
        super(left, right);
    }

    public ItemStack left() {
        return getItem(0);
    }

    public ItemStack right() {
        return getItem(1);
    }
}
