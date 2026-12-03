package nl.melonstudios.create.legacyplus;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.renderer.GLAllocation;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.client.event.MouseEvent;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.network.internal.FMLProxyPacket;
import net.minecraftforge.fml.relauncher.Side;
import nl.melonstudios.create.CreateLegacy;
import nl.melonstudios.create.entity.EntityContraptionBase;
import nl.melonstudios.create.entity.EntityContraptionPulley;
import nl.melonstudios.create.gui.style.CreateGui;
import nl.melonstudios.create.gui.style.ScrollInput;
import nl.melonstudios.create.kinetics.contraption.Contraption;
import nl.melonstudios.create.network.CreateLegacyPacketManager;
import nl.melonstudios.create.tesr.TESRKineticBase;
import nl.melonstudios.create.tileentity.generator.TileEntityHandCrank;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

import java.io.IOException;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;

/** Client side of the Legacy+ group: screens, clicking Contraption Controls on moving contraptions, renderers. */
@Mod.EventBusSubscriber(value = Side.CLIENT, modid = "create")
public final class LPClient {
    public static final ResourceLocation SHEET = CreateGui.tex("legacyplus");
    private LPClient() { }

    // ------------------------------------------------------------------ registration
    @SubscribeEvent
    public static void models(ModelRegistryEvent event) {
        for (net.minecraft.item.Item item : LPInit.items()) CreateLegacy.proxy.setItemModel(item);
        ClientRegistry.bindTileEntitySpecialRenderer(BlockValveHandle.TE.class, new ValveRenderer());
        ClientRegistry.bindTileEntitySpecialRenderer(BlockRoller.TE.class, new TileEntitySpecialRenderer<BlockRoller.TE>() { });
        ClientRegistry.bindTileEntitySpecialRenderer(LPLogistics.ClothTE.class, new ClothRenderer());
        ClientRegistry.bindTileEntitySpecialRenderer(FactoryPanels.PanelTE.class, new FactoryPanelsClient.Renderer());
        FactoryPanelsClient.init();
        ClientRegistry.bindTileEntitySpecialRenderer(BlockCreativeStorage.CrateTE.class, new CrateRenderer());
        ClientRegistry.bindTileEntitySpecialRenderer(BlockCreativeStorage.TankTE.class, new TankRenderer());
        ClientRegistry.bindTileEntitySpecialRenderer(Elevator.PulleyTE.class, new nl.melonstudios.create.tesr.actor.TESRRopePulley() {
            @Override
            protected void render(nl.melonstudios.create.tileentity.actor.TileEntityRopePulley te, float pt, float alpha) {
                boolean r = te.running;
                te.running = false;            // draw shaft + coil only; the cabin hangs on its own rope below
                float o = te.offset, po = te.prevOffset;
                te.offset = te.prevOffset = 0.0001F;
                super.render(te, pt, alpha);
                te.running = r; te.offset = o; te.prevOffset = po;
                if (!r) return;
                float off = po + (o - po) * pt;
                IBlockState rope = nl.melonstudios.create.init.BlockInit.ROPE.getDefaultState();
                IBakedModel m = Minecraft.getMinecraft().getBlockRendererDispatcher().getModelForState(rope);
                for (float y = 1; y <= off; y++) {
                    GlStateManager.pushMatrix();
                    GlStateManager.translate(0, -y, 0);
                    this.renderBakedModel(1F, m, rope);
                    GlStateManager.popMatrix();
                }
            }
        });
    }

    /** the valve handle turns with its shaft; drawn from its own (coloured) model */
    static class ValveRenderer extends TESRKineticBase<TileEntityHandCrank> {
        @Override
        protected void render(TileEntityHandCrank te, float pt, float alpha) {
            IBlockState state = te.getState();
            if (!(state.getBlock() instanceof BlockValveHandle)) return;
            IBakedModel model = this.mc.getBlockRendererDispatcher().getModelForState(state);
            this.spinModel(te, pt, state.getValue(BlockValveHandle.FACING).getAxis(), model, state, 1.0F);
        }
    }

