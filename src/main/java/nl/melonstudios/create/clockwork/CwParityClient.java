package nl.melonstudios.create.clockwork;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.resources.I18n;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.CreateLegacy;
import nl.melonstudios.create.aeronautics.AeroContent;
import nl.melonstudios.create.network.CreateLegacyPacketManager;
import nl.melonstudios.create.tesr.TESRKineticBase;
import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;
import org.valkyrienskies.mod.common.ships.ship_world.PhysicsObject;

import java.io.IOException;

/** Clockwork parity pass, client: item models, the universal shaft rod, the clamp beam, the combobulator screen, goggles readout. */
@Mod.EventBusSubscriber(value = Side.CLIENT, modid = "create")
@SideOnly(Side.CLIENT)
public final class CwParityClient {
    private CwParityClient() { }

    @SubscribeEvent
    public static void models(ModelRegistryEvent e) {
        if (!ClockworkInit.enabled()) return;
        for (Block b : CwParity.BLOCKS) if (b != CwParity.BALLOON_ENCASED_SHAFT) CreateLegacy.proxy.setItemModel(b);
        for (Item i : CwParity.ITEMS) CreateLegacy.proxy.setItemModel(i);
        for (Block b : CwParityMachines.BLOCKS) CreateLegacy.proxy.setItemModel(b);
        for (Item i : CwParityMachines.ITEMS) CreateLegacy.proxy.setItemModel(i);
        CreateLegacy.proxy.setItemModel(CwParityExtra.COMMAND_SEAT);
        CreateLegacy.proxy.setItemModel(CwParityExtra.PLOTTING_TABLE);
        CreateLegacy.proxy.setItemModel(CwParityExtra.EMPTY_BLUEPRINT);
        CreateLegacy.proxy.setItemModel(CwParityExtra.VDEX_BLUEPRINT);
        ClientRegistry.bindTileEntitySpecialRenderer(CwParityExtra.SeatTE.class, new SeatRenderer());
        ClientRegistry.bindTileEntitySpecialRenderer(CwParityMachines.UniversalTE.class, new UniversalRenderer());
        ClientRegistry.bindTileEntitySpecialRenderer(CwParityMachines.ClampotronTE.class, new ClampRenderer());
    }

    /** the joint's half shaft on its shaft side, and (from the lower joint of a pair) the spinning rod across to the other */
    static final class UniversalRenderer extends TESRKineticBase<CwParityMachines.UniversalTE> {
        @Override
        protected void render(CwParityMachines.UniversalTE te, float pt, float alpha) {
            IBlockState s = te.getState();
            if (!(s.getBlock() instanceof CwParityMachines.UniversalShaft)) return;
            EnumFacing f = s.getValue(CwParityMachines.FACING);
            this.spinHalfShaft(te, te.getSpeed(), f, pt);
            BlockPos o = te.partner;
            if (o == null || te.getPos().toLong() > o.toLong()) return;
            double dx = o.getX() - te.getPos().getX(), dy = o.getY() - te.getPos().getY(), dz = o.getZ() - te.getPos().getZ();
            double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (len < 0.5) return;
            float speed = te.getSpeed() * f.getAxisDirection().getOffset();
            float angle = (float) ((te.getWorld().getTotalWorldTime() + pt) * speed * 0.3) % 360;
            IBakedModel shaft = this.mc.getBlockRendererDispatcher().getModelForState(this.shaftY);
            GlStateManager.pushMatrix();
            GlStateManager.translate(0.5, 0.5, 0.5);
            // turn +Y onto the joint-to-joint direction
            double yaw = Math.toDegrees(Math.atan2(dx, dz)), pitch = Math.toDegrees(Math.acos(dy / len));
            GlStateManager.rotate((float) yaw, 0, 1, 0);
            GlStateManager.rotate((float) pitch, 1, 0, 0);
            GlStateManager.rotate(angle, 0, 1, 0);
            GlStateManager.scale(0.75, len, 0.75);
            GlStateManager.translate(-0.5, 0, -0.5);
            this.mc.getBlockRendererDispatcher().getBlockModelRenderer().renderModelBrightnessColor(this.shaftY, shaft, 1F, 1F, 1F, 1F);
            GlStateManager.popMatrix();
        }
    }

