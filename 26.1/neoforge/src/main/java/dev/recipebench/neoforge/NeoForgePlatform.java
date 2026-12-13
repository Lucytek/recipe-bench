package dev.recipebench.neoforge;

import dev.recipebench.platform.Platform;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.crafting.DataComponentIngredient;
import net.neoforged.neoforge.network.PacketDistributor;

public class NeoForgePlatform implements Platform {
    @Override
    public Ingredient componentsIngredient(Item item, DataComponentPatch components) {
        return DataComponentIngredient.of(false, components.split().added(), item);
    }

    @Override
    public void sendToServer(CustomPacketPayload payload) {
        ClientPacketDistributor.sendToServer(payload);
    }

    @Override
    public void sendToPlayer(ServerPlayer player, CustomPacketPayload payload) {
        PacketDistributor.sendToPlayer(player, payload);
    }
}
