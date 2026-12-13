package dev.recipebench.neoforge;

import dev.recipebench.platform.Platform;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.common.crafting.DataComponentIngredient;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Map;
import java.util.Optional;

public class NeoForgePlatform implements Platform {
    @Override
    public Ingredient componentsIngredient(Item item, DataComponentPatch components) {
        DataComponentMap.Builder builder = DataComponentMap.builder();
        for (Map.Entry<DataComponentType<?>, Optional<?>> e : components.entrySet()) {
            e.getValue().ifPresent(value -> put(builder, e.getKey(), value));
        }
        return DataComponentIngredient.of(false, builder.build(), item);
    }

    @SuppressWarnings("unchecked")
    private static <T> void put(DataComponentMap.Builder builder, DataComponentType<T> type, Object value) {
        builder.set(type, (T) value);
    }

    @Override
    public void sendToServer(CustomPacketPayload payload) {
        PacketDistributor.sendToServer(payload);
    }

    @Override
    public void sendToPlayer(ServerPlayer player, CustomPacketPayload payload) {
        PacketDistributor.sendToPlayer(player, payload);
    }
}
