package nl.melonstudios.create.legacyplus;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GLAllocation;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.Vec3i;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.common.crafting.IShapedRecipe;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.gui.style.CreateGui;
import nl.melonstudios.create.gui.style.ScrollInput;
import nl.melonstudios.create.init.BlockInit;
import nl.melonstudios.create.init.ItemInit;
import nl.melonstudios.create.legacyplus.FactoryPanels.Conn;
import nl.melonstudios.create.legacyplus.FactoryPanels.PPos;
import nl.melonstudios.create.legacyplus.FactoryPanels.Panel;
import nl.melonstudios.create.legacyplus.FactoryPanels.PanelTE;
import nl.melonstudios.create.network.CreateLegacyPacketManager;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import java.io.IOException;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Client half of {@link FactoryPanels}: Create's FactoryPanelRenderer (gauges, bulbs, coloured connection paths with
 * arrows), FactoryPanelConnectionHandler (click a second gauge / link, relocation) and FactoryPanelScreen.
 * Art is ours (tools/gen_legacyplus.py, tools/gen_create_gui.py gen_factory_gauge).
 */
@SideOnly(Side.CLIENT)
@Mod.EventBusSubscriber(value = Side.CLIENT, modid = "create")
public final class FactoryPanelsClient {
    static final ResourceLocation PANEL = new ResourceLocation("create", "textures/block/lp/factory_panel.png");
    static final ResourceLocation LINES = new ResourceLocation("create", "textures/block/lp/factory_panel_connections.png");
    static final ResourceLocation DASHES = new ResourceLocation("create", "textures/block/lp/factory_panel_connections_animated.png");
    static final ResourceLocation GUI = CreateGui.tex("factory_gauge");

    static {
        FactoryPanels.openScreen = (pa, player) -> Minecraft.getMinecraft().displayGuiScreen(new Screen(pa));
    }

    private FactoryPanelsClient() { }

    public static void init() { /* class load runs the static block */ }

    static void send(BlockPos pos, NBTTagCompound tag) { CreateLegacyPacketManager.sendToServer(LPConfig.PACKET.toBlock(pos, tag)); }

    // ------------------------------------------------------------------ renderer
    public static class Renderer extends TileEntitySpecialRenderer<PanelTE> {
        private static final FloatBuffer MAT = GLAllocation.createDirectFloatBuffer(16);

        @Override
        public boolean isGlobalRenderer(PanelTE te) { return true; }

        @Override
        public void render(PanelTE te, double x, double y, double z, float pt, int destroyStage, float alpha) {
            if (te.activePanels() == 0) return;
            EnumFacing n = te.facing(), up = te.upDir();
            Vec3i r = FactoryPanels.right(n, up), u = up.getDirectionVec(), o = n.getDirectionVec();
            GlStateManager.pushMatrix();
            GlStateManager.translate(x, y, z);
            // panel space: (u right, v up, h out of the face), origin at the face's lower-left corner
            double tx = .5 - .5 * (r.getX() + u.getX() + o.getX()), ty = .5 - .5 * (r.getY() + u.getY() + o.getY()), tz = .5 - .5 * (r.getZ() + u.getZ() + o.getZ());
            MAT.clear();
            MAT.put(new float[]{r.getX(), r.getY(), r.getZ(), 0, u.getX(), u.getY(), u.getZ(), 0, o.getX(), o.getY(), o.getZ(), 0, (float) tx, (float) ty, (float) tz, 1});
            MAT.flip();
            GlStateManager.multMatrix(MAT);

            int light = te.getWorld().getCombinedLight(te.getPos().offset(n), 0);
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, light % 65536, light / 65536f);
            GlStateManager.disableLighting();
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
            GlStateManager.enableAlpha();
            GlStateManager.alphaFunc(GL11.GL_GREATER, 0.01F);
            GlStateManager.color(1, 1, 1, 1);

            for (Panel pa : te.panels) {
                if (!pa.active) continue;
                for (Conn c : pa.targetedBy.values()) path(te, pa, c, false, pt);
                for (Conn c : pa.links.values()) path(te, pa, c, true, pt);
            }
            for (Panel pa : te.panels) if (pa.active) plate(te, pa, pt);
            for (Panel pa : te.panels) if (pa.active) contents(te, pa);
            GlStateManager.alphaFunc(GL11.GL_GREATER, 0.1F);
            GlStateManager.disableBlend();
            GlStateManager.enableLighting();
            GlStateManager.popMatrix();
        }

