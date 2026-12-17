package nl.melonstudios.create.aeronautics;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.Item;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.client.event.ColorHandlerEvent;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.CreateLegacy;
import nl.melonstudios.create.block.BlockKineticHorizontalBase;
import nl.melonstudios.create.network.CreateLegacyPacketManager;
import nl.melonstudios.create.tesr.TESRKineticBase;
import org.lwjgl.input.Keyboard;

import java.io.IOException;

/** Create Simulated parity, client: models, dye tints, the nameplate text renderer + name screen, the engine's shaft. */
@Mod.EventBusSubscriber(value = Side.CLIENT, modid = "create")
@SideOnly(Side.CLIENT)
public final class SimParityClient {
    private SimParityClient() { }

    @SubscribeEvent
    public static void models(ModelRegistryEvent e) {
        if (!AeroInit.enabled()) return;
        Item np = Item.getItemFromBlock(SimParity.NAMEPLATE), pe = Item.getItemFromBlock(SimParity.PORTABLE_ENGINE);
        for (int c = 0; c < 16; c++) {
            CreateLegacy.proxy.setItemModel(np, c, "nameplate");
            CreateLegacy.proxy.setItemModel(pe, c, "portable_engine");
        }
        for (Item i : new Item[]{SimParity.GYROSCOPIC_MECHANISM, SimParity.INCOMPLETE_GYROSCOPIC_MECHANISM, SimParity.INCOMPLETE_ENGINE_ASSEMBLY})
            CreateLegacy.proxy.setItemModel(i);
        ClientRegistry.bindTileEntitySpecialRenderer(SimParity.NameplateTE.class, new NameplateRenderer());
        ClientRegistry.bindTileEntitySpecialRenderer(SimParity.EngineTE.class, new EngineRenderer());
    }

    static int dye(int meta) {
        float[] f = EnumDyeColor.byMetadata(meta & 15).getColorComponentValues();
        return (int) (f[0] * 230 + 25) << 16 | (int) (f[1] * 230 + 25) << 8 | (int) (f[2] * 230 + 25);
    }

    @SubscribeEvent
    public static void blockColors(ColorHandlerEvent.Block e) {
        if (!AeroInit.enabled()) return;
        e.getBlockColors().registerBlockColorHandler((s, w, p, tint) -> tint == 0 && w != null && p != null ? dye(SimParity.colorAt(w, p)) : -1,
                SimParity.NAMEPLATE, SimParity.PORTABLE_ENGINE);
    }

    @SubscribeEvent
    public static void itemColors(ColorHandlerEvent.Item e) {
        if (!AeroInit.enabled()) return;
        e.getItemColors().registerItemColorHandler((s, tint) -> tint == 0 ? dye(s.getMetadata()) : -1, SimParity.NAMEPLATE, SimParity.PORTABLE_ENGINE);
    }

    public static void openEditor(BlockPos pos, String name) { Minecraft.getMinecraft().displayGuiScreen(new NameScreen(pos, name)); }

    /** Simulated's NameplateScreen: one line, Done / Escape */
    static final class NameScreen extends GuiScreen {
        final BlockPos pos;
        final String start;
        GuiTextField field;

        NameScreen(BlockPos pos, String name) { this.pos = pos; this.start = name; }

        @Override
        public void initGui() {
            Keyboard.enableRepeatEvents(true);
            this.field = new GuiTextField(0, this.fontRenderer, this.width / 2 - 100, this.height / 2 - 10, 200, 20);
            this.field.setMaxStringLength(64);
            this.field.setText(this.start);
            this.field.setFocused(true);
            this.buttonList.add(new GuiButton(1, this.width / 2 - 50, this.height / 2 + 18, 100, 20, I18n.format("gui.done")));
        }

        @Override
        public void onGuiClosed() { Keyboard.enableRepeatEvents(false); }

        @Override
        protected void actionPerformed(GuiButton b) { if (b.id == 1) this.finish(); }

        void finish() {
            CreateLegacyPacketManager.sendToServer(SimParity.Packet.INSTANCE.name(this.pos, this.field.getText()));
            this.mc.displayGuiScreen(null);
        }

        @Override
        protected void keyTyped(char c, int key) throws IOException {
            if (key == Keyboard.KEY_RETURN || key == Keyboard.KEY_NUMPADENTER) { this.finish(); return; }
            if (!this.field.textboxKeyTyped(c, key)) super.keyTyped(c, key);
        }

        @Override
        protected void mouseClicked(int x, int y, int b) throws IOException {
            super.mouseClicked(x, y, b);
            this.field.mouseClicked(x, y, b);
        }

        @Override
        public void drawScreen(int mx, int my, float pt) {
            this.drawDefaultBackground();
            this.drawCenteredString(this.fontRenderer, I18n.format("create.simulated.nameplate_title"), this.width / 2, this.height / 2 - 30, 0xFFFFFF);
            this.field.drawTextBox();
            super.drawScreen(mx, my, pt);
        }

        @Override
        public boolean doesGuiPauseGame() { return false; }
    }

    /** the row's name, drawn once by the left-most plate, centred across the row and scaled to fit */
    static final class NameplateRenderer extends TileEntitySpecialRenderer<SimParity.NameplateTE> {
        @Override
        public void render(SimParity.NameplateTE te, double x, double y, double z, float pt, int destroy, float alpha) {
            if (te.name.isEmpty() || te.getWorld() == null) return;
            IBlockState s = te.getWorld().getBlockState(te.getPos());
            if (!(s.getBlock() instanceof SimParity.Nameplate)) return;
            EnumFacing f = s.getValue(SimParity.FACING);
            if (SimParity.Nameplate.sameRow(te.getWorld(), te.getPos().offset(f.rotateY()), f, te.color)) return;   // not the row start
            int n = 1;
            while (n < 64 && SimParity.Nameplate.sameRow(te.getWorld(), te.getPos().offset(f.rotateYCCW(), n), f, te.color)) n++;
            FontRenderer font = this.getFontRenderer();
            float angle = f == EnumFacing.NORTH ? 180 : f == EnumFacing.WEST ? 90 : f == EnumFacing.EAST ? -90 : 0;
            GlStateManager.pushMatrix();
            GlStateManager.translate(x + 0.5, y + 0.5, z + 0.5);
            GlStateManager.rotate(-angle, 0, 1, 0);
            GlStateManager.translate((n - 1) / 2.0, 0, -0.5 + 2 / 16.0 + 0.004);
            float width = Math.max(1, font.getStringWidth(te.name));
            float scale = Math.min(1 / 96F * 1.6F, (n - 0.25F) / width);
            GlStateManager.scale(scale, -scale, scale);          // vanilla sign text: y down, readable from the front
            GlStateManager.depthMask(false);
            if (te.glowing) OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240, 240);
            int rgb = dye(te.textColor);
            font.drawString(te.name, -width / 2, -font.FONT_HEIGHT / 2F, rgb, false);
            GlStateManager.depthMask(true);
            GlStateManager.popMatrix();
        }

        @Override
        public boolean isGlobalRenderer(SimParity.NameplateTE te) { return true; }
    }

    /** the half shaft out of the engine's facing side */
    static final class EngineRenderer extends TESRKineticBase<SimParity.EngineTE> {
        @Override
        protected void render(SimParity.EngineTE te, float pt, float alpha) {
            IBlockState s = te.getState();
            if (!(s.getBlock() instanceof SimParity.PortableEngine)) return;
            this.spinHalfShaft(te, te.getSpeed(), s.getValue(BlockKineticHorizontalBase.FACING), pt);
        }
    }
}
