package fr.citizen.carte.mc;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** Présentoir de la librairie de cartes : clic droit pour ouvrir la librairie officielle. */
public class PresentoirBlock extends Block {

    public PresentoirBlock(Properties p) {
        super(p);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide() && player instanceof ServerPlayer sp) Serveur.ouvrirPresentoir(sp, pos);
        return InteractionResult.sidedSuccess(level.isClientSide());
    }
}
