package nl.melonstudios.create.aeronautics;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.init.SoundEvents;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.client.event.InputUpdateEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.InputEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.BlockKineticDirectionalBase;
import nl.melonstudios.create.block.redstone.BlockRedstoneLinker;
import nl.melonstudios.create.network.CreateLegacyPacketManager;
import nl.melonstudios.create.tesr.TESRDistanceController;
import nl.melonstudios.create.tesr.TESRKineticBase;
import nl.melonstudios.create.util.ShipSpace;
import nl.melonstudios.create.util.SubInteractionBox;
import org.lwjgl.input.Keyboard;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

/**
 * Aeronautics finishing pass, client: the Linked Typewriter's typing + bind modes (Simulated's
 * LinkedTypewriterInteractionHandler, our 1.12 rewrite on LWJGL2 key codes) and the torsion spring renderer.
 * Every handler returns at once unless a typewriter session is open, so nothing here costs anything otherwise.
 */
@SideOnly(Side.CLIENT)
@Mod.EventBusSubscriber(value = Side.CLIENT, modid = "create")
public final class AeroFinishClient {
    private AeroFinishClient() { }

    enum Mode { IDLE, TYPING, BIND_PICK }

    static Mode mode = Mode.IDLE;
    @Nullable
    static BlockPos typewriter;
    private static Set<Integer> sent = new TreeSet<>();
    private static int keepAlive;
    /** keys held right now (HUD) */
    static final Set<Integer> down = new TreeSet<>();

    // ---- from the block (client side of the click)
    static void startTyping(BlockPos pos) {
        if (mode == Mode.TYPING && pos.equals(typewriter)) { stop(); return; }
        stop();
        mode = Mode.TYPING;
        typewriter = pos;
        sent = new TreeSet<>();
        KeyBinding.unPressAllKeys();
    }

    static void startBind(BlockPos pos) {
        stop();
        mode = Mode.BIND_PICK;
        typewriter = pos;
        Minecraft.getMinecraft().player.sendStatusMessage(new TextComponentTranslation("create.aeronautics.typewriter_bind_pick"), true);
    }

    static void stop() {
        if (mode == Mode.TYPING && typewriter != null) {
            if (!sent.isEmpty()) CreateLegacyPacketManager.sendToServer(AeroFinish.Packets.INSTANCE.input(typewriter, new TreeSet<>()));
            CreateLegacyPacketManager.sendToServer(AeroFinish.Packets.INSTANCE.stop(typewriter));
        }
        mode = Mode.IDLE;
        typewriter = null;
        sent = new TreeSet<>();
        down.clear();
        java.util.Arrays.fill(KEY_NOW, 0F);
        java.util.Arrays.fill(KEY_PREV, 0F);
    }

    // ---- the typewriter's visible keys: 4 QWERTY rows of 10 (row 0 = digits, at the back) + the space bar (40)
    static final int SPACE_INDEX = 40;
    static final float[] KEY_NOW = new float[41], KEY_PREV = new float[41];
    private static final int[][] ROWS = {
            {Keyboard.KEY_1, Keyboard.KEY_2, Keyboard.KEY_3, Keyboard.KEY_4, Keyboard.KEY_5, Keyboard.KEY_6, Keyboard.KEY_7, Keyboard.KEY_8, Keyboard.KEY_9, Keyboard.KEY_0},
            {Keyboard.KEY_Q, Keyboard.KEY_W, Keyboard.KEY_E, Keyboard.KEY_R, Keyboard.KEY_T, Keyboard.KEY_Y, Keyboard.KEY_U, Keyboard.KEY_I, Keyboard.KEY_O, Keyboard.KEY_P},
            {Keyboard.KEY_A, Keyboard.KEY_S, Keyboard.KEY_D, Keyboard.KEY_F, Keyboard.KEY_G, Keyboard.KEY_H, Keyboard.KEY_J, Keyboard.KEY_K, Keyboard.KEY_L, Keyboard.KEY_SEMICOLON},
            {Keyboard.KEY_Z, Keyboard.KEY_X, Keyboard.KEY_C, Keyboard.KEY_V, Keyboard.KEY_B, Keyboard.KEY_N, Keyboard.KEY_M, Keyboard.KEY_COMMA, Keyboard.KEY_PERIOD, Keyboard.KEY_SLASH}};
    private static final int[] VISUAL = new int[256];
    static {
        for (int k = 0; k < 256; k++) VISUAL[k] = (k * 31 + 7) % 40;                 // other keys: a fixed key each (upstream: seeded random)
        for (int r = 0; r < 4; r++) for (int i = 0; i < 10; i++) VISUAL[ROWS[r][i]] = r * 10 + i;
        VISUAL[Keyboard.KEY_SPACE] = SPACE_INDEX;
        VISUAL[Keyboard.KEY_UP] = 18; VISUAL[Keyboard.KEY_LEFT] = 27; VISUAL[Keyboard.KEY_DOWN] = 28; VISUAL[Keyboard.KEY_RIGHT] = 29;
    }