        /** one gauge: dark backing, brass frame, cream face, bulb (Create's panel_with_bulb + bulb partials) */
        private void plate(PanelTE te, Panel pa, float pt) {
            this.bindTexture(PANEL);
            double cu = FactoryPanels.slotU(pa.slot), cv = FactoryPanels.slotV(pa.slot);
            Tessellator t = Tessellator.getInstance();
            BufferBuilder b = t.getBuffer();
            b.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
            float p = 1 / 16F;
            quadUp(b, cu - 4 * p, cv - 4 * p, cu + 4 * p, cv + 4 * p, 0.05 * p, 0, 8, 8, 16, 0xFFFFFF);            // backing
            box(b, cu - 3 * p, cv - 3 * p, cu + 3 * p, cv + 3 * p, 0, 2 * p);                                  // brass sides
            quadUp(b, cu - 3 * p, cv - 3 * p, cu + 3 * p, cv + 3 * p, 1.5 * p, 9, 1, 15, 7, 0xFFFFFF);         // cream face
            quadUp(b, cu - 3 * p, cv - 3 * p, cu + 3 * p, cv + 3 * p, 2 * p, 1, 1, 7, 7, 0xFFFFFF);            // frame
            t.draw();
            if (pa.count == 0) return;
            // bulb in the top-left corner; red when paused by redstone or missing an address
            float glow = pa.prevBulb + (pa.bulb - pa.prevBulb) * pt;
            boolean red = pa.redstonePowered || pa.isMissingAddress();
            int col = glow > 0.125F ? (red ? 12 : 10) : 8;
            double bu = cu - 4 * p, bv = cv + 2 * p;
            if (glow > 0.125F) OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240, 240);
            b.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
            cube(b, bu, bv, bu + 2 * p, bv + 2 * p, p, 3 * p, col, 8, col + 2, 10);
            t.draw();
            if (glow > 0.125F) {                     // additive halo, Create's RenderTypes.additive pass
                float g = (float) Math.max(0, Math.min(1, 1 - 2 * Math.pow(glow - .75F, 2)));
                int c = (int) (200 * g);
                GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
                GlStateManager.depthMask(false);
                b.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
                cube(b, bu - .2 * p, bv - .2 * p, bu + 2.2 * p, bv + 2.2 * p, .8 * p, 3.2 * p, col, 8, col + 2, 10, c << 16 | c << 8 | c);
                t.draw();
                GlStateManager.depthMask(true);
                GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
                int light = te.getWorld().getCombinedLight(te.getPos().offset(te.facing()), 0);
                OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, light % 65536, light / 65536f);
            }
        }

        /** the monitored item and Create's count label ("   12/64", coloured by status, a triangle while promised) */
        private void contents(PanelTE te, Panel pa) {
            if (pa.filter.isEmpty()) return;
            float p = 1 / 16F;
            double cu = FactoryPanels.slotU(pa.slot), cv = FactoryPanels.slotV(pa.slot);
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240, 240);
            GlStateManager.pushMatrix();
            GlStateManager.translate(cu, cv + .6 * p, 2.6 * p);
            // the GUI's item lights are set up in a y-down frame: light the item exactly like an inventory icon
            GlStateManager.pushMatrix();
            GlStateManager.scale(1, -1, 1);
            RenderHelper.enableGUIStandardItemLighting();
            GlStateManager.popMatrix();
            GlStateManager.scale(4.4 * p, 4.4 * p, 1.6 * p);
            GlStateManager.enableNormalize();
            Minecraft.getMinecraft().getRenderItem().renderItem(pa.filter, ItemCameraTransforms.TransformType.GUI);
            RenderHelper.disableStandardItemLighting();
            GlStateManager.disableNormalize();
            GlStateManager.popMatrix();
            GlStateManager.disableLighting();
            GlStateManager.enableBlend();

            String[] parts = countLabel(pa);
            FontRenderer f = this.getFontRenderer();
            int w = 0;
            for (int i = 0; i < parts.length; i += 2) w += f.getStringWidth(parts[i]);
            GlStateManager.pushMatrix();
            GlStateManager.translate(cu, cv - 2.6 * p, 2.7 * p);
            float s = 1 / 88F;
            GlStateManager.scale(s, -s, s);
            GlStateManager.depthMask(false);
            for (int pass = 0; pass < 2; pass++) {           // dark drop shadow, then the coloured text just above it
                int xx = -w / 2;
                for (int i = 0; i < parts.length; i += 2) {
                    int col = Integer.parseInt(parts[i + 1]);
                    f.drawString(parts[i], xx + (pass == 0 ? 1 : 0), -4 + (pass == 0 ? 1 : 0), pass == 0 ? (col & 0xFCFCFC) >> 2 : col);
                    xx += f.getStringWidth(parts[i]);
                }
                GlStateManager.translate(0, 0, -0.5F);
            }
            GlStateManager.depthMask(true);
            GlStateManager.popMatrix();
            GlStateManager.color(1, 1, 1, 1);
        }

        /** Create's getCountLabelForValueBox as (text, colour) pairs */
        static String[] countLabel(Panel pa) {
            if (pa.waiting) return new String[]{"?", "" + 0xF1EFE8};
            int per = pa.upTo ? 1 : Math.max(1, pa.filter.getMaxStackSize());
            String st = pa.upTo ? "" : "▤";
            int in = pa.level / per;
            if (pa.count == 0) return new String[]{in + st, "" + 0xF1EFE8};
            int c = pa.satisfied ? 0xD7FFA8 : pa.promisedSatisfied ? 0xFFCD75 : 0xFFBFA8;
            return new String[]{in + st, "" + c, pa.promised == 0 ? "" : "▴", "" + c, "/", "" + 0xFFFFFF, pa.count + st, "" + 0xF1EFE8};
        }

        /** Create's renderPath: segments from this gauge out to the source, the arrow at the end that points in */
        private void path(PanelTE te, Panel pa, Conn c, boolean link, float pt) {
            World w = te.getWorld();
            EnumFacing n = te.facing(), up = te.upDir();
            int[] a = FactoryPanels.grid(te.getPos(), n, up, pa.slot), bb = FactoryPanels.grid(c.from.pos, n, up, c.from.slot);
            long now = w.getTotalWorldTime();
            if (c.path == null || c.pathBend != c.bend || now - c.pathTime > 40 || now < c.pathTime) {
                c.path = FactoryPanels.path(bb[0] - a[0], bb[1] - a[1], c.bend, (dx, dy) -> blocked(te, pa, dx, dy));
                c.pathBend = c.bend;
                c.pathTime = now;
            }
            List<int[]> path = c.path;
            if (path.isEmpty()) return;

            IBlockState ls = link ? w.getBlockState(c.from.pos) : null;
            boolean display = link && ls.getBlock() instanceof nl.melonstudios.create.block.BlockDisplayLink;
            boolean redstone = link && !display;
            boolean receiver = redstone && FactoryPanels.isReceiver(w, c.from.pos);
            boolean reversed = redstone && !receiver;       // a transmitter: arrow points at the link
            float glow = pa.prevBulb + (pa.bulb - pa.prevBulb) * pt;
            int color;
            float yOff = 0;
            boolean animated = false;
            if (display) color = 0x3C9852;
            else if (redstone) {
                color = reversed ? (pa.count == 0 ? 0x888898 : pa.satisfied ? 0xEF0000 : 0x580101) : (pa.redstonePowered ? 0xEF0000 : 0x580101);
                yOff = .5F;
            } else {
                color = pa.statusColor();
                yOff = 1 + (pa.promisedSatisfied ? 1 : pa.satisfied ? 0 : 2);
                if (!pa.redstonePowered && !pa.waiting && glow > 0 && !pa.satisfied) {
                    float q = 1 - (1 - glow) * (1 - glow);
                    color = mix(color, c.success ? 0xEAF2EC : 0xE5654B, q);
                    if (!pa.promisedSatisfied) yOff += (c.success ? 1 : 2) * q;
                }
                animated = !pa.isMissingAddress() && !pa.waiting && !pa.satisfied && !pa.redstonePowered && pa.count != 0;
            }
            float rr = (color >> 16 & 255) / 255F, gg = (color >> 8 & 255) / 255F, bl = (color & 255) / 255F;
            Tessellator t = Tessellator.getInstance();
            BufferBuilder buf = t.getBuffer();
            float px = 1 / 16F;
            double cu = FactoryPanels.slotU(pa.slot), cv = FactoryPanels.slotV(pa.slot);
            double shift = animated ? (Minecraft.getMinecraft().world.getTotalWorldTime() + pt) * 0.5 / 8.0 : 0;
            int last = path.size() - 1;
            double x0 = cu, y0 = cv;
            for (int i = 0; i <= last; i++) {
                int[] d = path.get(i);
                double x1 = x0 + d[0] * .5, y1 = y0 + d[1] * .5;
                boolean arrow = reversed ? i == last : i == 0;
                double h = (0.1 + (yOff + (d[0] != 0 ? 0 : 0.125F)) / 32.0) * px;
                // segment-local frame: along = from the arrow end outwards
                double ax = reversed ? x1 : x0, ay = reversed ? y1 : y0, bx = reversed ? x0 : x1, by = reversed ? y0 : y1;
                double lx = (bx - ax) * 2, ly = (by - ay) * 2;         // unit direction
                double wx = -ly * 2 * px, wy = lx * 2 * px;            // half width (2 px)
                double ext = (!arrow && i != last && !reversed) || (reversed && i != 0 && !arrow) ? 2 * px : 0;   // close the corners
                if (display || !animated || arrow) {
                    this.bindTexture(LINES);
                    double v0 = display ? 8 : arrow ? 4 : 0;
                    buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
                    seg(buf, ax, ay, bx + lx * ext, by + ly * ext, wx, wy, h, 0, v0 / 16, (8 + ext * 16) / 16, (v0 + 4) / 16, rr, gg, bl);
                    t.draw();
                } else {
                    this.bindTexture(DASHES);
                    double s0 = i * 1.0 + shift;   // dashes flow towards the gauge
                    buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
                    seg(buf, ax, ay, bx + lx * ext, by + ly * ext, wx, wy, h, s0, 0, s0 + 1 + ext * 2, 1, rr, gg, bl);
                    t.draw();
                }
                x0 = x1; y0 = y1;
            }
        }

        private static boolean blocked(PanelTE te, Panel pa, int dx, int dy) {
            EnumFacing n = te.facing(), up = te.upDir();
            Vec3i r = FactoryPanels.right(n, up), u = up.getDirectionVec();
            Vec3d c = FactoryPanels.local(n, up, FactoryPanels.slotU(pa.slot) + dx * .5, FactoryPanels.slotV(pa.slot) + dy * .5, 0.1)
                    .addVector(te.getPos().getX(), te.getPos().getY(), te.getPos().getZ());
            BlockPos p = new BlockPos(c);
            TileEntity o = te.getWorld().getTileEntity(p);
            if (!(o instanceof PanelTE)) return false;
            int slot = ((PanelTE) o).slotAt(c.subtract(p.getX(), p.getY(), p.getZ()));
            return ((PanelTE) o).panels[slot].active;
        }

        static int mix(int a, int b, float t) {
            int r = (int) ((a >> 16 & 255) * (1 - t) + (b >> 16 & 255) * t), g = (int) ((a >> 8 & 255) * (1 - t) + (b >> 8 & 255) * t), bl = (int) ((a & 255) * (1 - t) + (b & 255) * t);
            return r << 16 | g << 8 | bl;
        }

        private static void seg(BufferBuilder b, double ax, double ay, double bx, double by, double wx, double wy, double h,
                                double u0, double v0, double u1, double v1, float r, float g, float bl) {
            b.pos(ax + wx, ay + wy, h).tex(u0, v0).color(r, g, bl, 1F).endVertex();
            b.pos(ax - wx, ay - wy, h).tex(u0, v1).color(r, g, bl, 1F).endVertex();
            b.pos(bx - wx, by - wy, h).tex(u1, v1).color(r, g, bl, 1F).endVertex();
            b.pos(bx + wx, by + wy, h).tex(u1, v0).color(r, g, bl, 1F).endVertex();
        }

        private static void quadUp(BufferBuilder b, double u0, double v0, double u1, double v1, double h, int tu0, int tv0, int tu1, int tv1, int rgb) {
            float r = (rgb >> 16 & 255) / 255F, g = (rgb >> 8 & 255) / 255F, bl = (rgb & 255) / 255F;
            b.pos(u0, v0, h).tex(tu0 / 16.0, tv1 / 16.0).color(r, g, bl, 1F).endVertex();
            b.pos(u1, v0, h).tex(tu1 / 16.0, tv1 / 16.0).color(r, g, bl, 1F).endVertex();
            b.pos(u1, v1, h).tex(tu1 / 16.0, tv0 / 16.0).color(r, g, bl, 1F).endVertex();
            b.pos(u0, v1, h).tex(tu0 / 16.0, tv0 / 16.0).color(r, g, bl, 1F).endVertex();
        }

        /** the plate's four brass sides (brass strip at 8..16, 10..12) */
        private static void box(BufferBuilder b, double u0, double v0, double u1, double v1, double h0, double h1) {
            side(b, u0, v0, u1, v0, h0, h1, 0.8F);
            side(b, u1, v0, u1, v1, h0, h1, 0.7F);
            side(b, u1, v1, u0, v1, h0, h1, 0.9F);
            side(b, u0, v1, u0, v0, h0, h1, 0.7F);
        }

        private static void side(BufferBuilder b, double ua, double va, double ub, double vb, double h0, double h1, float shade) {
            b.pos(ua, va, h0).tex(8 / 16.0, 12 / 16.0).color(shade, shade, shade, 1F).endVertex();
            b.pos(ub, vb, h0).tex(1.0, 12 / 16.0).color(shade, shade, shade, 1F).endVertex();
            b.pos(ub, vb, h1).tex(1.0, 10 / 16.0).color(shade, shade, shade, 1F).endVertex();
            b.pos(ua, va, h1).tex(8 / 16.0, 10 / 16.0).color(shade, shade, shade, 1F).endVertex();
        }

        private static void cube(BufferBuilder b, double u0, double v0, double u1, double v1, double h0, double h1, int tu0, int tv0, int tu1, int tv1) {
            cube(b, u0, v0, u1, v1, h0, h1, tu0, tv0, tu1, tv1, 0xFFFFFF);
        }

        private static void cube(BufferBuilder b, double u0, double v0, double u1, double v1, double h0, double h1, int tu0, int tv0, int tu1, int tv1, int rgb) {
            quadUp(b, u0, v0, u1, v1, h1, tu0, tv0, tu1, tv1, rgb);
            float r = (rgb >> 16 & 255) / 255F, g = (rgb >> 8 & 255) / 255F, bl = (rgb & 255) / 255F;
            double[][] e = {{u0, v0, u1, v0}, {u1, v0, u1, v1}, {u1, v1, u0, v1}, {u0, v1, u0, v0}};
            for (double[] s : e) {
                b.pos(s[0], s[1], h0).tex(tu0 / 16.0, tv1 / 16.0).color(r, g, bl, 1F).endVertex();
                b.pos(s[2], s[3], h0).tex(tu1 / 16.0, tv1 / 16.0).color(r, g, bl, 1F).endVertex();
                b.pos(s[2], s[3], h1).tex(tu1 / 16.0, tv0 / 16.0).color(r, g, bl, 1F).endVertex();
                b.pos(s[0], s[1], h1).tex(tu0 / 16.0, tv0 / 16.0).color(r, g, bl, 1F).endVertex();
            }
        }
    }

    // ------------------------------------------------------------------ connection handler
    static PPos connectingFrom;
    static boolean relocating;
    static PPos relocationTarget;

    static void startConnection(Panel pa) { relocating = false; connectingFrom = pa.ppos(); }

    static void startRelocating(Panel pa) { startConnection(pa); relocating = true; }

    static void abort(String msg) {
        connectingFrom = null;
        relocating = false;
        relocationTarget = null;
        EntityPlayer p = Minecraft.getMinecraft().player;
        if (p != null) p.sendStatusMessage(new TextComponentString(msg), true);
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        RayTraceResult hit = mc.objectMouseOver;
        FactoryPanels.clientHit = hit != null && hit.typeOfHit == RayTraceResult.Type.BLOCK ? hit.hitVec : null;
        if (connectingFrom == null || mc.player == null) return;
        Panel from = FactoryPanels.at(mc.world, connectingFrom);
        if (from == null || connectingFrom.pos.distanceSq(mc.player.getPosition()) > 16 * 16) { abort(""); return; }
        mc.player.sendStatusMessage(new TextComponentString(relocating ? "Click a spot to relocate this panel to..." : "Click a second gauge to connect..."), true);
        relocationTarget = null;
        if (!relocating || hit == null || hit.typeOfHit != RayTraceResult.Type.BLOCK) return;
        EnumFacing n = from.te.facing();
        Vec3d at = hit.hitVec.add(new Vec3d(hit.sideHit.getDirectionVec()).scale(1 / 32.0));
        BlockPos pos = new BlockPos(at);
        BlockPos d = pos.subtract(connectingFrom.pos);
        if (d.getX() * n.getFrontOffsetX() + d.getY() * n.getFrontOffsetY() + d.getZ() * n.getFrontOffsetZ() != 0) return;
        IBlockState here = mc.world.getBlockState(pos);
        if (!(here.getBlock() instanceof FactoryPanels.PanelBlock) && !(mc.world.isAirBlock(pos) && FactoryPanels.PanelBlock.canAttach(mc.world, pos, n))) return;
        if (mc.world.getBlockState(pos.offset(n.getOpposite())).getBlock() instanceof nl.melonstudios.create.block.BlockPackager) return;
        int slot = FactoryPanels.slotAt(n, from.te.upDir(), at.subtract(pos.getX(), pos.getY(), pos.getZ()));
        if (FactoryPanels.at(mc.world, new PPos(pos, slot)) != null) return;
        relocationTarget = new PPos(pos, slot);
    }

    /** Create's FactoryPanelConnectionHandler.onRightClick / panelClicked */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void rightClick(PlayerInteractEvent.RightClickBlock e) {
        if (!e.getWorld().isRemote || connectingFrom == null || e.getHand() != EnumHand.MAIN_HAND) return;
        e.setCanceled(true);
        e.setCancellationResult(net.minecraft.util.EnumActionResult.SUCCESS);
        Minecraft mc = Minecraft.getMinecraft();
        World w = e.getWorld();
        Panel from = FactoryPanels.at(w, connectingFrom);
        if (relocating) {
            PPos t = mc.player.isSneaking() ? null : relocationTarget;
            PPos f = connectingFrom;
            abort(t == null ? "Gauge relocation aborted" : "");
            if (t == null) return;
            NBTTagCompound tag = new NBTTagCompound();
            tag.setString("Op", "relocate");
            tag.setByte("Slot", (byte) t.slot);
            tag.setLong("From", f.pos.toLong());
            tag.setByte("FromSlot", (byte) f.slot);
            send(t.pos, tag);
            return;
        }
        if (from == null) { abort("Input connection aborted"); return; }
        BlockPos pos = e.getPos();
        TileEntity te = w.getTileEntity(pos);
        if (FactoryPanels.isLinkBlock(w, pos)) {
            String issue = FactoryPanels.linkIssue(w, from, pos);
            if (issue != null) { deny(); abort(TextFormatting.RED + issue); return; }
            int best = 0;
            double bd = Double.MAX_VALUE;
            int[] g = FactoryPanels.grid(from.te.getPos(), from.te.facing(), from.te.upDir(), from.slot);
            for (int s = 0; s < 4; s++) {
                int[] h = FactoryPanels.grid(pos, from.te.facing(), from.te.upDir(), s);
                double dd = Math.pow(h[0] - g[0], 2) + Math.pow(h[1] - g[1], 2);
                if (dd < bd) { bd = dd; best = s; }
            }
            NBTTagCompound tag = new NBTTagCompound();
            tag.setString("Op", "link");
            tag.setByte("Slot", (byte) best);
            tag.setLong("From", from.ppos().pos.toLong());
            tag.setByte("FromSlot", (byte) from.slot);
            send(pos, tag);
            connectingFrom = null;
            mc.player.sendStatusMessage(new TextComponentString(TextFormatting.GREEN + "Gauge connected to " + w.getBlockState(pos).getBlock().getLocalizedName()), true);
            mc.player.playSound(SoundEvents.BLOCK_NOTE_CHIME, 0.5F, 0.5F);
            return;
        }
        if (!(te instanceof PanelTE)) { abort("Input connection aborted"); return; }
        Vec3d hv = e.getHitVec() == null ? new Vec3d(.5, .5, .5) : e.getHitVec().subtract(pos.getX(), pos.getY(), pos.getZ());
        Panel to = ((PanelTE) te).panels[((PanelTE) te).slotAt(hv)];
        if (!to.active || to.ppos().equals(connectingFrom)) { abort(""); return; }
        String issue = FactoryPanels.issue(from, to);
        if (issue != null) { deny(); abort(TextFormatting.RED + issue); return; }
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("Op", "connect");
        tag.setByte("Slot", (byte) to.slot);
        tag.setLong("From", connectingFrom.pos.toLong());
        tag.setByte("FromSlot", (byte) connectingFrom.slot);
        send(pos, tag);
        connectingFrom = null;
        mc.player.sendStatusMessage(new TextComponentString(TextFormatting.GREEN + "Now using " + to.filter.getDisplayName() + " to create " + from.filter.getDisplayName()), true);
        mc.player.playSound(SoundEvents.BLOCK_NOTE_CHIME, 0.5F, 0.5F);
    }

    @SubscribeEvent
    public static void rightClickAir(PlayerInteractEvent.RightClickEmpty e) {
        if (connectingFrom == null) return;
        if (relocating || e.getEntityPlayer().isSneaking()) abort(relocating ? "Gauge relocation aborted" : "Input connection aborted");
    }

    static void deny() { Minecraft.getMinecraft().player.playSound(SoundEvents.BLOCK_NOTE_BASS, 1, 0.5F); }

    /** the pulsing green box round the gauge being connected (Create's Outliner box) */
    @SubscribeEvent
    public static void renderLast(RenderWorldLastEvent e) {
        if (connectingFrom == null) return;
        Minecraft mc = Minecraft.getMinecraft();
        Panel from = FactoryPanels.at(mc.world, connectingFrom);
        if (from == null) return;
        double cx = mc.getRenderManager().viewerPosX, cy = mc.getRenderManager().viewerPosY, cz = mc.getRenderManager().viewerPosZ;
        int c = (mc.world.getTotalWorldTime() % 16) > 8 ? 0x38B764 : 0xA7F070;
        outline(from.te.box(from.slot).offset(connectingFrom.pos).grow(1 / 64.0).offset(-cx, -cy, -cz), c);
        if (relocating && relocationTarget != null)
            outline(FactoryPanels.slotBox(from.te.facing(), from.te.upDir(), relocationTarget.slot).offset(relocationTarget.pos).offset(-cx, -cy, -cz), 0xEEEEEE);
    }

    private static void outline(AxisAlignedBB box, int c) {
        GlStateManager.disableTexture2D();
        GlStateManager.disableLighting();
        GlStateManager.enableBlend();
        GL11.glLineWidth(4);
        RenderGlobal.drawSelectionBoundingBox(box, (c >> 16 & 255) / 255F, (c >> 8 & 255) / 255F, (c & 255) / 255F, 1F);
        GL11.glLineWidth(1);
        GlStateManager.enableTexture2D();
    }

    // ------------------------------------------------------------------ the screen
    /** Create's FactoryPanelScreen on our art (gen_factory_gauge): recipe/restock board, address tag, footer */
    public static class Screen extends GuiScreen {
        static final int W = 200, RECIPE_H = 96, RESTOCK_H = 40, BOTTOM_H = 64;
        final Panel pa;
        final boolean restocker;
        int gl, gt, wh;
        GuiTextField address;
        ScrollInput promise, target;
        List<Conn> conns = new ArrayList<>();
        List<ItemStack> inputs = new ArrayList<>();
        List<Integer> amounts = new ArrayList<>();
        int output;
        int count;
        boolean upTo;
        IRecipe recipe;
        boolean crafting;
        List<ItemStack> craftIngr = new ArrayList<>();
        boolean sendReset, sendRedstoneReset, sent;

        Screen(Panel pa) {
            this.pa = pa;
            this.restocker = pa.te.restocker;
            this.output = pa.recipeOutput;
            this.count = pa.count;
            this.upTo = pa.upTo;
            this.crafting = !pa.craft.isEmpty();
            this.update();
        }

        private void update() {
            Minecraft mc = Minecraft.getMinecraft();
            List<Integer> old = this.amounts;
            this.conns = new ArrayList<>(this.pa.targetedBy.values());
            this.inputs = new ArrayList<>();
            this.amounts = new ArrayList<>();
            for (Conn c : this.conns) {
                Panel src = FactoryPanels.at(mc.world, c.from);
                this.inputs.add(src == null ? ItemStack.EMPTY : src.filter);
                this.amounts.add(c.amount);
            }
            if (old.size() == this.amounts.size()) this.amounts = old;
            this.recipe = this.findRecipe();
            if (this.recipe == null) { this.crafting = false; return; }
            this.craftIngr = arrangement(this.recipe, this.inputs);
        }

        /** Create's searchForCraftingRecipe: a crafting recipe for the output that uses exactly the connected items */
        private IRecipe findRecipe() {
            ItemStack out = this.pa.filter;
            if (out.isEmpty() || this.pa.targetedBy.isEmpty()) return null;
            Set<net.minecraft.item.Item> use = new HashSet<>();
            for (ItemStack s : this.inputs) if (!s.isEmpty()) use.add(s.getItem());
            for (IRecipe r : CraftingManager.REGISTRY) {
                ItemStack res = r.getRecipeOutput();
                if (res.isEmpty() || res.getItem() != out.getItem() || (res.getHasSubtypes() && res.getMetadata() != out.getMetadata())) continue;
                if (r.getIngredients().isEmpty()) continue;
                Set<net.minecraft.item.Item> used = new HashSet<>();
                boolean ok = true;
                for (Ingredient ing : r.getIngredients()) {
                    if (ing == Ingredient.EMPTY || ing.getMatchingStacks().length == 0) continue;
                    boolean avail = false;
                    for (ItemStack s : this.inputs) if (!s.isEmpty() && ing.apply(s)) { avail = true; used.add(s.getItem()); break; }
                    if (!avail) { ok = false; break; }
                }
                if (ok && used.size() >= use.size()) return r;
            }
            return null;
        }

        /** Create's convertRecipeToPackageOrderContext: the recipe laid out on a 3x3 grid with the connected items */
        static List<ItemStack> arrangement(IRecipe r, List<ItemStack> inputs) {
            List<ItemStack> out = new ArrayList<>();
            List<Ingredient> ings = r.getIngredients();
            int width = Math.min(3, ings.size()), height = Math.min(3, ings.size() / 3 + 1);
            if (r instanceof IShapedRecipe) { width = ((IShapedRecipe) r).getRecipeWidth(); height = ((IShapedRecipe) r).getRecipeHeight(); }
            if (height == 1) for (int i = 0; i < 3; i++) out.add(ItemStack.EMPTY);
            if (width == 1) out.add(ItemStack.EMPTY);
            for (int i = 0; i < ings.size(); i++) {
                Ingredient ing = ings.get(i);
                ItemStack pick = ItemStack.EMPTY;
                if (ing != Ingredient.EMPTY && ing.getMatchingStacks().length > 0)
                    for (ItemStack s : inputs) if (!s.isEmpty() && ing.apply(s)) { pick = net.minecraftforge.items.ItemHandlerHelper.copyStackWithSize(s, 1); break; }
                out.add(pick);
                if (width < 3 && (i + 1) % width == 0) for (int j = 0; j < 3 - width; j++) if (out.size() < 9) out.add(ItemStack.EMPTY);
            }
            while (out.size() < 9) out.add(ItemStack.EMPTY);
            return out.subList(0, 9);
        }

        @Override
        public void initGui() {
            this.wh = (this.restocker ? RESTOCK_H : RECIPE_H) + BOTTOM_H;
            this.gl = (this.width - W) / 2;
            this.gt = (this.height - this.wh) / 2 + (this.restocker ? 8 : 0);
            Keyboard.enableRepeatEvents(true);
            String a = this.address == null ? this.pa.address : this.address.getText();
            this.address = new GuiTextField(0, nl.melonstudios.create.gui.style.NoShadowFont.get(), this.gl + 36, this.gt + this.wh - 51, 108, 10);
            this.address.setEnableBackgroundDrawing(false);
            this.address.setMaxStringLength(32);
            this.address.setTextColor(0x555555);
            this.address.setText(a);
            int pv = this.promise == null ? this.pa.promiseInterval : this.promise.getState();
            this.promise = new ScrollInput(this.gl + 97, this.gt + this.wh - 24, 28, 16).range(-1, 31).titled("Promises expire after").setState(pv);
            int tv = this.target == null ? this.count : this.target.getState();
            this.target = new ScrollInput(this.gl + 5, this.gt + (this.restocker ? 12 : 26), 22, 16).range(0, 100).shiftStep(10).titled("Target Amount in Storage")
                    .setState(tv).calling(v -> this.count = v);
        }

        int[] btnConfirm() { return new int[]{this.gl + W - 33, this.gt + this.wh - 25}; }
        int[] btnTrash() { return new int[]{this.gl + W - 55, this.gt + this.wh - 25}; }
        int[] btnAdd() { return new int[]{this.gl + 31, this.gt + 47}; }
        int[] btnMove() { return new int[]{this.gl + 31, this.gt + 67}; }
        int[] btnCraft() { return new int[]{this.gl + 31, this.gt + 27}; }

        static boolean in(int mx, int my, int[] b, int w, int h) { return mx >= b[0] && my >= b[1] && mx < b[0] + w && my < b[1] + h; }

        @Override
        public void updateScreen() {
            this.address.updateCursorCounter();
            if (this.inputs.size() != this.pa.targetedBy.size()) this.update();
            if (!this.pa.active || this.pa.te.isInvalid()) this.mc.displayGuiScreen(null);
        }

        @Override
        public void drawScreen(int mx, int my, float pt) {
            this.drawDefaultBackground();
            int x = this.gl, y = this.gt;
            int bh = this.restocker ? RESTOCK_H : RECIPE_H;
            if (this.restocker) CreateGui.blit(GUI, x, y - 16, 32, 0, 192, 14);
            CreateGui.blit(GUI, x, y + (this.restocker ? -2 : 0), 32, this.restocker ? 112 : 0, 192, this.restocker ? RESTOCK_H + 2 : RECIPE_H);
            CreateGui.blit(GUI, x, y + bh, 32, 176, W, BOTTOM_H);

            List<String> tip = null;
            // recipe inputs (or the 3x3 arrangement while crafting is active)
            RenderHelper.enableGUIStandardItemLighting();
            if (this.crafting) for (int i = 0; i < 9; i++) this.input(i, this.craftIngr.get(i), 0);
            else for (int i = 0; i < this.inputs.size(); i++) this.input(i, this.inputs.get(i), this.amounts.get(i));
            if (this.restocker) this.input(0, this.pa.filter, 0);
            if (!this.restocker) {
                this.itemRender.renderItemAndEffectIntoGUI(this.pa.filter, x + 160, y + 48);
                this.itemRender.renderItemOverlayIntoGUI(this.fontRenderer, this.pa.filter, x + 160, y + 48, "" + this.output);
            }
            if (!this.pa.links.isEmpty()) {
                CreateGui.blit(GUI, x + 8, y + this.wh - 25, 0, 0, 18, 18);
                this.itemRender.renderItemAndEffectIntoGUI(new ItemStack(BlockInit.REDSTONE_LINKER), x + 9, y + this.wh - 24);
            }
            ItemStack box = new ItemStack(ItemInit.PACKAGE);
            this.itemRender.renderItemAndEffectIntoGUI(box, x + 68, y + this.wh - 24);
            this.itemRender.renderItemOverlayIntoGUI(this.fontRenderer, box, x + 68, y + this.wh - 24, "" + this.pa.promised);
            RenderHelper.disableStandardItemLighting();

            // title
            String title = this.restocker ? "Restocker Settings" : "Recipe Settings";
            this.fontRenderer.drawString(title, x + 97 - this.fontRenderer.getStringWidth(title) / 2, y + (this.restocker ? -12 : 4), 0x3D3C48);
            // big gauge preview with the item on it
            int pvy = this.restocker ? 0 : 60;
            CreateGui.bigItem(new ItemStack(LPInit.FACTORY_GAUGE), x + 195, y + pvy - 10, 4F);
            if (!this.pa.filter.isEmpty()) {
                GlStateManager.pushMatrix();
                GlStateManager.translate(0, 0, 300);
                CreateGui.bigItem(this.pa.filter, x + 214, y + pvy + 5, 1.625F);
                GlStateManager.popMatrix();
            }
            // buttons
            this.button(this.btnConfirm(), CreateGui.I_CONFIRM, mx, my, false);
            this.button(this.btnTrash(), CreateGui.I_TRASH, mx, my, false);
            if (!this.restocker) {
                this.button(this.btnAdd(), CreateGui.I_ADD, mx, my, false);
                this.button(this.btnMove(), CreateGui.I_MOVE_GAUGE, mx, my, false);
                if (this.recipe != null) this.button(this.btnCraft(), CreateGui.I_3X3, mx, my, this.crafting);
            }
            // target amount plate (Create sets it by holding right-click on the gauge)
            String tv = this.count == 0 ? "-" : this.count + (this.upTo ? "" : "▤");
            this.fontRenderer.drawStringWithShadow(tv, this.target.x + 3, this.target.y + 4, 0xFFEEEEEE);
            // promise expiry
            int st = this.promise.getState();
            this.fontRenderer.drawStringWithShadow(st == -1 ? " /" : st == 0 ? "30s" : st + "m", this.promise.x + 3, this.promise.y + 4, 0xFFEEEEEE);
            // address
            this.address.drawTextBox();
            if (this.address.getText().isEmpty() && !this.address.isFocused())
                this.fontRenderer.drawString(TextFormatting.ITALIC + (this.restocker ? "Send items to..." : "Send inputs to..."), this.address.x, this.address.y, 0x9A9A9A);
            super.drawScreen(mx, my, pt);

            // tooltips
            if (in(mx, my, this.btnConfirm(), 18, 18)) tip = Arrays.asList("Save and close");
            else if (in(mx, my, this.btnTrash(), 18, 18)) tip = Arrays.asList("Reset all settings");
            else if (!this.restocker && in(mx, my, this.btnAdd(), 18, 18)) tip = Arrays.asList("Add new connection");
            else if (!this.restocker && in(mx, my, this.btnMove(), 18, 18)) tip = Arrays.asList("Move this gauge");
            else if (!this.restocker && this.recipe != null && in(mx, my, this.btnCraft(), 18, 18)) tip = Arrays.asList("Use Mechanical Crafting");
            else if (this.target.isHovered(mx, my)) {
                tip = new ArrayList<>(this.target.tooltip());
                tip.add(1, TextFormatting.GRAY + (this.count == 0 ? "Inactive: only monitoring" : "Keep " + this.count + (this.upTo ? " items" : " stacks")));
                tip.add(TextFormatting.DARK_GRAY.toString() + TextFormatting.ITALIC + "Click to switch items / stacks");
            } else if (this.promise.isHovered(mx, my)) {
                tip = new ArrayList<>(this.promise.tooltip());
                tip.set(0, TextFormatting.WHITE + (this.promise.getState() == -1 ? "Promises do not expire" : "Promises expire after"));
            } else if (in(mx, my, new int[]{x + 68, y + this.wh - 24}, 16, 16)) {
                tip = this.pa.promised == 0
                        ? Arrays.asList("No open promises", TextFormatting.GRAY + (this.restocker ? "When items are sent, a promise" : "When inputs are sent, a promise"),
                        TextFormatting.GRAY + (this.restocker ? "is held until they arrive." : "is held until outputs arrive."), TextFormatting.GRAY + "This prevents over-sending.")
                        : Arrays.asList("Promised items", this.pa.filter.getDisplayName() + " x" + this.pa.promised,
                        TextFormatting.DARK_GRAY.toString() + TextFormatting.ITALIC + "Left-Click to reset");
            } else if (!this.pa.links.isEmpty() && in(mx, my, new int[]{x + 9, y + this.wh - 24}, 16, 16)) {
                tip = Arrays.asList("Gauge has connected links", TextFormatting.DARK_GRAY.toString() + TextFormatting.ITALIC + "Left-Click to disconnect");
            } else if (!this.restocker && in(mx, my, new int[]{x + 159, y + 47}, 18, 18)) {
                tip = new ArrayList<>(Arrays.asList("Expecting " + this.pa.filter.getDisplayName() + " x" + this.output,
                        TextFormatting.GRAY + "The amount of output returning", TextFormatting.GRAY + "after each successful request"));
                if (!this.crafting) tip.add(TextFormatting.DARK_GRAY.toString() + TextFormatting.ITALIC + "Scroll to change");
            } else if (this.address.x <= mx && mx < this.address.x + 108 && this.address.y - 2 <= my && my < this.address.y + 10) {
                tip = this.address.getText().trim().isEmpty()
                        ? (this.restocker ? Arrays.asList("Send items to...", TextFormatting.GRAY + "Enter the address that will", TextFormatting.GRAY + "cause packages to arrive here.")
                        : Arrays.asList("Send inputs to...", TextFormatting.GRAY + "Enter the address where", TextFormatting.GRAY + "this recipe is crafted."))
                        : Arrays.asList(this.restocker ? "Sending to" : "Sending inputs to", TextFormatting.GRAY + "'" + this.address.getText() + "'");
            } else tip = this.inputTip(mx, my);
            if (tip != null) CreateGui.tooltip(this, tip, mx, my);
        }

        private void button(int[] b, int icon, int mx, int my, boolean green) {
            CreateGui.button(green ? 4 : in(mx, my, b, 18, 18) ? 1 : 0, b[0], b[1]);
            CreateGui.icon(icon, b[0] + 1, b[1] + 1);
        }

        int[] inputPos(int i) {
            return new int[]{this.gl + (this.restocker ? 88 : 68 + i % 3 * 20), this.gt + (this.restocker ? 12 : 28) + i / 3 * 20};
        }

        private void input(int i, ItemStack s, int amount) {
            int[] p = this.inputPos(i);
            this.itemRender.renderItemAndEffectIntoGUI(s, p[0], p[1]);
            if (!this.crafting && !this.restocker && !s.isEmpty()) this.itemRender.renderItemOverlayIntoGUI(this.fontRenderer, s, p[0], p[1], "" + amount);
        }

        private List<String> inputTip(int mx, int my) {
            if (this.restocker) {
                int[] p = this.inputPos(0);
                if (this.pa.filter.isEmpty() || !in(mx, my, new int[]{p[0] - 2, p[1] - 2}, 20, 20)) return null;
                return Arrays.asList("Sending " + this.pa.filter.getDisplayName(), TextFormatting.GRAY + "whenever local stock level", TextFormatting.GRAY + "is below the target amount");
            }
            int n = this.crafting ? 9 : Math.max(1, this.inputs.size());
            for (int i = 0; i < n; i++) {
                int[] p = this.inputPos(i);
                if (!in(mx, my, new int[]{p[0] - 2, p[1] - 2}, 20, 20)) continue;
                if (this.crafting) return Arrays.asList("Packaged Ingredients", TextFormatting.GRAY + "Unpackage into connected", TextFormatting.GRAY + "mechanical crafters (3x3)");
                if (this.inputs.isEmpty()) return Arrays.asList("Recipe ingredients", TextFormatting.GRAY + "Ingredients can be added by", TextFormatting.GRAY + "connecting other factory gauges");
                ItemStack s = this.inputs.get(i);
                if (s.isEmpty()) return Arrays.asList("Empty panel", TextFormatting.DARK_GRAY.toString() + TextFormatting.ITALIC + "Left-Click to disconnect");
                return Arrays.asList("Sending " + s.getDisplayName() + " x" + this.amounts.get(i),
                        TextFormatting.DARK_GRAY.toString() + TextFormatting.ITALIC + "Scroll to change amount",
                        TextFormatting.DARK_GRAY.toString() + TextFormatting.ITALIC + "Left-Click to disconnect");
            }
            if (this.inputs.isEmpty() && mx >= this.gl + 68 && mx < this.gl + 128 && my >= this.gt + 28 && my < this.gt + 88)
                return Arrays.asList("Recipe ingredients", TextFormatting.GRAY + "Ingredients can be added by", TextFormatting.GRAY + "connecting other factory gauges");
            return null;
        }

        @Override
        protected void mouseClicked(int mx, int my, int button) throws IOException {
            this.address.mouseClicked(mx, my, button);
            if (button != 0) { super.mouseClicked(mx, my, button); return; }
            if (in(mx, my, this.btnConfirm(), 18, 18)) { click(); this.mc.displayGuiScreen(null); return; }
            if (in(mx, my, this.btnTrash(), 18, 18)) { click(); this.sendReset = true; this.mc.displayGuiScreen(null); return; }
            if (!this.restocker && in(mx, my, this.btnAdd(), 18, 18)) { click(); this.mc.displayGuiScreen(null); startConnection(this.pa); return; }
            if (!this.restocker && in(mx, my, this.btnMove(), 18, 18)) { click(); this.mc.displayGuiScreen(null); startRelocating(this.pa); return; }
            if (!this.restocker && this.recipe != null && in(mx, my, this.btnCraft(), 18, 18)) {
                click();
                this.crafting = !this.crafting;
                if (this.crafting) this.output = this.recipe.getRecipeOutput().getCount();
                return;
            }
            if (this.target.isHovered(mx, my)) { click(); this.upTo = !this.upTo; return; }
            if (!this.crafting && !this.restocker)
                for (int i = 0; i < this.conns.size(); i++) {
                    int[] p = this.inputPos(i);
                    if (in(mx, my, p, 16, 16)) { click(); this.sendIt(this.conns.get(i).from, false); return; }
                }
            if (in(mx, my, new int[]{this.gl + 68, this.gt + this.wh - 24}, 16, 16)) { click(); this.sendIt(null, true); return; }
            if (!this.pa.links.isEmpty() && in(mx, my, new int[]{this.gl + 9, this.gt + this.wh - 24}, 16, 16)) {
                click();
                this.sendRedstoneReset = true;
                this.sendIt(null, false);
                this.sendRedstoneReset = false;
                return;
            }
            super.mouseClicked(mx, my, button);
        }

        static void click() { Minecraft.getMinecraft().getSoundHandler().playSound(PositionedSoundRecord.getMasterRecord(SoundEvents.UI_BUTTON_CLICK, 1F)); }

        @Override
        public void handleMouseInput() throws IOException {
            super.handleMouseInput();
            int wheel = Mouse.getEventDWheel();
            if (wheel == 0) return;
            int mx = Mouse.getEventX() * this.width / this.mc.displayWidth, my = this.height - Mouse.getEventY() * this.height / this.mc.displayHeight - 1;
            boolean shift = isShiftKeyDown();
            if (this.promise.scroll(mx, my, wheel, shift) || this.target.scroll(mx, my, wheel, shift)) return;
            int dir = Integer.signum(wheel) * (shift ? 10 : 1);
            if (!this.crafting && !this.restocker)
                for (int i = 0; i < this.inputs.size(); i++) {
                    int[] p = this.inputPos(i);
                    if (!in(mx, my, p, 16, 16) || this.inputs.get(i).isEmpty()) continue;
                    this.amounts.set(i, Math.max(1, Math.min(64, this.amounts.get(i) + dir)));
                    return;
                }
            if (!this.restocker && in(mx, my, new int[]{this.gl + 160, this.gt + 48}, 16, 16)) this.output = Math.max(1, Math.min(64, this.output + dir));
        }

        @Override
        protected void keyTyped(char c, int key) throws IOException {
            if (this.address.isFocused()) {
                if (key == Keyboard.KEY_ESCAPE || key == Keyboard.KEY_RETURN) { this.address.setFocused(false); return; }
                this.address.textboxKeyTyped(c, key);
                return;
            }
            super.keyTyped(c, key);
        }

        @Override
        public boolean doesGuiPauseGame() { return false; }

        @Override
        public void onGuiClosed() {
            Keyboard.enableRepeatEvents(false);
            this.sendIt(null, false);
        }

        /** Create's sendIt (FactoryPanelConfigurationPacket) */
        void sendIt(PPos remove, boolean clearPromises) {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setString("Op", "config");
            tag.setByte("Slot", (byte) this.pa.slot);
            tag.setString("Address", this.address.getText());
            tag.setInteger("Output", this.output);
            tag.setInteger("Promise", this.promise.getState());
            tag.setInteger("Count", this.count);
            tag.setBoolean("UpTo", this.upTo);
            NBTTagList in = new NBTTagList();
            if (this.inputs.size() == this.conns.size())
                for (int i = 0; i < this.conns.size(); i++) {
                    NBTTagCompound e = this.conns.get(i).from.write();
                    int amount = this.amounts.get(i);
                    if (this.crafting) {
                        amount = 0;
                        for (ItemStack s : this.craftIngr) if (!s.isEmpty() && net.minecraftforge.items.ItemHandlerHelper.canItemStacksStack(s, net.minecraftforge.items.ItemHandlerHelper.copyStackWithSize(this.inputs.get(i), 1))) amount++;
                        amount = Math.max(1, amount);
                    }
                    e.setInteger("Amount", amount);
                    in.appendTag(e);
                }
            tag.setTag("Inputs", in);
            NBTTagList cr = new NBTTagList();
            if (this.crafting) for (ItemStack s : this.craftIngr) cr.appendTag(s.writeToNBT(new NBTTagCompound()));
            tag.setTag("Craft", cr);
            if (remove != null) tag.setTag("Remove", remove.write());
            tag.setBoolean("ClearPromises", clearPromises);
            tag.setBoolean("Reset", this.sendReset);
            tag.setBoolean("RedstoneReset", this.sendRedstoneReset);
            send(this.pa.te.getPos(), tag);
        }
    }
}
