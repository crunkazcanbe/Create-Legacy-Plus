package nl.melonstudios.create.schematics.client;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockRendererDispatcher;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.init.BlockInit;
import nl.melonstudios.create.schematics.BlockSchematicannon;
import nl.melonstudios.create.schematics.LaunchedItem;
import nl.melonstudios.create.schematics.TileEntitySchematicannon;

import java.util.Random;

/**
 * Create's SchematicannonRenderer (MIT, simibubi/Create): the connector turns toward the target, the barrel pitches up
 * and kicks back on each shot, launched blocks fly along Create's bezier arc spinning at 30% size, with a cloud puff.
 */
@SideOnly(Side.CLIENT)
public class TESRSchematicannon extends TileEntitySpecialRenderer<TileEntitySchematicannon> {
    private static final Random RANDOM = new Random();

    /** ClientProxy.registerTESR puts us in the map directly, so wire the dispatcher ourselves (like TESRBase) */
    public TESRSchematicannon() { this.rendererDispatcher = net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher.instance; }

    @Override
    public void render(TileEntitySchematicannon te, double x, double y, double z, float pt, int destroyStage, float alpha) {
        BlockPos pos = te.getPos();
        bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
        if (!te.flyingBlocks.isEmpty()) renderLaunchedBlocks(te, x, y, z, pt);

        double[] angles = getCannonAngles(te, pos, pt);
        double yaw = angles[0], pitch = angles[1], recoil = getRecoil(te, pt);
        BlockRendererDispatcher brd = Minecraft.getMinecraft().getBlockRendererDispatcher();
        IBlockState base = BlockInit.SCHEMATICANNON.getDefaultState();
        float light = te.getWorld().getLightBrightness(pos.up());

        RenderHelper.disableStandardItemLighting();
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, z);
        GlStateManager.pushMatrix();
        GlStateManager.translate(.5, 0, .5);
        GlStateManager.rotate((float) (yaw + 90), 0, 1, 0);
        GlStateManager.translate(-.5, 0, -.5);
        draw(brd, base.withProperty(BlockSchematicannon.PART, BlockSchematicannon.Part.CONNECTOR), light);
        GlStateManager.popMatrix();

        GlStateManager.translate(.5, 15 / 16D, .5);
        GlStateManager.rotate((float) (yaw + 90), 0, 1, 0);
        GlStateManager.rotate((float) pitch, 0, 0, 1);
        GlStateManager.translate(-.5, -15 / 16D, -.5);
        GlStateManager.translate(0, -recoil / 100, 0);
        draw(brd, base.withProperty(BlockSchematicannon.PART, BlockSchematicannon.Part.PIPE), light);
        GlStateManager.popMatrix();
        RenderHelper.enableStandardItemLighting();
    }

    private static void draw(BlockRendererDispatcher brd, IBlockState s, float light) {
        brd.getBlockModelRenderer().renderModelBrightnessColor(s, brd.getModelForState(s), Math.max(.3F, light), 1, 1, 1);
    }

    /** Create's getCannonAngles: yaw toward the target, pitch from horizontal distance and height */
    public static double[] getCannonAngles(TileEntitySchematicannon te, BlockPos pos, float pt) {
        BlockPos target = te.target;
        if (target == null) return new double[]{te.defaultYaw, 40};
        Vec3d diff = new Vec3d(target.subtract(pos));
        if (te.previousTarget != null) {
            Vec3d prev = new Vec3d(te.previousTarget);
            diff = prev.add(new Vec3d(target).subtract(prev).scale(pt)).subtract(new Vec3d(pos));
        }
        double yaw = MathHelper.atan2(diff.x, diff.z) / Math.PI * 180;
        float distance = MathHelper.sqrt(diff.x * diff.x + diff.z * diff.z);
        double yOffset = distance * 2F;
        double pitch = MathHelper.atan2(distance, diff.y * 3 + yOffset) / Math.PI * 180 + 10;
        return new double[]{yaw, pitch};
    }

    public static double getRecoil(TileEntitySchematicannon te, float pt) {
        double recoil = 0;
        for (LaunchedItem l : te.flyingBlocks) {
            if (l.ticksRemaining == 0) continue;
            if (l.ticksRemaining + 1 - pt > l.totalTicks - 10) recoil = Math.max(recoil, l.ticksRemaining + 1 - pt - l.totalTicks + 10);
        }
        return recoil;
    }

    private void renderLaunchedBlocks(TileEntitySchematicannon te, double x, double y, double z, float pt) {
        BlockRendererDispatcher brd = Minecraft.getMinecraft().getBlockRendererDispatcher();
        for (LaunchedItem l : te.flyingBlocks) {
            if (l.ticksRemaining == 0) continue;
            Vec3d start = new Vec3d(te.getPos().up()).addVector(.5, .5, .5);
            Vec3d target = new Vec3d(l.target).addVector(.5, .5, .5);
            Vec3d distance = target.subtract(start);
            double yDifference = target.y - start.y;
            double throwHeight = Math.sqrt(distance.lengthSquared()) * .6F + yDifference;
            Vec3d cannonOffset = distance.addVector(0, throwHeight, 0).normalize().scale(2);
            start = start.add(cannonOffset);
            yDifference = target.y - start.y;

            float progress = ((float) l.totalTicks - (l.ticksRemaining + 1 - pt)) / l.totalTicks;
            Vec3d xz = target.subtract(start).scale(progress);
            float t = progress;
            double yOffset = 2 * (1 - t) * t * throwHeight + t * t * yDifference;
            Vec3d loc = new Vec3d(xz.x, 0, xz.z).addVector(.5, yOffset + 1.5, .5).add(cannonOffset);

            GlStateManager.pushMatrix();
            GlStateManager.translate(x + loc.x, y + loc.y, z + loc.z);
            GlStateManager.translate(.125F, .125F, .125F);
            GlStateManager.rotate(360 * t, 0, 1, 0);
            GlStateManager.rotate(360 * t, 1, 0, 0);
            GlStateManager.translate(-.125F, -.125F, -.125F);
            if (l.state.getRenderType() == net.minecraft.util.EnumBlockRenderType.MODEL) {
                GlStateManager.scale(.3F, .3F, .3F);
                bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
                brd.renderBlockBrightness(l.state, 1F);
            } else if (!l.stack.isEmpty()) {
                GlStateManager.scale(.6F, .6F, .6F);
                Minecraft.getMinecraft().getRenderItem().renderItem(l.stack, ItemCameraTransforms.TransformType.GROUND);
            }
            GlStateManager.popMatrix();

            if (l.ticksRemaining == l.totalTicks && te.firstRenderTick) {
                te.firstRenderTick = false;
                Vec3d s = start.subtract(.5, .5, .5);
                for (int i = 0; i < 10; i++) {
                    double sX = cannonOffset.x * .01F, sY = (cannonOffset.y + 1) * .01F, sZ = cannonOffset.z * .01F;
                    double rX = RANDOM.nextFloat() - sX * 40, rY = RANDOM.nextFloat() - sY * 40, rZ = RANDOM.nextFloat() - sZ * 40;
                    te.getWorld().spawnParticle(EnumParticleTypes.CLOUD, s.x + rX, s.y + rY, s.z + rZ, sX, sY, sZ);
                }
            }
        }
    }

    @Override
    public boolean isGlobalRenderer(TileEntitySchematicannon te) { return true; }
}
