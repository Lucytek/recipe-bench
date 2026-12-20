package dev.recipebench.menu;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;

import java.util.Comparator;
import java.util.List;
import javax.annotation.Nullable;

/** Il gruppo di oggetti (tag) scelto per un ingrediente, ricordato nei dati dell'oggetto fantasma. */
public final class GhostTags {
    /** Chiave nei dati dell'oggetto fantasma che indica "accetta tutto il gruppo (tag)". */
    public static final String TAG_KEY = "recipebench:tag";

    private GhostTags() {
    }

    /** Il gruppo scelto per questo oggetto fantasma, o null se vale solo l'oggetto esatto. */
    @Nullable
    public static ResourceLocation getTag(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        if (tag == null) {
            return null;
        }
        return tag.contains(TAG_KEY) ? ResourceLocation.tryParse(tag.getString(TAG_KEY)) : null;
    }

    public static ItemStack withTag(ItemStack stack, @Nullable ResourceLocation id) {
        ItemStack copy = stack.copy();
        CompoundTag tag = copy.getTag() == null ? new CompoundTag() : copy.getTag().copy();
        if (id == null) {
            tag.remove(TAG_KEY);
        } else {
            tag.putString(TAG_KEY, id.toString());
        }
        copy.setTag(tag.isEmpty() ? null : tag);
        return copy;
    }

    /** Tutti i gruppi dell'oggetto: prima quelli comuni tra le mod ("c:"), poi quelli di Minecraft, poi gli altri. */
    public static List<ResourceLocation> tagsOf(ItemStack stack) {
        return stack.getTags().map(TagKey::location)
                .sorted(Comparator.comparingInt((ResourceLocation rl) -> switch (rl.getNamespace()) {
                    case "c" -> 0;
                    case "minecraft" -> 1;
                    default -> 2;
                }).thenComparing(ResourceLocation::toString))
                .toList();
    }

    /** Il gruppo successivo dell'oggetto; dopo l'ultimo si torna all'oggetto esatto. */
    static ItemStack next(ItemStack stack) {
        List<ResourceLocation> tags = tagsOf(stack);
        if (tags.isEmpty()) {
            return stack;
        }
        ResourceLocation current = getTag(stack);
        int next = current == null ? 0 : tags.indexOf(current) + 1;
        return withTag(stack, next < tags.size() ? tags.get(next) : null);
    }
}
