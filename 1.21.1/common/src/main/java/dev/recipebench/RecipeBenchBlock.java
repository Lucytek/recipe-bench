package dev.recipebench;

import com.mojang.serialization.MapCodec;
import dev.recipebench.menu.RecipeBenchMenu;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;

public class RecipeBenchBlock extends HorizontalDirectionalBlock {
    public static final MapCodec<RecipeBenchBlock> CODEC = simpleCodec(RecipeBenchBlock::new);
    private static final Component TITLE = Component.translatable("block.recipebench.recipe_bench");

    public RecipeBenchBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (!RecipeBenchMenu.canUse(player)) {
            player.displayClientMessage(Component.translatable("message.recipebench.no_permission").withStyle(ChatFormatting.RED), true);
            return InteractionResult.CONSUME;
        }
        // un giocatore alla volta: se qualcun altro lo sta usando, si aspetta
        ServerPlayer user = RecipeBenchMenu.userOf(level.getServer(), GlobalPos.of(level.dimension(), pos));
        if (user != null && user != player) {
            player.displayClientMessage(Component.translatable("message.recipebench.in_use", user.getDisplayName())
                    .withStyle(ChatFormatting.RED), true);
            return InteractionResult.CONSUME;
        }
        player.openMenu(new SimpleMenuProvider(
                (id, inventory, p) -> new RecipeBenchMenu(id, inventory, ContainerLevelAccess.create(level, pos)), TITLE));
        return InteractionResult.CONSUME;
    }
}
