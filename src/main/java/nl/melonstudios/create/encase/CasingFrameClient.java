package nl.melonstudios.create.encase;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3i;
import net.minecraft.world.World;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.client.event.TextureStitchEvent;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;

import java.util.List;
import java.util.Map;

/** draws the Casing Frame overlay: an angle-iron frame on open faces, a panel of the material on the others */
@Mod.EventBusSubscriber(modid = "create", value = Side.CLIENT)
public final class CasingFrameClient {
    private CasingFrameClient() { }

    private static TextureAtlasSprite frame;
    private static final float[] SHADE = {0.5F, 1.0F, 0.8F, 0.8F, 0.6F, 0.6F};
    /** how far the casing stands off the block, so it never z-fights a full cube inside */
    private static final double OUT = 0.5 + 1 / 256.0;

    @SubscribeEvent
    public static void stitch(TextureStitchEvent.Pre event) {
        frame = event.getMap().registerSprite(new ResourceLocation("create", "block/encase/casing_frame"));
    }

    @SubscribeEvent
    public static void models(ModelRegistryEvent event) {
        ModelLoader.setCustomModelResourceLocation(CasingFrame.ITEM, 0, new ModelResourceLocation("create:casing_frame", "inventory"));
    }

    @SubscribeEvent
    public static void render(RenderWorldLastEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        World w = mc.world;
        if (CasingFrame.CLIENT.isEmpty() || w == null || frame == null) return;
        double cx = mc.getRenderManager().viewerPosX, cy = mc.getRenderManager().viewerPosY, cz = mc.getRenderManager().viewerPosZ;
        mc.getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
        RenderHelper.disableStandardItemLighting();
        mc.entityRenderer.enableLightmap();
        GlStateManager.disableCull();
        GlStateManager.enableAlpha();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        GlStateManager.color(1, 1, 1, 1);
        BufferBuilder b = Tessellator.getInstance().getBuffer();
        b.begin(7, DefaultVertexFormats.BLOCK);
        b.setTranslation(-cx, -cy, -cz);
        // ponytail: immediate mode, every framed block within 64 blocks each frame; bake into chunk meshes if someone frames thousands
        for (Map.Entry<BlockPos, CasingFrame.Entry> e : CasingFrame.CLIENT.entrySet()) {
            BlockPos pos = e.getKey();
            if (pos.distanceSqToCenter(cx, cy, cz) > 64 * 64 || !w.isBlockLoaded(pos)) continue;
            for (EnumFacing f : EnumFacing.VALUES) {
                int light = w.getCombinedLight(pos.offset(f), 0);
                TextureAtlasSprite sprite = frame;
                int tint = 0xFFFFFF;
                IBlockState m = e.getValue().material;
                if (m != null && e.getValue().panel(f)) {
                    IBakedModel model = mc.getBlockRendererDispatcher().getModelForState(m);
                    List<BakedQuad> quads = model.getQuads(m, f, 0L);
                    sprite = quads.isEmpty() ? model.getParticleTexture() : quads.get(0).getSprite();
                    if (!quads.isEmpty() && quads.get(0).hasTintIndex()) tint = mc.getBlockColors().colorMultiplier(m, w, pos, quads.get(0).getTintIndex());
                }
                face(b, pos, f, sprite, tint, light);
            }
        }
        Tessellator.getInstance().draw();
        b.setTranslation(0, 0, 0);
        GlStateManager.disableBlend();
        GlStateManager.enableCull();
        mc.entityRenderer.disableLightmap();
    }

    private static void face(BufferBuilder b, BlockPos pos, EnumFacing f, TextureAtlasSprite s, int tint, int light) {
        Vec3i n = f.getDirectionVec();
        // u runs along the texture's x, v up the texture: side faces keep the texture upright
        EnumFacing uf = f.getAxis() == EnumFacing.Axis.Y ? EnumFacing.EAST : f.rotateY();
        EnumFacing vf = f.getAxis() == EnumFacing.Axis.Y ? EnumFacing.SOUTH : EnumFacing.UP;
        Vec3i u = uf.getDirectionVec(), v = vf.getDirectionVec();
        float sh = SHADE[f.getIndex()];
        int r = (int) ((tint >> 16 & 255) * sh), g = (int) ((tint >> 8 & 255) * sh), bl = (int) ((tint & 255) * sh);
        int[][] corners = {{-1, -1}, {-1, 1}, {1, 1}, {1, -1}};
        for (int[] c : corners) {
            double x = pos.getX() + 0.5 + (n.getX() + u.getX() * c[0] + v.getX() * c[1]) * OUT;
            double y = pos.getY() + 0.5 + (n.getY() + u.getY() * c[0] + v.getY() * c[1]) * OUT;
            double z = pos.getZ() + 0.5 + (n.getZ() + u.getZ() * c[0] + v.getZ() * c[1]) * OUT;
            b.pos(x, y, z).color(r, g, bl, 255).tex(s.getInterpolatedU(8 - 8 * c[0]), s.getInterpolatedV(8 - 8 * c[1]))
                    .lightmap(light >> 16 & 0xFFFF, light & 0xFFFF).endVertex();
        }
    }
}
