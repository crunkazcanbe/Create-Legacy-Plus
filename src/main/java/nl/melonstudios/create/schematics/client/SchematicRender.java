package nl.melonstudios.create.schematics.client;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockRendererDispatcher;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GLAllocation;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldVertexBufferUploader;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.init.Biomes;
import net.minecraft.init.Blocks;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.Mirror;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.WorldType;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.client.ForgeHooksClient;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.schematics.Schematic;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Client drawing for the schematic tools: Create's AABBOutline (blue lines + checkered faces, one face highlighted),
 * Create's SchematicRenderer (the hologram, compiled once into a display list and drawn see-through) and
 * RaycastHelper.rayTraceUntil (MIT, simibubi/Create). Checker texture = our own textures/special/checkered.png.
 */
@SideOnly(Side.CLIENT)
public final class SchematicRender {
    public static final int BLUE = 0x6886c5;
    private static final ResourceLocation CHECKERED = new ResourceLocation("create", "textures/special/checkered.png");

    private SchematicRender() { }

    public static Vec3d camera(float pt) {
        net.minecraft.entity.Entity e = Minecraft.getMinecraft().getRenderViewEntity();
        if (e == null) return Vec3d.ZERO;
        return new Vec3d(e.lastTickPosX + (e.posX - e.lastTickPosX) * pt, e.lastTickPosY + (e.posY - e.lastTickPosY) * pt,
                e.lastTickPosZ + (e.posZ - e.lastTickPosZ) * pt);
    }

    // ---------------- outline ----------------

    /** Create's AABBOutline: lines in colour, faces checkered; highlight = brighter checker on one face */
    public static void outline(AxisAlignedBB bb, int color, boolean faces, @Nullable EnumFacing highlight, boolean highlightStrong) {
        float r = (color >> 16 & 255) / 255F, g = (color >> 8 & 255) / 255F, b = (color & 255) / 255F;
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        GlStateManager.disableLighting();
        GlStateManager.disableCull();
        GlStateManager.depthMask(false);
        if (faces || highlight != null) {
            Minecraft.getMinecraft().getTextureManager().bindTexture(CHECKERED);
            GlStateManager.enableTexture2D();
            Tessellator t = Tessellator.getInstance();
            BufferBuilder buf = t.getBuffer();
            buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
            for (EnumFacing f : EnumFacing.VALUES) {
                boolean hl = f == highlight;
                if (!faces && !hl) continue;
                float a = hl ? (highlightStrong ? .75F : .5F) : .25F;
                face(buf, bb, f, r, g, b, a);
            }
            t.draw();
        }
        GlStateManager.disableTexture2D();
        GlStateManager.glLineWidth(2F);
        RenderGlobal.drawSelectionBoundingBox(bb, r, g, b, 1F);
        GlStateManager.enableTexture2D();
        GlStateManager.depthMask(true);
        GlStateManager.enableCull();
        GlStateManager.disableBlend();
    }

    private static void face(BufferBuilder buf, AxisAlignedBB bb, EnumFacing f, float r, float g, float b, float a) {
        double x0 = bb.minX, y0 = bb.minY, z0 = bb.minZ, x1 = bb.maxX, y1 = bb.maxY, z1 = bb.maxZ;
        double[][] v;
        switch (f) {
            case DOWN: v = new double[][]{{x0, y0, z0}, {x1, y0, z0}, {x1, y0, z1}, {x0, y0, z1}}; break;
            case UP: v = new double[][]{{x0, y1, z0}, {x0, y1, z1}, {x1, y1, z1}, {x1, y1, z0}}; break;
            case NORTH: v = new double[][]{{x0, y0, z0}, {x0, y1, z0}, {x1, y1, z0}, {x1, y0, z0}}; break;
            case SOUTH: v = new double[][]{{x0, y0, z1}, {x1, y0, z1}, {x1, y1, z1}, {x0, y1, z1}}; break;
            case WEST: v = new double[][]{{x0, y0, z0}, {x0, y0, z1}, {x0, y1, z1}, {x0, y1, z0}}; break;
            default: v = new double[][]{{x1, y0, z0}, {x1, y1, z0}, {x1, y1, z1}, {x1, y0, z1}}; break;
        }
        for (double[] p : v) {
            // checker tiles once per block along the face (texture repeats)
            double u = f.getAxis() == EnumFacing.Axis.X ? p[2] : p[0];
            double w = f.getAxis() == EnumFacing.Axis.Y ? p[2] : p[1];
            buf.pos(p[0], p[1], p[2]).tex(u, w).color(r, g, b, a).endVertex();
        }
    }

