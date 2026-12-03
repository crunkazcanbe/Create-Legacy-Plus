package nl.melonstudios.create.tesr;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.MathHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.BlockCreateBell;
import nl.melonstudios.create.block.BlockRender;
import nl.melonstudios.create.tileentity.TileEntityCreateBell;
import nl.melonstudios.create.util.EntityLauncher;
import nl.melonstudios.create.util.EnumRenderPart;

/** Create's BellRenderer: the bell hangs in its frame and swings like the vanilla bell when rung */
@SideOnly(Side.CLIENT)
public class TESRCreateBell extends TESRBase<TileEntityCreateBell> {
    @Override
    public void render(TileEntityCreateBell te, double x, double y, double z, float pt, int destroyStage, float alpha) {
        IBlockState s = te.getWorld().getBlockState(te.getPos());
        if (!(s.getBlock() instanceof BlockCreateBell)) return;
        EnumFacing facing = s.getValue(BlockCreateBell.FACING);
        BlockCreateBell.Attachment att = s.getValue(BlockCreateBell.ATTACHMENT);
        float swing = 0;
        if (te.ringingTicks >= 0) {
            float t = te.ringingTicks + pt;
            swing = MathHelper.sin(t / (float) Math.PI) / (4 + t / 3) * 57.3F;   // vanilla bell swing, in degrees
        }
        this.bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
        GlStateManager.pushMatrix();
        GlStateManager.translate(x + 0.5, y + 0.5, z + 0.5);
        GlStateManager.rotate(EntityLauncher.horizontalAngle(att == BlockCreateBell.Attachment.CEILING || att == BlockCreateBell.Attachment.FLOOR ? facing : facing.rotateY()), 0, 1, 0);
        if (att == BlockCreateBell.Attachment.CEILING) GlStateManager.translate(0, 0.25, 0);   // hangs a bit higher from the ceiling hook
        GlStateManager.translate(0, 12 / 16F - 0.5, 0);
        GlStateManager.rotate(swing, 1, 0, 0);                                                 // swing about the hanging bar
        GlStateManager.translate(-0.5, -12 / 16F, -0.5);
        IBlockState part = BlockRender.byEnum(((BlockCreateBell) s.getBlock()).haunted ? EnumRenderPart.HAUNTED_BELL : EnumRenderPart.PECULIAR_BELL);
        this.renderBakedModel(1.0F, this.mc.getBlockRendererDispatcher().getModelForState(part), part);
        GlStateManager.popMatrix();
    }
}