    /** model-pixel centre of a key, facing north (same layout as tools/gen_aeronautics_finish.py key_pos) */
    static float[] keyPos(int index) {
        if (index == SPACE_INDEX) return new float[]{8F, 3.85F, 1.3F};
        int r = index / 10, i = index % 10;
        return new float[]{8 - (i - 4.5F) * 1.42F - new float[]{-0.45F, 0F, 0.3F, 0.6F}[r], 5.2F - r * 0.35F, 6.4F - r * 1.3F};   // typist's left = +x
    }

    private static void tickKeys() {
        boolean[] want = new boolean[41];
        for (int k = 1; k < 256; k++) if (Keyboard.isKeyDown(k)) want[VISUAL[k]] = true;
        for (int i = 0; i < 41; i++) {
            KEY_PREV[i] = KEY_NOW[i];
            KEY_NOW[i] += ((want[i] ? 1F : 0F) - KEY_NOW[i]) * 0.6F;                   // quick press, quick spring back
        }
    }

    @Nullable
    private static AeroFinish.TypewriterTE te() {
        Minecraft mc = Minecraft.getMinecraft();
        if (typewriter == null || mc.world == null) return null;
        TileEntity t = mc.world.getTileEntity(typewriter);
        return t instanceof AeroFinish.TypewriterTE ? (AeroFinish.TypewriterTE) t : null;
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END || mode == Mode.IDLE) return;
        Minecraft mc = Minecraft.getMinecraft();
        AeroFinish.TypewriterTE t = te();
        if (mc.player == null || t == null || ShipSpace.distSq(mc.player, typewriter) > (mode == Mode.TYPING ? 8 * 8 : 16 * 16)) { stop(); return; }
        if (mode != Mode.TYPING) { if (mc.currentScreen != null) stop(); return; }
        if (mc.currentScreen != null || Keyboard.isKeyDown(Keyboard.KEY_ESCAPE)) { stop(); return; }
        tickKeys();
        Set<Integer> now = new TreeSet<>();
        for (int k : t.keys.keySet()) if (k > 0 && k < 256 && Keyboard.isKeyDown(k)) now.add(k);
        if (Keyboard.isKeyDown(AeroFinish.KEY_CAPS)) now.add(AeroFinish.KEY_CAPS);
        for (int k : now) if (!sent.contains(k)) click(mc, 1.2F);
        for (int k : sent) if (!now.contains(k)) click(mc, 0.9F);
        down.clear();
        down.addAll(now);
        if (--keepAlive <= 0 || !now.equals(sent)) {
            CreateLegacyPacketManager.sendToServer(AeroFinish.Packets.INSTANCE.input(typewriter, now));
            sent = now;
            keepAlive = 5;
        }
    }

    private static void click(Minecraft mc, float pitch) {
        mc.world.playSound(mc.player.posX, mc.player.posY, mc.player.posZ, SoundEvents.BLOCK_WOOD_BUTTON_CLICK_ON, SoundCategory.BLOCKS, 0.25F, pitch, false);
    }

    /** a bound key must not also do its normal job (W walks, E opens the inventory...): eat it before vanilla sees it */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void key(InputEvent.KeyInputEvent e) {
        if (mode == Mode.IDLE) return;
        Minecraft mc = Minecraft.getMinecraft();
        int code = Keyboard.getEventKey();
        boolean pressed = Keyboard.getEventKeyState();
        if (mode == Mode.BIND_PICK && pressed && code != Keyboard.KEY_ESCAPE && code > 0 && typewriter != null) {
            // bind = look at a Redstone Link (or this typewriter = clear) and press the key: no click, so the link
            // itself is never right-clicked (a cancelled client click still reaches the server in 1.12)
            net.minecraft.util.math.RayTraceResult r = mc.objectMouseOver;
            BlockPos at = r != null && r.typeOfHit == net.minecraft.util.math.RayTraceResult.Type.BLOCK ? r.getBlockPos() : null;
            boolean link = at != null && mc.world.getBlockState(at).getBlock() instanceof BlockRedstoneLinker;
            if (at == null || (!link && !at.equals(typewriter))) {
                mc.player.sendStatusMessage(new TextComponentTranslation("create.aeronautics.typewriter_bind_pick"), true);
                eat(mc, code);
                return;
            }
            CreateLegacyPacketManager.sendToServer(AeroFinish.Packets.INSTANCE.bind(typewriter, code, at));
            mc.player.sendStatusMessage(new TextComponentTranslation(link ? "create.aeronautics.typewriter_bound" : "create.aeronautics.typewriter_unbound",
                    Keyboard.getKeyName(code)), true);
            eat(mc, code);
            mode = Mode.IDLE;
            typewriter = null;
            return;
        }
        AeroFinish.TypewriterTE t = te();
        if (mode == Mode.TYPING && t != null && (t.keys.containsKey(code) || code == AeroFinish.KEY_CAPS)) eat(mc, code);
    }

    private static void eat(Minecraft mc, int code) {
        for (KeyBinding kb : mc.gameSettings.keyBindings) if (kb.getKeyCode() == code) while (kb.isPressed()) { }
        KeyBinding.setKeyBindState(code, false);
    }

    /** the typist stands still (like Create's linked controller on a lectern) */
    @SubscribeEvent
    public static void input(InputUpdateEvent e) {
        if (mode != Mode.TYPING) return;
        e.getMovementInput().moveForward = 0;
        e.getMovementInput().moveStrafe = 0;
        e.getMovementInput().forwardKeyDown = e.getMovementInput().backKeyDown = e.getMovementInput().leftKeyDown = e.getMovementInput().rightKeyDown = false;
        e.getMovementInput().jump = false;
        e.getMovementInput().sneak = false;
    }

    @SubscribeEvent
    public static void world(RenderWorldLastEvent e) {
        if (mode != Mode.BIND_PICK) return;
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayerSP p = mc.player;
        double dx = p.lastTickPosX + (p.posX - p.lastTickPosX) * e.getPartialTicks();
        double dy = p.lastTickPosY + (p.posY - p.lastTickPosY) * e.getPartialTicks();
        double dz = p.lastTickPosZ + (p.posZ - p.lastTickPosZ) * e.getPartialTicks();
        BlockPos at = typewriter;
        if (at == null || ShipSpace.hooks != null && ShipSpace.center(mc.world, at).squareDistanceTo(at.getX() + .5, at.getY() + .5, at.getZ() + .5) > 1) return;   // on a ship: no outline (shipyard space)
        AxisAlignedBB box = mc.world.getBlockState(at).getSelectedBoundingBox(mc.world, at).grow(1 / 32D).offset(-dx, -dy, -dz);
        GlStateManager.enableBlend();
        GlStateManager.disableTexture2D();
        GlStateManager.glLineWidth(3F);
        GlStateManager.depthMask(false);
        RenderGlobal.drawSelectionBoundingBox(box, 0xB7 / 255F, 0x3C / 255F, 0x2D / 255F, 1F);
        GlStateManager.depthMask(true);
        GlStateManager.enableTexture2D();
        GlStateManager.disableBlend();
    }

    /** what the typist sees: bound keys, lit while sending; latch mode */
    @SubscribeEvent
    public static void overlay(RenderGameOverlayEvent.Post e) {
        Minecraft mc = Minecraft.getMinecraft();
        if (e.getType() != RenderGameOverlayEvent.ElementType.ALL || mode == Mode.IDLE || mc.gameSettings.hideGUI) return;
        List<String> lines = new ArrayList<>();
        AeroFinish.TypewriterTE t = te();
        if (mode == Mode.TYPING && t != null) {
            lines.add(TextFormatting.GOLD + net.minecraft.client.resources.I18n.format("tile.create.linked_typewriter.name")
                    + (t.capsMode ? TextFormatting.AQUA + "  [CAPS: latch]" : TextFormatting.GRAY + "  [hold]"));
            StringBuilder b = new StringBuilder();
            for (int k : t.keys.keySet()) {
                boolean on = t.latched.contains(k) || (!t.capsMode && down.contains(k));
                b.append(on ? TextFormatting.GREEN : down.contains(k) ? TextFormatting.YELLOW : TextFormatting.DARK_GRAY).append(Keyboard.getKeyName(k)).append(' ');
            }
            lines.add(b.length() == 0 ? TextFormatting.GRAY + "no keys bound (sneak-click it to bind)" : b.toString());
            lines.add(TextFormatting.GRAY + "Caps Lock: hold / latch   Esc: leave");
        } else if (mode == Mode.BIND_PICK) {
            lines.add(TextFormatting.GOLD + "Typewriter bind mode");
            lines.add(TextFormatting.GRAY + "Look at a Redstone Link and press the key for it");
            lines.add(TextFormatting.GRAY + "(look at this typewriter = clear that key, Esc cancels)");
        }
        ScaledResolution sr = e.getResolution();
        int w = 0;
        for (String s : lines) w = Math.max(w, mc.fontRenderer.getStringWidth(s));
        int x = sr.getScaledWidth() / 2 - w / 2, y = 28;
        net.minecraftforge.fml.client.config.GuiUtils.drawHoveringText(lines, x, y, sr.getScaledWidth(), sr.getScaledHeight(), -1, mc.fontRenderer);
        GlStateManager.disableLighting();
    }

    // ================================================================== renderers
    static void register() {
        net.minecraftforge.fml.client.registry.ClientRegistry.bindTileEntitySpecialRenderer(AeroFinish.SpringTE.class, new SpringRenderer());
        net.minecraftforge.fml.client.registry.ClientRegistry.bindTileEntitySpecialRenderer(AeroFinish.ReceiverTE.class, new ReceiverRenderer());
        net.minecraftforge.fml.client.registry.ClientRegistry.bindTileEntitySpecialRenderer(AeroFinish.TypewriterTE.class, new TypewriterRenderer());
    }

    /** the 41 keys; while you type at this typewriter the ones you press go down (upstream animates them the same way) */
    static final class TypewriterRenderer extends net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer<AeroFinish.TypewriterTE> {
        @Override
        public void render(AeroFinish.TypewriterTE te, double x, double y, double z, float pt, int destroy, float alpha) {
            IBlockState s = te.getWorld().getBlockState(te.getPos());
            if (!(s.getBlock() instanceof AeroFinish.Typewriter)) return;
            boolean mine = mode == Mode.TYPING && te.getPos().equals(typewriter);
            IBlockState key = AeroContent.TYPEWRITER_KEY.getDefaultState(), space = AeroContent.TYPEWRITER_SPACE.getDefaultState();
            GlStateManager.pushMatrix();
            GlStateManager.translate(x + 0.5, y, z + 0.5);
            GlStateManager.rotate(-((s.getValue(AeroFinish.HFACING).getHorizontalAngle() + 180) % 360), 0, 1, 0);   // = the blockstate's y
            GlStateManager.translate(-0.5, 0, -0.5);
            for (int i = 0; i <= SPACE_INDEX; i++) {
                float[] k = keyPos(i);
                float down = mine ? (KEY_PREV[i] + (KEY_NOW[i] - KEY_PREV[i]) * pt) * 0.6F : 0F;
                GlStateManager.pushMatrix();
                GlStateManager.translate(k[0] / 16F, (k[1] - down) / 16F, k[2] / 16F);
                AeroClient.drawPart(i == SPACE_INDEX ? space : key, te);
                GlStateManager.popMatrix();
            }
            GlStateManager.popMatrix();
        }
    }

    /** the coil + output cap turn by the wound angle; the output half-shaft spins with the output speed */
    static final class SpringRenderer extends TESRKineticBase<AeroFinish.SpringTE> {
        @Override
        protected void render(AeroFinish.SpringTE te, float pt, float alpha) {
            IBlockState s = te.getState();
            if (!(s.getBlock() instanceof AeroFinish.TorsionSpring)) return;
            EnumFacing f = s.getValue(BlockKineticDirectionalBase.FACING);
            this.spinHalfShaft(te, te.getSpeed(), f, pt);
            IBlockState coil = AeroContent.TORSION_COIL.getDefaultState().withProperty(BlockKineticDirectionalBase.FACING, f);
            float a = (float) (te.prevAngle + (te.angle - te.prevAngle) * pt);
            this.rotateModel(a, f.getAxis(), this.mc.getBlockRendererDispatcher().getModelForState(coil), coil, 1.0F);
            Minecraft mc = this.mc;
            if (mc.gameSettings.hideGUI || mc.objectMouseOver == null) return;
            if (!SubInteractionBox.Helper.basicScrollRequirements(mc.player.getHeldItemMainhand(), mc.player.isSneaking())) return;
            if (!Objects.equals(mc.objectMouseOver.getBlockPos(), te.getPos())) return;
            String v = te.limit + "°";
            this.setLightmapDisabled(true);
            for (EnumFacing side : EnumFacing.HORIZONTALS) {
                if (side.getAxis() == f.getAxis()) continue;
                float rx = side == EnumFacing.EAST ? 1.01F : side == EnumFacing.WEST ? -0.01F : 0.5F;
                float rz = side == EnumFacing.SOUTH ? 1.01F : side == EnumFacing.NORTH ? -0.01F : 0.5F;
                float rot = side == EnumFacing.NORTH ? 0 : side == EnumFacing.EAST ? 90 : side == EnumFacing.SOUTH ? 180 : -90;
                TESRDistanceController.drawNumber(mc.fontRenderer, v, rx, 0.5F, rz, rot, 0.0F);
            }
            SubInteractionBox.renderPotentialInteractionBoxes(mc.objectMouseOver, te);
            this.setLightmapDisabled(false);
            GlStateManager.color(1, 1, 1, 1);
            this.rebindTex();
        }
    }

    /** the two frequency items lie on the receiver's face, like on a Redstone Link */
    static final class ReceiverRenderer extends net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer<AeroFinish.ReceiverTE> {
        @Override
        public void render(AeroFinish.ReceiverTE te, double x, double y, double z, float pt, int destroy, float alpha) {
            IBlockState s = te.getWorld().getBlockState(te.getPos());
            if (!(s.getBlock() instanceof AeroFinish.Receiver) || (te.slot1.isEmpty() && te.slot2.isEmpty())) return;
            EnumFacing f = s.getValue(AeroFinish.Receiver.FACING);
            GlStateManager.pushMatrix();
            GlStateManager.translate(x + 0.5, y + 0.5, z + 0.5);
            switch (f) {
                case DOWN: GlStateManager.rotate(180, 1, 0, 0); break;
                case NORTH: GlStateManager.rotate(-90, 1, 0, 0); break;
                case SOUTH: GlStateManager.rotate(90, 1, 0, 0); break;
                case EAST: GlStateManager.rotate(-90, 0, 0, 1); break;
                case WEST: GlStateManager.rotate(90, 0, 0, 1); break;
                default: break;
            }
            net.minecraft.client.renderer.RenderItem ri = Minecraft.getMinecraft().getRenderItem();
            net.minecraft.item.ItemStack[] st = {te.slot1, te.slot2};
            for (int i = 0; i < 2; i++) {
                if (st[i].isEmpty()) continue;
                GlStateManager.pushMatrix();
                GlStateManager.translate(i == 0 ? 0.0 : 0.0, -0.5 + 4.3 / 16.0, i == 0 ? -0.28 : 0.28);
                GlStateManager.rotate(90, 1, 0, 0);
                GlStateManager.scale(0.3, 0.3, 0.3);
                ri.renderItem(st[i], net.minecraft.client.renderer.block.model.ItemCameraTransforms.TransformType.FIXED);
                GlStateManager.popMatrix();
            }
            GlStateManager.popMatrix();
        }
    }
}