    public static void line(Vec3d a, Vec3d b, int color) {
        GlStateManager.disableTexture2D();
        GlStateManager.glLineWidth(2F);
        Tessellator t = Tessellator.getInstance();
        BufferBuilder buf = t.getBuffer();
        buf.begin(GL11.GL_LINES, DefaultVertexFormats.POSITION_COLOR);
        float r = (color >> 16 & 255) / 255F, g = (color >> 8 & 255) / 255F, bl = (color & 255) / 255F;
        buf.pos(a.x, a.y, a.z).color(r, g, bl, 1F).endVertex();
        buf.pos(b.x, b.y, b.z).color(r, g, bl, 1F).endVertex();
        t.draw();
        GlStateManager.enableTexture2D();
    }

    // ---------------- raycast ----------------

    public static final class Trace {
        public final BlockPos pos;
        public final EnumFacing facing;
        Trace(BlockPos pos, EnumFacing facing) { this.pos = pos; this.facing = facing; }
    }

    /** Create's RaycastHelper.rayTraceUntil: walk the blocks on the line until one passes; facing = side the ray entered */
    @Nullable
    public static Trace rayTraceUntil(Vec3d start, Vec3d end, Predicate<BlockPos> until) {
        int x = MathHelper.floor(start.x), y = MathHelper.floor(start.y), z = MathHelper.floor(start.z);
        Vec3d d = end.subtract(start);
        double len = d.lengthVector();
        if (len < 1e-6) return null;
        int sx = d.x > 0 ? 1 : d.x < 0 ? -1 : 0, sy = d.y > 0 ? 1 : d.y < 0 ? -1 : 0, sz = d.z > 0 ? 1 : d.z < 0 ? -1 : 0;
        double tdx = sx == 0 ? Double.MAX_VALUE : Math.abs(1 / d.x), tdy = sy == 0 ? Double.MAX_VALUE : Math.abs(1 / d.y), tdz = sz == 0 ? Double.MAX_VALUE : Math.abs(1 / d.z);
        double tmx = sx == 0 ? Double.MAX_VALUE : (sx > 0 ? (x + 1 - start.x) : (start.x - x)) * tdx;
        double tmy = sy == 0 ? Double.MAX_VALUE : (sy > 0 ? (y + 1 - start.y) : (start.y - y)) * tdy;
        double tmz = sz == 0 ? Double.MAX_VALUE : (sz > 0 ? (z + 1 - start.z) : (start.z - z)) * tdz;
        EnumFacing face = EnumFacing.UP;
        for (int i = 0; i < 1024; i++) {
            if (until.test(new BlockPos(x, y, z))) return new Trace(new BlockPos(x, y, z), face);
            if (tmx < tmy && tmx < tmz) {
                if (tmx > 1) return null;
                x += sx; tmx += tdx; face = sx > 0 ? EnumFacing.WEST : EnumFacing.EAST;
            } else if (tmy < tmz) {
                if (tmy > 1) return null;
                y += sy; tmy += tdy; face = sy > 0 ? EnumFacing.DOWN : EnumFacing.UP;
            } else {
                if (tmz > 1) return null;
                z += sz; tmz += tdz; face = sz > 0 ? EnumFacing.NORTH : EnumFacing.SOUTH;
            }
        }
        return null;
    }

    public static Vec3d center(BlockPos p) { return new Vec3d(p.getX() + .5, p.getY() + .5, p.getZ() + .5); }

    // ---------------- hologram ----------------

    /** a read-only block view of a schematic for the block renderer (Create's SchematicLevel) */
    static final class SchematicWorld implements IBlockAccess {
        final Map<BlockPos, IBlockState> blocks = new HashMap<>();

