package nl.melonstudios.create.event;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.client.event.InputUpdateEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import nl.melonstudios.create.block.redstone.BlockRedstoneLinker;
import nl.melonstudios.create.item.ItemLinkedController;
import nl.melonstudios.create.network.CreateLegacyPacketManager;
import nl.melonstudios.create.network.CreateLegacySPackets;
import nl.melonstudios.create.tileentity.redstone.TileEntityLecternController;
import org.lwjgl.input.Keyboard;

import java.util.ArrayList;
import java.util.List;

/**
 * Create's LinkedControllerClientHandler (MIT, simibubi/Create): IDLE / ACTIVE (movement keys press the controller's
 * buttons, held in hand or on a lectern) / BIND (the next key pressed takes the selected link's frequency).
 */
@Mod.EventBusSubscriber(modid = "create", value = Side.CLIENT)
public class LinkedControllerClient {
    public enum Mode { IDLE, ACTIVE, BIND }

    public static Mode MODE = Mode.IDLE;
    public static final int PACKET_RATE = 5;
    private static int currentlyPressed, packetCooldown;
    private static BlockPos lecternPos, selectedLocation = BlockPos.ORIGIN;

    public static boolean isActive(ItemStack stack) { return MODE == Mode.ACTIVE && lecternPos == null && held() == stack; }

    /** set by the lectern renderer while it draws its controller: that lectern's held buttons (-1 = not drawing one) */
    public static int lecternMask = -1;

    /** item model predicate create:buttons: the held buttons of this controller (pressed-in models), 0 = none */
    public static int buttons(ItemStack stack) {
        if (lecternMask >= 0) return lecternMask;
        return isActive(stack) ? currentlyPressed : 0;
    }

    /** from TileEntityLecternController's client tick */
    public static void lecternUserChanged(BlockPos pos, java.util.UUID prevUser, java.util.UUID user) {
        EntityPlayerSP p = Minecraft.getMinecraft().player;
        if (p == null) return;
        if (user == null && p.getUniqueID().equals(prevUser)) deactivateInLectern();
        else if (prevUser == null && p.getUniqueID().equals(user)) activateInLectern(pos);
    }

    private static ItemStack held() {
        EntityPlayerSP p = Minecraft.getMinecraft().player;
        if (p == null) return ItemStack.EMPTY;
        if (p.getHeldItemMainhand().getItem() instanceof ItemLinkedController) return p.getHeldItemMainhand();
        if (p.getHeldItemOffhand().getItem() instanceof ItemLinkedController) return p.getHeldItemOffhand();
        return ItemStack.EMPTY;
    }

    public static void toggleBindMode(BlockPos location) {
        if (MODE == Mode.IDLE) { MODE = Mode.BIND; selectedLocation = location; selectedSide = null; }
        else { MODE = Mode.IDLE; onReset(); }
    }

    /** Pride: bind mode on a link slot of a LinkBindTarget (Clockwork smart flap / gimbal bearing) */
    @javax.annotation.Nullable
    private static net.minecraft.util.EnumFacing selectedSide;
    private static float selHx, selHy, selHz;

    public static void toggleBindMode(BlockPos location, net.minecraft.util.EnumFacing side, float hx, float hy, float hz) {
        toggleBindMode(location);
        if (MODE == Mode.BIND) { selectedSide = side; selHx = hx; selHy = hy; selHz = hz; }
    }

    public static void toggle() {
        if (MODE == Mode.IDLE) { MODE = Mode.ACTIVE; lecternPos = null; }
        else { MODE = Mode.IDLE; onReset(); }
    }

    public static void activateInLectern(BlockPos at) {
        if (MODE == Mode.IDLE) { MODE = Mode.ACTIVE; lecternPos = at; }
    }

    public static void deactivateInLectern() {
        if (MODE == Mode.ACTIVE && lecternPos != null) { MODE = Mode.IDLE; onReset(); }
    }

