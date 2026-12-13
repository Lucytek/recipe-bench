package dev.recipebench.mixin;

import dev.recipebench.recipe.AnvilLogic;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.ItemCombinerMenu;
import net.minecraft.world.inventory.ItemCombinerMenuSlotDefinition;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AnvilMenu.class)
public abstract class AnvilMenuMixin extends ItemCombinerMenu {
    @Shadow
    @Final
    private DataSlot cost;

    @Shadow
    private int repairItemCountCost;

    @Unique
    private AnvilLogic.Match recipebench$match;

    private AnvilMenuMixin(MenuType<?> type, int id, Inventory inventory, ContainerLevelAccess access,
                           ItemCombinerMenuSlotDefinition slots) {
        super(type, id, inventory, access, slots);
    }

    @Inject(method = "createResult", at = @At("HEAD"), cancellable = true)
    private void recipebench$createResult(CallbackInfo ci) {
        recipebench$match = null;
        AnvilLogic.Match match = AnvilLogic.find(this.player.level(), this.inputSlots.getItem(0), this.inputSlots.getItem(1));
        if (match == null) {
            return;
        }
        recipebench$match = match;
        this.resultSlots.setItem(0, match.output());
        this.cost.set(match.cost());
        this.repairItemCountCost = match.rightUsed();
        // il client non conosce le ricette della mod e calcola il risultato vanilla: si rimanda tutto lo stato
        // (risultato e costo) cosi' il client mostra e permette di prendere il risultato giusto
        this.sendAllDataToRemote();
        ci.cancel();
    }

    @Inject(method = "onTake", at = @At("HEAD"), cancellable = true)
    private void recipebench$onTake(Player player, ItemStack stack, CallbackInfo ci) {
        AnvilLogic.Match match = recipebench$match;
        if (match == null || !match.custom()) {
            return; // le riparazioni usano il consumo normale dell'incudine
        }
        if (!player.hasInfiniteMaterials()) {
            player.giveExperienceLevels(-this.cost.get());
        }
        ItemStack left = this.inputSlots.getItem(0);
        left.shrink(match.leftUsed());
        this.inputSlots.setItem(0, left.isEmpty() ? ItemStack.EMPTY : left);
        ItemStack right = this.inputSlots.getItem(1);
        right.shrink(match.rightUsed());
        this.inputSlots.setItem(1, right.isEmpty() ? ItemStack.EMPTY : right);
        this.cost.set(0);
        this.access.execute((level, pos) -> level.levelEvent(1030, pos, 0));
        ci.cancel();
    }
}