        @Nullable @Override public TileEntity getTileEntity(BlockPos pos) { return null; }
        @Override public int getCombinedLight(BlockPos pos, int lightValue) { return 15 << 20 | 15 << 4; }
        @Override public IBlockState getBlockState(BlockPos pos) { IBlockState s = blocks.get(pos); return s == null ? Blocks.AIR.getDefaultState() : s; }
        @Override public boolean isAirBlock(BlockPos pos) { return getBlockState(pos).getBlock().isAir(getBlockState(pos), this, pos); }
        @Override public Biome getBiome(BlockPos pos) { return Biomes.PLAINS; }
        @Override public int getStrongPower(BlockPos pos, EnumFacing direction) { return 0; }
        @Override public WorldType getWorldType() { return WorldType.DEFAULT; }
        @Override public boolean isSideSolid(BlockPos pos, EnumFacing side, boolean _default) { return getBlockState(pos).isSideSolid(this, pos, side); }
    }

    /** Create's SchematicRenderer: one display list per mirror variant (Create keeps 3 SchematicLevels for the same reason) */
    public static final class Hologram {
        private final int list;
        private boolean empty = true;

        public Hologram(Schematic s, Mirror mirror) {
            list = GLAllocation.generateDisplayLists(1);
            SchematicWorld w = new SchematicWorld();
            int sx = s.size.getX(), sz = s.size.getZ();
            for (Schematic.Entry e : s.blocks) {
                BlockPos p = e.pos;
                if (mirror == Mirror.FRONT_BACK) p = new BlockPos(sx - 1 - p.getX(), p.getY(), p.getZ());
                if (mirror == Mirror.LEFT_RIGHT) p = new BlockPos(p.getX(), p.getY(), sz - 1 - p.getZ());
                w.blocks.put(p, e.state.withMirror(mirror));
            }
            BlockRendererDispatcher brd = Minecraft.getMinecraft().getBlockRendererDispatcher();
            BufferBuilder buf = new BufferBuilder(1 << 18);
            buf.begin(GL11.GL_QUADS, DefaultVertexFormats.BLOCK);
            for (BlockRenderLayer layer : BlockRenderLayer.values()) {
                ForgeHooksClient.setRenderLayer(layer);
                for (Map.Entry<BlockPos, IBlockState> e : w.blocks.entrySet()) {
                    IBlockState st = e.getValue();
                    if (st.getBlock() == Blocks.AIR || !st.getBlock().canRenderInLayer(st, layer)) continue;
                    try {
                        empty &= !brd.renderBlock(st, e.getKey(), w, buf);
                    } catch (Exception ignored) { }
                }
            }
            ForgeHooksClient.setRenderLayer(null);
            buf.finishDrawing();
            GlStateManager.glNewList(list, GL11.GL_COMPILE);
            new WorldVertexBufferUploader().draw(buf);
            GlStateManager.glEndList();
        }

        /** drawn see-through with a constant alpha so the blocks keep their own textures */
        public void render(float alpha) {
            if (empty) return;
            Minecraft mc = Minecraft.getMinecraft();
            mc.getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
            mc.entityRenderer.enableLightmap();
            GlStateManager.enableBlend();
            GL14.glBlendColor(1F, 1F, 1F, alpha);
            GlStateManager.blendFunc(0x8003, 0x8004);   // GL_CONSTANT_ALPHA, GL_ONE_MINUS_CONSTANT_ALPHA
            GlStateManager.enableAlpha();
            GlStateManager.alphaFunc(GL11.GL_GREATER, .1F);
            GlStateManager.enableDepth();
            GlStateManager.shadeModel(GL11.GL_SMOOTH);
            GlStateManager.callList(list);
            GlStateManager.shadeModel(GL11.GL_FLAT);
            GL14.glBlendColor(0F, 0F, 0F, 0F);
            GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GlStateManager.disableBlend();
            mc.entityRenderer.disableLightmap();
        }

        public void delete() { GLAllocation.deleteDisplayLists(list); }
    }
}