    private static void onReset() {
        packetCooldown = 0;
        selectedLocation = BlockPos.ORIGIN;
        if (currentlyPressed != 0) CreateLegacyPacketManager.sendToServer(CreateLegacySPackets.LINKED_CONTROLLER.input(0, lecternPos));
        if (lecternPos != null) CreateLegacyPacketManager.sendToServer(CreateLegacySPackets.LINKED_CONTROLLER.stopLectern(lecternPos));
        lecternPos = null;
        currentlyPressed = 0;
    }

    private static KeyBinding[] controls() {
        GameSettings g = Minecraft.getMinecraft().gameSettings;
        return new KeyBinding[]{g.keyBindForward, g.keyBindLeft, g.keyBindBack, g.keyBindRight, g.keyBindJump, g.keyBindSneak};
    }

    /** Create's ControlsUtil.isActuallyPressed: the physical key, not the (frozen) binding state */
    private static boolean down(KeyBinding kb) {
        int code = kb.getKeyCode();
        if (code == 0) return false;
        return code < 0 ? org.lwjgl.input.Mouse.isButtonDown(code + 100) : Keyboard.isKeyDown(code);
    }

    private static void click(float pitch) {
        Minecraft mc = Minecraft.getMinecraft();
        mc.world.playSound(mc.player.posX, mc.player.posY, mc.player.posZ, SoundEvents.ENTITY_ITEMFRAME_ADD_ITEM, SoundCategory.PLAYERS, .35F, pitch, false);
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent e) {
        Minecraft mc = Minecraft.getMinecraft();
        if (e.phase != TickEvent.Phase.END || mc.player == null || mc.world == null) return;
        if (MODE == Mode.IDLE) return;
        if (packetCooldown > 0) packetCooldown--;

        if (mc.player.isSpectator() || mc.currentScreen != null || Keyboard.isKeyDown(Keyboard.KEY_ESCAPE)) { MODE = Mode.IDLE; onReset(); return; }
        if (lecternPos == null && held().isEmpty()) { MODE = Mode.IDLE; onReset(); return; }
        if (lecternPos != null) {
            TileEntity te = mc.world.getTileEntity(lecternPos);
            if (!(te instanceof TileEntityLecternController) || !((TileEntityLecternController) te).isUsedBy(mc.player)) { deactivateInLectern(); return; }
        }

        KeyBinding[] controls = controls();
        int pressed = 0;
        for (int i = 0; i < controls.length; i++) if (down(controls[i])) pressed |= 1 << i;
        int newKeys = pressed & ~currentlyPressed, released = currentlyPressed & ~pressed;

        if (MODE == Mode.ACTIVE) {
            if (released != 0) click(.5F);
            if (newKeys != 0) { click(.75F); packetCooldown = PACKET_RATE; }
            if (newKeys != 0 || released != 0 || (packetCooldown == 0 && pressed != 0)) {
                CreateLegacyPacketManager.sendToServer(CreateLegacySPackets.LINKED_CONTROLLER.input(pressed, lecternPos));
                if (packetCooldown == 0) packetCooldown = PACKET_RATE;
            }
        }

        if (MODE == Mode.BIND) {
            if (nl.melonstudios.create.util.ShipSpace.distSq(mc.player, selectedLocation) > 64 * 64) { MODE = Mode.IDLE; onReset(); return; }
            for (int i = 0; i < controls.length; i++) {
                if ((newKeys & (1 << i)) == 0) continue;
                if (selectedSide != null && mc.world.getTileEntity(selectedLocation) instanceof nl.melonstudios.create.util.LinkBindTarget) {
                    CreateLegacyPacketManager.sendToServer(CreateLegacySPackets.LINKED_CONTROLLER.bindTarget(i, selectedLocation, selectedSide, selHx, selHy, selHz));
                    mc.player.sendStatusMessage(new TextComponentString("Key " + TextFormatting.GOLD + GameSettings.getKeyDisplayString(controls[i].getKeyCode())
                            + TextFormatting.RESET + " was bound to that link slot's frequency"), true);
                } else if (mc.world.getBlockState(selectedLocation).getBlock() instanceof BlockRedstoneLinker) {
                    CreateLegacyPacketManager.sendToServer(CreateLegacySPackets.LINKED_CONTROLLER.bind(i, selectedLocation));
                    mc.player.sendStatusMessage(new TextComponentString("Key " + TextFormatting.GOLD + GameSettings.getKeyDisplayString(controls[i].getKeyCode())
                            + TextFormatting.RESET + " was bound to the Redstone Link's frequency"), true);
                }
                MODE = Mode.IDLE;
                break;
            }
        }
        currentlyPressed = pressed;
    }