    /** a faint tractor beam to the holding point while the clamp holds something */
    static final class ClampRenderer extends TESRKineticBase<CwParityMachines.ClampotronTE> {
        @Override
        protected void render(CwParityMachines.ClampotronTE te, float pt, float alpha) {
            IBlockState s = te.getState();
            if (!(s.getBlock() instanceof CwParityMachines.Clampotron)) return;
            EnumFacing f = s.getValue(CwParityMachines.FACING);
            this.spinHalfShaft(te, te.getSpeed(), f.getOpposite(), pt);
            if (!te.clientHolding) return;
            double d = 0.5 + te.reach;
            GlStateManager.pushMatrix();
            GlStateManager.disableTexture2D();
            GlStateManager.disableLighting();
            GlStateManager.enableBlend();
            GlStateManager.glLineWidth(3F);
            BufferBuilder b = Tessellator.getInstance().getBuffer();
            b.begin(GL11.GL_LINES, DefaultVertexFormats.POSITION_COLOR);
            b.pos(0.5 + f.getFrontOffsetX() * 0.5, 0.5 + f.getFrontOffsetY() * 0.5, 0.5 + f.getFrontOffsetZ() * 0.5).color(120, 220, 255, 160).endVertex();
            b.pos(0.5 + f.getFrontOffsetX() * d, 0.5 + f.getFrontOffsetY() * d, 0.5 + f.getFrontOffsetZ() * d).color(120, 220, 255, 40).endVertex();
            Tessellator.getInstance().draw();
            GlStateManager.enableTexture2D();
            GlStateManager.enableLighting();
            GlStateManager.popMatrix();
        }

        @Override
        public boolean isGlobalRenderer(CwParityMachines.ClampotronTE te) { return true; }
    }

    public static void openCombobulator(BlockPos pos) { Minecraft.getMinecraft().displayGuiScreen(new CombobulatorScreen(pos)); }

    /** Clockwork's CombobulatorScreen, cut down: the function list, the constant, live A / B / result */
    static final class CombobulatorScreen extends GuiScreen {
        final BlockPos pos;
        int op;
        GuiTextField constant;

        CombobulatorScreen(BlockPos pos) { this.pos = pos; }

        CwParityMachines.CombobulatorTE te() {
            TileEntity t = Minecraft.getMinecraft().world.getTileEntity(this.pos);
            return t instanceof CwParityMachines.CombobulatorTE ? (CwParityMachines.CombobulatorTE) t : null;
        }

        @Override
        public void initGui() {
            Keyboard.enableRepeatEvents(true);
            CwParityMachines.CombobulatorTE t = this.te();
            this.op = t == null ? 0 : t.op.ordinal();
            CwParityMachines.Op[] ops = CwParityMachines.Op.values();
            int x0 = this.width / 2 - 150, y0 = this.height / 2 - 60;
            for (int i = 0; i < ops.length; i++)
                this.buttonList.add(new GuiButton(i, x0 + (i % 5) * 61, y0 + (i / 5) * 22, 58, 20, I18n.format("create.clockwork.combobulator.op." + ops[i].name().toLowerCase(java.util.Locale.ROOT))));
            this.constant = new GuiTextField(100, this.fontRenderer, this.width / 2 - 40, y0 + 76, 80, 18);
            this.constant.setText(t == null ? "15" : trim(t.constant));
            this.buttonList.add(new GuiButton(200, this.width / 2 - 50, y0 + 104, 100, 20, I18n.format("gui.done")));
            this.mark();
        }

        static String trim(double d) { return d == Math.rint(d) ? String.valueOf((long) d) : String.valueOf(d); }

