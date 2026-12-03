package nl.melonstudios.create.bitsnbobs;

import net.minecraft.block.state.IBlockState;

/**
 * Flanged cogwheels mesh with normal cogwheels but never with each other, and a large flanged one never meshes with
 * a large cogwheel. Based on Create: Bits 'n' Bobs by Industrialists of Create (MIT): IFlangedCogWheel +
 * FlangedCogwheelRotationMixin (the rule lives in KineticPropagator here).
 */
public interface IFlangedCog {
    static boolean isFlanged(IBlockState s) { return s.getBlock() instanceof IFlangedCog; }
}