    /** table cloth: its items lie on it, like Create's TableClothRenderer */
    static class ClothRenderer extends TileEntitySpecialRenderer<LPLogistics.ClothTE> {
        @Override
        public void render(LPLogistics.ClothTE te, double x, double y, double z, float pt, int destroyStage, float alpha) {
            int n = 0;
            for (ItemStack s : te.items) if (!s.isEmpty()) n++;
            if (n == 0) return;
            int k = 0;
            for (ItemStack s : te.items) {
                if (s.isEmpty()) continue;
                double ox = n == 1 ? 0.5 : (k % 2 == 0 ? 0.3 : 0.7), oz = n <= 2 ? 0.5 : (k < 2 ? 0.3 : 0.7);
                GlStateManager.pushMatrix();
                GlStateManager.translate(x + ox, y + 1 / 16.0 + 0.01, z + oz);
                GlStateManager.rotate(90, 1, 0, 0);
                GlStateManager.scale(n == 1 ? 0.5 : 0.35, n == 1 ? 0.5 : 0.35, n == 1 ? 0.5 : 0.35);
                RenderHelper.enableStandardItemLighting();
                Minecraft.getMinecraft().getRenderItem().renderItem(s, ItemCameraTransforms.TransformType.FIXED);
                RenderHelper.disableStandardItemLighting();
                GlStateManager.popMatrix();
                k++;
            }
        }
    }

    /** creative crate: the item it gives floats on top */
    static class CrateRenderer extends TileEntitySpecialRenderer<BlockCreativeStorage.CrateTE> {
        @Override
        public void render(BlockCreativeStorage.CrateTE te, double x, double y, double z, float pt, int destroyStage, float alpha) {
            if (te.filter.isEmpty()) return;
            GlStateManager.pushMatrix();
            GlStateManager.translate(x + 0.5, y + 1.0 + 1 / 32.0, z + 0.5);
            GlStateManager.rotate(90, 1, 0, 0);
            GlStateManager.scale(0.5, 0.5, 0.5);
            RenderHelper.enableStandardItemLighting();
            Minecraft.getMinecraft().getRenderItem().renderItem(te.filter, ItemCameraTransforms.TransformType.FIXED);
            RenderHelper.disableStandardItemLighting();
            GlStateManager.popMatrix();
        }
    }

    /** creative fluid tank: always full of its fluid */
    static class TankRenderer extends TileEntitySpecialRenderer<BlockCreativeStorage.TankTE> {
        @Override
        public void render(BlockCreativeStorage.TankTE te, double x, double y, double z, float pt, int destroyStage, float alpha) {
            FluidStack f = te.fluid;
            if (f == null) return;
            TextureAtlasSprite sp = Minecraft.getMinecraft().getTextureMapBlocks().getAtlasSprite(f.getFluid().getStill(f).toString());
            int c = f.getFluid().getColor(f);
            this.bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
            GlStateManager.pushMatrix();
            GlStateManager.translate(x, y, z);
            GlStateManager.disableLighting();
            GlStateManager.enableBlend();
            GlStateManager.color((c >> 16 & 255) / 255F, (c >> 8 & 255) / 255F, (c & 255) / 255F, 1F);
            double a = 2.1 / 16, b = 13.9 / 16;
            net.minecraft.client.renderer.Tessellator t = net.minecraft.client.renderer.Tessellator.getInstance();
            net.minecraft.client.renderer.BufferBuilder bb = t.getBuffer();
            bb.begin(GL11.GL_QUADS, net.minecraft.client.renderer.vertex.DefaultVertexFormats.POSITION_TEX);
            double u0 = sp.getMinU(), u1 = sp.getMaxU(), v0 = sp.getMinV(), v1 = sp.getMaxV();
            // top + four sides
            bb.pos(a, b, a).tex(u0, v0).endVertex(); bb.pos(a, b, b).tex(u0, v1).endVertex(); bb.pos(b, b, b).tex(u1, v1).endVertex(); bb.pos(b, b, a).tex(u1, v0).endVertex();
            bb.pos(a, a, a).tex(u0, v1).endVertex(); bb.pos(a, b, a).tex(u0, v0).endVertex(); bb.pos(b, b, a).tex(u1, v0).endVertex(); bb.pos(b, a, a).tex(u1, v1).endVertex();
            bb.pos(b, a, b).tex(u0, v1).endVertex(); bb.pos(b, b, b).tex(u0, v0).endVertex(); bb.pos(a, b, b).tex(u1, v0).endVertex(); bb.pos(a, a, b).tex(u1, v1).endVertex();
            bb.pos(a, a, b).tex(u0, v1).endVertex(); bb.pos(a, b, b).tex(u0, v0).endVertex(); bb.pos(a, b, a).tex(u1, v0).endVertex(); bb.pos(a, a, a).tex(u1, v1).endVertex();
            bb.pos(b, a, a).tex(u0, v1).endVertex(); bb.pos(b, b, a).tex(u0, v0).endVertex(); bb.pos(b, b, b).tex(u1, v0).endVertex(); bb.pos(b, a, b).tex(u1, v1).endVertex();
            t.draw();
            GlStateManager.color(1F, 1F, 1F, 1F);
            GlStateManager.enableLighting();
            GlStateManager.popMatrix();
        }
    }