    /** Create freezes the player while the controller is in use (it sets the control keys up) */
    @SubscribeEvent
    public static void input(InputUpdateEvent e) {
        if (MODE == Mode.IDLE) return;
        e.getMovementInput().moveForward = 0; e.getMovementInput().moveStrafe = 0;
        e.getMovementInput().forwardKeyDown = e.getMovementInput().backKeyDown = e.getMovementInput().leftKeyDown = e.getMovementInput().rightKeyDown = false;
        e.getMovementInput().jump = false; e.getMovementInput().sneak = false;
    }

    /** bind mode: red outline round the selected link (Create's Outliner box, colour 0xB73C2D) */
    @SubscribeEvent
    public static void world(RenderWorldLastEvent e) {
        if (MODE != Mode.BIND) return;
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayerSP p = mc.player;
        double dx = p.lastTickPosX + (p.posX - p.lastTickPosX) * e.getPartialTicks();
        double dy = p.lastTickPosY + (p.posY - p.lastTickPosY) * e.getPartialTicks();
        double dz = p.lastTickPosZ + (p.posZ - p.lastTickPosZ) * e.getPartialTicks();
        AxisAlignedBB box = mc.world.getBlockState(selectedLocation).getSelectedBoundingBox(mc.world, selectedLocation).grow(1 / 32D).offset(-dx, -dy, -dz);
        GlStateManager.enableBlend();
        GlStateManager.disableTexture2D();
        GlStateManager.glLineWidth(3F);
        GlStateManager.depthMask(false);
        RenderGlobal.drawSelectionBoundingBox(box, 0xB7 / 255F, 0x3C / 255F, 0x2D / 255F, 1F);
        GlStateManager.depthMask(true);
        GlStateManager.enableTexture2D();
        GlStateManager.disableBlend();
    }

    /** Create's renderOverlay: bind-mode hint tooltip above the hotbar */
    @SubscribeEvent
    public static void overlay(RenderGameOverlayEvent.Post e) {
        Minecraft mc = Minecraft.getMinecraft();
        if (e.getType() != RenderGameOverlayEvent.ElementType.ALL || MODE != Mode.BIND || mc.gameSettings.hideGUI) return;
        List<String> lines = new ArrayList<>();
        lines.add(TextFormatting.GOLD + "Bind Mode");
        StringBuilder keys = new StringBuilder();
        for (KeyBinding kb : controls()) keys.append(keys.length() == 0 ? "" : ", ").append(GameSettings.getKeyDisplayString(kb.getKeyCode()));
        lines.add(TextFormatting.GRAY + "Press one of " + keys + " to give");
        lines.add(TextFormatting.GRAY + "it this link's frequency");
        ScaledResolution sr = e.getResolution();
        int w = 0;
        for (String s : lines) w = Math.max(w, mc.fontRenderer.getStringWidth(s));
        int x = sr.getScaledWidth() / 3 - w / 2, y = sr.getScaledHeight() - lines.size() * mc.fontRenderer.FONT_HEIGHT - 24;
        net.minecraftforge.fml.client.config.GuiUtils.drawHoveringText(lines, x, y, sr.getScaledWidth(), sr.getScaledHeight(), -1, mc.fontRenderer);
        GlStateManager.disableLighting();
    }
}