        void mark() { for (GuiButton b : this.buttonList) if (b.id < 100) b.enabled = b.id != this.op; }

        @Override
        public void onGuiClosed() { Keyboard.enableRepeatEvents(false); }

        @Override
        protected void actionPerformed(GuiButton b) {
            if (b.id < 100) { this.op = b.id; this.mark(); this.send(); }
            else if (b.id == 200) { this.send(); this.mc.displayGuiScreen(null); }
        }

        void send() {
            double c;
            try { c = Double.parseDouble(this.constant.getText().trim()); } catch (NumberFormatException ex) { return; }
            if (!Double.isFinite(c)) return;
            CreateLegacyPacketManager.sendToServer(CwParityMachines.Packet.INSTANCE.combobulator(this.pos, this.op, c));
        }

        @Override
        protected void keyTyped(char ch, int key) throws IOException {
            if (key == Keyboard.KEY_RETURN) { this.send(); this.mc.displayGuiScreen(null); return; }
            if (!this.constant.textboxKeyTyped(ch, key)) super.keyTyped(ch, key);
        }

        @Override
        protected void mouseClicked(int x, int y, int b) throws IOException {
            super.mouseClicked(x, y, b);
            this.constant.mouseClicked(x, y, b);
        }

        @Override
        public void drawScreen(int mx, int my, float pt) {
            this.drawDefaultBackground();
            int y0 = this.height / 2 - 60;
            this.drawCenteredString(this.fontRenderer, I18n.format("tile.create.combobulator.name"), this.width / 2, y0 - 16, 0xFFD27A);
            this.drawString(this.fontRenderer, I18n.format("create.clockwork.combobulator.constant"), this.width / 2 - 150, y0 + 81, 0xCCCCCC);
            CwParityMachines.CombobulatorTE t = this.te();
            if (t != null) this.drawCenteredString(this.fontRenderer, I18n.format("create.clockwork.combobulator.live", trim(round(t.a)), trim(round(t.b)), trim(round(t.thinkValue()))),
                    this.width / 2, y0 + 130, 0xA0E0FF);
            this.constant.drawTextBox();
            super.drawScreen(mx, my, pt);
        }

        static double round(double d) { return Math.round(d * 100) / 100.0; }

        @Override
        public boolean doesGuiPauseGame() { return false; }
    }

    /** the command seat's input half shaft below and the four side shafts (each turns only while its key is held) */
    static final class SeatRenderer extends TESRKineticBase<CwParityExtra.SeatTE> {
        @Override
        protected void render(CwParityExtra.SeatTE te, float pt, float alpha) {
            this.spinHalfShaft(te, te.getSpeed(), EnumFacing.DOWN, pt);
            for (EnumFacing f : EnumFacing.HORIZONTALS) this.spinHalfShaft(te, te.getSpeed() * te.getRotationSpeedModifier(f), f, pt);
        }
    }

    public static void openPlottingTable(BlockPos pos) { Minecraft.getMinecraft().displayGuiScreen(new PlottingScreen(pos)); }

    /** the devices of the thinkable network around a plotting table; a combobulator line opens its screen */
    static final class PlottingScreen extends GuiScreen {
        final BlockPos pos;
        final java.util.List<BlockPos> combos = new java.util.ArrayList<>();
        final java.util.List<String> lines = new java.util.ArrayList<>();
        final java.util.List<Integer> rows = new java.util.ArrayList<>();

        PlottingScreen(BlockPos pos) { this.pos = pos; }