    // ------------------------------------------------------------------ Contraption Controls on moving contraptions
    private static final FloatBuffer MATRIX = GLAllocation.createDirectFloatBuffer(16);
    private static int floorIndex;

    /** a block of a moving contraption the player looks at */
    public static final class Hit {
        public final EntityContraptionBase entity;
        public final BlockPos local;
        public final double dist;
        Hit(EntityContraptionBase e, BlockPos l, double d) { this.entity = e; this.local = l; this.dist = d; }
    }

    /**
     * Ray against every nearby contraption: the entity's own render transform (local -> world) is read back from GL and
     * inverted, so pistons, pulleys, gantries, bearings, carts and trains all work the same.
     */
    public static Hit pick(float pt) {
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayer p = mc.player;
        if (p == null || mc.world == null) return null;
        double reach = mc.playerController.getBlockReachDistance();
        Vec3d eye = p.getPositionEyes(pt), look = p.getLook(pt);
        double blockDist = mc.objectMouseOver != null && mc.objectMouseOver.typeOfHit != net.minecraft.util.math.RayTraceResult.Type.MISS
                ? mc.objectMouseOver.hitVec.distanceTo(eye) : reach;
        Hit best = null;
        for (Entity e : mc.world.getEntitiesWithinAABB(EntityContraptionBase.class, p.getEntityBoundingBox().grow(64))) {
            EntityContraptionBase ce = (EntityContraptionBase) e;
            Contraption c = ce.attachedContraption();
            if (c == null) continue;
            GlStateManager.pushMatrix();
            GlStateManager.loadIdentity();
            ce.applyRenderTransforms(pt);
            MATRIX.clear();
            GlStateManager.getFloat(GL11.GL_MODELVIEW_MATRIX, MATRIX);
            GlStateManager.popMatrix();
            Matrix4f inv = new Matrix4f().set(MATRIX).invert();
            Vector3f a = inv.transformPosition(new Vector3f((float) eye.x, (float) eye.y, (float) eye.z));
            Vector3f d = inv.transformDirection(new Vector3f((float) look.x, (float) look.y, (float) look.z));
            for (double t = 0; t <= Math.min(reach, blockDist + 0.05) && (best == null || t < best.dist); t += 0.05) {
                double x = a.x + d.x * t, y = a.y + d.y * t, z = a.z + d.z * t;
                BlockPos bp = new BlockPos(Math.floor(x), Math.floor(y), Math.floor(z));
                IBlockState s = c.blocks.get(bp);
                if (s == null) continue;
                AxisAlignedBB box = s.getBoundingBox(c, bp);
                if (!box.contains(new Vec3d(x - bp.getX(), y - bp.getY(), z - bp.getZ()))) continue;
                best = new Hit(ce, bp, t);
                break;
            }
        }
        return best;
    }

