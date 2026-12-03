package nl.melonstudios.create.tesr;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.util.EnumFacing;
import nl.melonstudios.create.block.redstone.BlockLectern;
import nl.melonstudios.create.tileentity.redstone.TileEntityLecternController;

/** Create's LecternControllerRenderer (MIT): the controller lying on the slanted lectern top */
public class TESRLecternController extends TileEntitySpecialRenderer<TileEntityLecternController> {
    @Override
    public void render(TileEntityLecternController te, double x, double y, double z, float partialTicks, int destroyStage, float alpha) {
        if (!te.hasController()) return;
        IBlockState state = te.getWorld().getBlockState(te.getPos());
        EnumFacing facing = state.getBlock() instanceof BlockLectern ? state.getValue(BlockLectern.FACING) : EnumFacing.NORTH;
        GlStateManager.pushMatrix();
        GlStateManager.translate(x + .5, y + 11 / 16D, z + .5);   // the board's tilt origin (model: [8, 11, 8])
        GlStateManager.rotate(-facingAngle(facing), 0, 1, 0);   // model is made facing north, like the blockstate
        GlStateManager.rotate(-22.5F, 1, 0, 0);                  // the board's tilt (low edge toward the reader)
        GlStateManager.translate(0, 3.5 / 16D + .5, 0);          // onto the board surface; item models are centred
        RenderHelper.enableStandardItemLighting();
        nl.melonstudios.create.event.LinkedControllerClient.lecternMask = te.pressed();   // in use: lit + held buttons pressed in
        try {
            Minecraft.getMinecraft().getRenderItem().renderItem(te.getController(), ItemCameraTransforms.TransformType.NONE);
        } finally {
            nl.melonstudios.create.event.LinkedControllerClient.lecternMask = -1;
        }
        RenderHelper.disableStandardItemLighting();
        GlStateManager.popMatrix();
    }

    private static float facingAngle(EnumFacing f) {
        switch (f) {
            case EAST: return 90;
            case SOUTH: return 180;
            case WEST: return 270;
            default: return 0;
        }
    }
}
