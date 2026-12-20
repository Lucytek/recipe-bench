package dev.recipebench.menu;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.List;

/** Il gruppo di oggetti (tag) scelto per un ingrediente, ricordato nei dati dell'oggetto fantasma. */
public final class GhostTags {
    /** Chiave nei dati dell'oggetto fantasma che indica "accetta tutto il gruppo (tag)". */
    public static final String TAG_KEY = "recipebench:tag";

    private GhostTags() {
    }

    /** Il gruppo scelto per questo oggetto fantasma, o null se vale solo l'oggetto esatto. */
    @Nullable
    public static ResourceLocation getTag(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) {
            return null;
        }
        CompoundTag tag = data.copyTag();
        return tag.contains(TAG_KEY) ? ResourceLocation.tryParse(tag.getString(TAG_KEY)) : null;
    }

    public static ItemStack withTag(ItemStack stack, @Nullable ResourceLocation id) {
        ItemStack copy = stack.copy();
        CompoundTag tag = copy.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (id == null) {
            tag.remove(TAG_KEY);
        } else {
            tag.putString(TAG_KEY, id.toString());
        }
        if (tag.isEmpty()) {
            copy.remove(DataComponents.CUSTOM_DATA);
        } else {
            copy.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        }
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