    @SubscribeEvent
    public static void mouse(MouseEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.currentScreen != null || mc.player == null) return;
        boolean click = event.getButton() == 1 && event.isButtonstate();
        if (!click && event.getDwheel() == 0) return;
        Hit hit = pick(1F);
        if (hit == null) return;
        Contraption c = hit.entity.attachedContraption();
        if (c == null || !(c.getTileEntity(hit.local) instanceof ContraptionControls.TE)) return;
        Elevator.PulleyTE elevator = null;
        if (hit.entity instanceof EntityContraptionPulley) {
            TileEntity te = mc.world.getTileEntity(((EntityContraptionPulley) hit.entity).pulleyPos);
            if (te instanceof Elevator.PulleyTE) elevator = (Elevator.PulleyTE) te;
        }
        if (elevator == null) {
            if (!click) return;
            CreateLegacyPacketManager.sendToServer(LPConfig.PACKET.contraptionClick(hit.entity.getEntityId(), hit.local, 0, 0));
            mc.player.swingArm(EnumHand.MAIN_HAND);
            event.setCanceled(true);
            return;
        }
        // Create's elevator floor panel: scroll = choose, click = go
        List<BlockPos> floors = elevator.floors();
        event.setCanceled(true);
        if (floors.isEmpty()) { mc.player.sendStatusMessage(new TextComponentString(TextFormatting.RED + "X  No Floors"), true); return; }
        if (event.getDwheel() != 0) floorIndex += event.getDwheel() > 0 ? -1 : 1;
        floorIndex = Math.max(0, Math.min(floors.size() - 1, floorIndex));
        BlockPos f = floors.get(floorIndex);
        TileEntity cte = mc.world.getTileEntity(f);
        String shortName = cte instanceof Elevator.ContactTE ? ((Elevator.ContactTE) cte).shortLabel() : String.valueOf(f.getY());
        String longName = cte instanceof Elevator.ContactTE ? ((Elevator.ContactTE) cte).longName : "";
        boolean here = elevator.targetY == f.getY();
        mc.player.sendStatusMessage(new TextComponentString((here ? TextFormatting.GREEN : TextFormatting.GOLD) + shortName
                + TextFormatting.GRAY + (longName.isEmpty() ? "" : "  " + longName) + (click ? "" : TextFormatting.DARK_GRAY + "  (click to go)")), true);
        if (click) {
            CreateLegacyPacketManager.sendToServer(LPConfig.PACKET.contraptionClick(hit.entity.getEntityId(), hit.local, 1, f.getY()));
            mc.player.swingArm(EnumHand.MAIN_HAND);
        }
    }

    // ------------------------------------------------------------------ screens
    public static void openContactScreen(Elevator.ContactTE te) {
        BlockPos pos = te.getPos();
        openTextScreen("Elevator Contact", new String[]{"Floor (short)", "Description"}, new String[]{te.shortName, te.longName}, new int[]{4, 30},
                v -> { NBTTagCompound t = new NBTTagCompound(); t.setString("Short", v[0]); t.setString("Long", v[1]); return LPConfig.PACKET.toBlock(pos, t); });
    }

    public static void openTextScreen(String title, String[] labels, String[] values, int[] max, Function<String[], FMLProxyPacket> send) {
        Minecraft.getMinecraft().displayGuiScreen(new TextScreen(title, labels, values, max, send));
    }

    public static void openWorldshaper(EnumHand hand, NBTTagCompound cfg) {
        Minecraft.getMinecraft().displayGuiScreen(new ShaperScreen(hand, cfg));
    }

    /** a small Create-style window with labelled text fields (sheet: legacyplus.png 0,200 200x54) */
    static class TextScreen extends GuiScreen {
        final String title;
        final String[] labels;
        final List<GuiTextField> fields = new ArrayList<>();
        final String[] init;
        final int[] max;
        final Function<String[], FMLProxyPacket> send;
        int left, top;

        TextScreen(String title, String[] labels, String[] values, int[] max, Function<String[], FMLProxyPacket> send) {
            this.title = title; this.labels = labels; this.init = values; this.max = max; this.send = send;
        }

        @Override
        public void initGui() {
            Keyboard.enableRepeatEvents(true);
            this.left = (this.width - 200) / 2;
            this.top = (this.height - 54) / 2;
            this.fields.clear();
            for (int i = 0; i < this.labels.length; i++) {
                GuiTextField f = new GuiTextField(i, this.fontRenderer, this.left + 86, this.top + 19 + i * 17, 104, 12);
                f.setEnableBackgroundDrawing(false);
                f.setTextColor(0xFFFFFF);
                f.setMaxStringLength(this.max[i]);
                f.setText(this.init[i]);
                this.fields.add(f);
            }
            this.fields.get(0).setFocused(true);
        }

        @Override
        public void drawScreen(int mx, int my, float pt) {
            this.drawDefaultBackground();
            CreateGui.blit(SHEET, this.left, this.top, 0, 200, 200, 54);
            this.fontRenderer.drawString(this.title, this.left + (200 - this.fontRenderer.getStringWidth(this.title)) / 2, this.top + 3, CreateGui.TITLE);
            for (int i = 0; i < this.fields.size(); i++) {
                this.fontRenderer.drawString(this.labels[i], this.left + 8, this.top + 19 + i * 17, CreateGui.LABEL);
                this.fields.get(i).drawTextBox();
            }
            super.drawScreen(mx, my, pt);
        }

        @Override
        protected void keyTyped(char c, int key) throws IOException {
            if (key == Keyboard.KEY_TAB) {
                int f = 0;
                for (int i = 0; i < this.fields.size(); i++) if (this.fields.get(i).isFocused()) f = i;
                for (int i = 0; i < this.fields.size(); i++) this.fields.get(i).setFocused(i == (f + 1) % this.fields.size());
                return;
            }
            if (key == Keyboard.KEY_RETURN) { this.mc.displayGuiScreen(null); return; }
            for (GuiTextField f : this.fields) if (f.textboxKeyTyped(c, key)) return;
            super.keyTyped(c, key);
        }

        @Override
        protected void mouseClicked(int mx, int my, int b) throws IOException {
            for (GuiTextField f : this.fields) f.mouseClicked(mx, my, b);
            super.mouseClicked(mx, my, b);
        }

        @Override
        public void onGuiClosed() {
            Keyboard.enableRepeatEvents(false);
            String[] v = new String[this.fields.size()];
            for (int i = 0; i < v.length; i++) v[i] = this.fields.get(i).getText();
            CreateLegacyPacketManager.sendToServer(this.send.apply(v));
        }

        @Override
        public boolean doesGuiPauseGame() { return false; }
    }

    /** Create's WorldshaperScreen: brush, its parameters, tool and placement as scroll inputs (sheet: worldshaper.png) */
    static class ShaperScreen extends GuiScreen {
        static final ResourceLocation TEX = CreateGui.tex("worldshaper");
        static final int W = 200, H = 118;
        final EnumHand hand;
        int brush, tool, placement;
        final int[] params = new int[3];
        final List<ScrollInput> inputs = new ArrayList<>();
        ScrollInput[] paramIn = new ScrollInput[3];
        int left, top;

        ShaperScreen(EnumHand hand, NBTTagCompound cfg) {
            this.hand = hand;
            this.brush = cfg.getInteger("Brush"); this.tool = cfg.getInteger("Tool"); this.placement = cfg.getInteger("Placement");
            int[] p = cfg.getIntArray("Params");
            for (int i = 0; i < 3; i++) this.params[i] = i < p.length ? p[i] : 4;
        }

        @Override
        public void initGui() {
            this.left = (this.width - W) / 2;
            this.top = (this.height - H) / 2;
            this.inputs.clear();
            int x = this.left + 70;
            this.inputs.add(new ScrollInput(x, this.top + 18, 120, 16).options(Arrays.asList(Worldshaper.BRUSHES)).titled("Brush").setState(this.brush)
                    .calling(v -> { this.brush = v; this.layout(); }));
            for (int i = 0; i < 3; i++) {
                final int k = i;
                this.paramIn[i] = new ScrollInput(x + i * 41, this.top + 38, 38, 16).range(k == 1 ? 0 : 1, Worldshaper.MAX).shiftStep(4)
                        .setState(this.params[i]).calling(v -> this.params[k] = v);
                this.inputs.add(this.paramIn[i]);
            }
            this.inputs.add(new ScrollInput(x, this.top + 58, 120, 16).options(Arrays.asList(Worldshaper.TOOLS)).titled("Tool").setState(this.tool).calling(v -> this.tool = v));
            this.inputs.add(new ScrollInput(x, this.top + 78, 120, 16).options(Arrays.asList(Worldshaper.PLACEMENT)).titled("Placement").setState(this.placement).calling(v -> this.placement = v));
            this.layout();
        }

        void layout() {
            String[] names = Worldshaper.PARAMS[this.brush];
            for (int i = 0; i < 3; i++) {
                this.paramIn[i].visible = i < names.length;
                if (i < names.length) this.paramIn[i].titled(names[i]).range(this.brush == 3 && i == 1 ? 0 : 1, Worldshaper.MAX);
            }
        }

        @Override
        public void drawScreen(int mx, int my, float pt) {
            this.drawDefaultBackground();
            CreateGui.blit(TEX, this.left, this.top, 0, 0, W, H);
            String t = "Handheld Worldshaper";
            this.fontRenderer.drawString(t, this.left + (W - this.fontRenderer.getStringWidth(t)) / 2, this.top + 3, CreateGui.TITLE);
            String[] rows = {"Brush", "Parameters", "Tool", "Placement"};
            for (int i = 0; i < rows.length; i++) this.fontRenderer.drawString(rows[i], this.left + 8, this.top + 22 + i * 20, CreateGui.LABEL);
            this.fontRenderer.drawString(Worldshaper.BRUSHES[this.brush], this.left + 75, this.top + 22, 0xFFFFFF);
            for (int i = 0; i < 3; i++) if (this.paramIn[i].visible)
                this.fontRenderer.drawString(String.valueOf(this.params[i]), this.left + 75 + i * 41, this.top + 42, 0xFFFFFF);
            this.fontRenderer.drawString(Worldshaper.TOOLS[this.tool], this.left + 75, this.top + 62, 0xFFFFFF);
            this.fontRenderer.drawString(Worldshaper.PLACEMENT[this.placement], this.left + 75, this.top + 82, 0xFFFFFF);
            this.fontRenderer.drawString(TextFormatting.ITALIC + "Sneak-click a block: material", this.left + 8, this.top + 102, 0x9A9A9A);
            super.drawScreen(mx, my, pt);
            for (ScrollInput in : this.inputs) if (in.isHovered(mx, my)) CreateGui.tooltip(this, in.tooltip(), mx, my);
        }

        @Override
        public void handleMouseInput() throws IOException {
            super.handleMouseInput();
            int wheel = org.lwjgl.input.Mouse.getEventDWheel();
            if (wheel == 0) return;
            int mx = org.lwjgl.input.Mouse.getEventX() * this.width / this.mc.displayWidth;
            int my = this.height - org.lwjgl.input.Mouse.getEventY() * this.height / this.mc.displayHeight - 1;
            for (ScrollInput in : this.inputs) if (in.scroll(mx, my, wheel, isShiftKeyDown())) break;
        }

        @Override
        public void onGuiClosed() {
            NBTTagCompound t = new NBTTagCompound();
            t.setInteger("Brush", this.brush); t.setInteger("Tool", this.tool); t.setInteger("Placement", this.placement);
            t.setIntArray("Params", this.params.clone());
            CreateLegacyPacketManager.sendToServer(LPConfig.PACKET.toItem(this.hand, t));
            ItemStack held = Minecraft.getMinecraft().player.getHeldItem(this.hand);
            if (held.getItem() instanceof Worldshaper) ((Worldshaper) held.getItem()).applyConfig(Minecraft.getMinecraft().player, held, t);
        }

        @Override
        public boolean doesGuiPauseGame() { return false; }
    }

    static EnumFacing unused() { return EnumFacing.UP; }
}