        @Override
        public void initGui() {
            this.combos.clear();
            this.lines.clear();
            net.minecraft.world.World w = Minecraft.getMinecraft().world;
            for (BlockPos p : BlockPos.getAllInBox(this.pos.add(-16, -8, -16), this.pos.add(16, 8, 16))) {
                TileEntity t = w.getTileEntity(p);
                if (t instanceof CwParityMachines.CombobulatorTE) {
                    CwParityMachines.CombobulatorTE c = (CwParityMachines.CombobulatorTE) t;
                    this.combos.add(p.toImmutable());
                    this.rows.add(this.lines.size());
                    this.lines.add(I18n.format("create.clockwork.plotting.combobulator", p.getX(), p.getY(), p.getZ(),
                            I18n.format("create.clockwork.combobulator.op." + c.op.name().toLowerCase(java.util.Locale.ROOT)), src(c.sources[0]), src(c.sources[1])));
                } else if (t instanceof CwParityMachines.RelayTE) {
                    this.lines.add(I18n.format("create.clockwork.plotting.relay", p.getX(), p.getY(), p.getZ(), src(((CwParityMachines.RelayTE) t).sources[0])));
                } else if (t instanceof CwParityMachines.ClampotronTE) {
                    this.lines.add(I18n.format("create.clockwork.plotting.clampotron", p.getX(), p.getY(), p.getZ()));
                }
                if (this.lines.size() >= 14) break;
            }
            for (int i = 0; i < this.combos.size(); i++)
                this.buttonList.add(new GuiButton(i, this.width / 2 + 150, this.height / 2 - 80 + this.rows.get(i) * 12, 40, 11, I18n.format("create.clockwork.plotting.edit")));
            this.buttonList.add(new GuiButton(99, this.width / 2 - 50, this.height / 2 + 96, 100, 20, I18n.format("gui.done")));
        }

        static String src(BlockPos p) { return p == null ? "redstone" : p.getX() + " " + p.getY() + " " + p.getZ(); }

        @Override
        protected void actionPerformed(GuiButton b) {
            if (b.id == 99) this.mc.displayGuiScreen(null);
            else if (b.id < this.combos.size()) this.mc.displayGuiScreen(new CombobulatorScreen(this.combos.get(b.id)));
        }

        @Override
        public void drawScreen(int mx, int my, float pt) {
            this.drawDefaultBackground();
            this.drawCenteredString(this.fontRenderer, I18n.format("tile.create.plotting_table.name"), this.width / 2, this.height / 2 - 100, 0xFFD27A);
            if (this.lines.isEmpty()) this.drawCenteredString(this.fontRenderer, I18n.format("create.clockwork.plotting.empty"), this.width / 2, this.height / 2 - 60, 0xCCCCCC);
            int y = this.height / 2 - 79;
            for (String l : this.lines) { this.drawString(this.fontRenderer, l, this.width / 2 - 190, y, 0xE0E0E0); y += 12; }
            super.drawScreen(mx, my, pt);
        }

        @Override
        public boolean doesGuiPauseGame() { return false; }
    }

    /** Aeronaut Goggles: the ship you stand on or look at - mass, speed, height (Clockwork's lens readout, as text) */
    @SubscribeEvent
    public static void hud(RenderGameOverlayEvent.Text e) {
        if (!ClockworkInit.enabled()) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || !(mc.player.getItemStackFromSlot(EntityEquipmentSlot.HEAD).getItem() instanceof CwParity.Aeronaut) || mc.gameSettings.showDebugInfo) return;
        PhysicsObject ship = null;
        RayTraceResult r = mc.objectMouseOver;
        if (r != null && r.typeOfHit == RayTraceResult.Type.BLOCK) ship = AeroContent.ship(mc.world, r.getBlockPos());
        if (ship == null) ship = AeroContent.ship(mc.world, new BlockPos(mc.player.posX, mc.player.posY - 0.5, mc.player.posZ));
        if (ship == null) return;
        double mass = ship.getInertiaData() == null ? 0 : ship.getInertiaData().getGameTickMass();
        org.valkyrienskies.mod.common.ships.ship_transform.ShipTransform tr = ship.getShipTransformationManager().getCurrentTickTransform();
        double y = tr.getPosY();
        e.getLeft().add("§b" + I18n.format("create.clockwork.goggles_readout", Math.round(mass / 100) / 10.0, Math.round(y)));
    }
}
