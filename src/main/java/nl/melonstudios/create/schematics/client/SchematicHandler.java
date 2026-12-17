package nl.melonstudios.create.schematics.client;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.Mirror;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.init.ItemInit;
import nl.melonstudios.create.network.CreateLegacyPacketManager;
import nl.melonstudios.create.network.CreateLegacySPackets;
import nl.melonstudios.create.schematics.BlockSchematicannon;
import nl.melonstudios.create.schematics.ItemSchematic;
import nl.melonstudios.create.schematics.Schematic;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Create's SchematicHandler + ToolSelectionScreen + the schematic tools (Deploy / Move XZ / Move Y / Rotate / Mirror /
 * Print) and SchematicHotbarSlotOverlay (MIT, simibubi/Create). Hold Left Alt + scroll to pick a tool, Ctrl-scroll or
 * R-Click to use it. The hologram is drawn see-through once deployed.
 */
@SideOnly(Side.CLIENT)
public final class SchematicHandler {
    /** icon index in schematic_icons.png */
    public enum Tool {
        DEPLOY(0), MOVE(1), MOVE_Y(2), ROTATE(3), FLIP(4), PRINT(5);
        final int icon;
        Tool(int icon) { this.icon = icon; }
        String id() { return name().toLowerCase(java.util.Locale.ROOT); }
        String displayName() { return I18n.format("create.schematic.tool." + id()); }
        List<String> description() {
            List<String> l = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                String k = "create.schematic.tool." + id() + ".description." + i;
                l.add(I18n.hasKey(k) ? I18n.format(k) : "");
            }
            return l;
        }
        static List<Tool> getTools(boolean creative) {
            List<Tool> l = new ArrayList<>(Arrays.asList(MOVE, MOVE_Y, DEPLOY, ROTATE, FLIP));
            if (creative) l.add(PRINT);
            return l;
        }
    }

    public static final ResourceLocation ICONS = new ResourceLocation("create", "textures/gui/schematic_icons.png");
    private static final int SYNC_DELAY = 10;

    private static String displayedSchematic;
    private static SchematicTransformation transformation = new SchematicTransformation();
    private static AxisAlignedBB bounds;
    private static boolean deployed, active;
    private static Tool currentTool = Tool.DEPLOY;
    private static int syncCooldown, activeHotbarSlot;
    private static ItemStack activeSchematicItem;
    private static final SchematicRender.Hologram[] renderers = new SchematicRender.Hologram[3];

    // tool selection (Create's ToolSelectionScreen)
    private static List<Tool> tools = Collections.singletonList(Tool.DEPLOY);
    static boolean focused;
    private static float yOffset;
    private static int selection;

    // tool state (Create's SchematicToolBase)
    private static BlockPos selectedPos;
    private static Vec3d chasingSelectedPos = Vec3d.ZERO, lastChasingSelectedPos = Vec3d.ZERO;
    private static boolean selectIgnoreBlocks, schematicSelected, renderSelectedFace;
    private static int selectionRange;
    private static EnumFacing selectedFace;

    private SchematicHandler() { }

    public static boolean isActive() { return active; }
    public static boolean isDeployed() { return deployed; }
    public static AxisAlignedBB getBounds() { return bounds; }
    public static SchematicTransformation getTransformation() { return transformation; }

    // ---------------- lifecycle ----------------

    public static void tick() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null) return;
        if (mc.player.isSpectator()) {
            if (active) { active = false; syncCooldown = 0; activeHotbarSlot = 0; activeSchematicItem = null; }
            return;
        }
        if (activeSchematicItem != null) transformation.tick();

        ItemStack stack = findBlueprintInHand(mc.player);
        if (stack == null) {
            active = false;
            syncCooldown = 0;
            if (activeSchematicItem != null && itemLost(mc.player)) {
                activeHotbarSlot = 0;
                activeSchematicItem = null;
            }
            return;
        }
        if (!active || !ItemSchematic.file(stack).equals(displayedSchematic)) init(stack);
        if (!active) return;

        if (syncCooldown > 0) syncCooldown--;
        if (syncCooldown == 1) sync();

        boolean menu = SchematicKeys.down(SchematicKeys.TOOL_MENU) && mc.currentScreen == null;
        if (menu && !focused) focused = true;
        if (!menu && focused) {
            focused = false;
            equip(tools.get(selection));
        }
        if (focused) yOffset += (10 - yOffset) * .1F;
        else yOffset *= .9F;
        updateSelection();
    }

    private static void init(ItemStack stack) {
        loadSettings(stack);
        displayedSchematic = ItemSchematic.file(stack);
        active = true;
        if (deployed) {
            setupRenderer();
            Tool before = currentTool;
            setTools(Tool.getTools(Minecraft.getMinecraft().player.isCreative()));
            if (before != null && tools.contains(before)) {
                selection = tools.indexOf(before);
                equip(before);
            }
        } else setTools(Collections.singletonList(Tool.DEPLOY));
    }

    private static void setTools(List<Tool> list) {
        tools = list;
        selection = 0;
        equip(tools.get(0));
    }

    private static void setupRenderer() {
        for (int i = 0; i < 3; i++) if (renderers[i] != null) { renderers[i].delete(); renderers[i] = null; }
        Schematic s = ItemSchematic.load(activeSchematicItem, true);
        if (s.isEmpty()) return;
        renderers[0] = new SchematicRender.Hologram(s, Mirror.NONE);
        renderers[1] = new SchematicRender.Hologram(s, Mirror.FRONT_BACK);
        renderers[2] = new SchematicRender.Hologram(s, Mirror.LEFT_RIGHT);
    }

    private static ItemStack findBlueprintInHand(EntityPlayerSP player) {
        ItemStack stack = player.getHeldItemMainhand();
        if (!(stack.getItem() instanceof ItemSchematic) || !ItemSchematic.hasFile(stack)) return null;
        activeSchematicItem = stack;
        activeHotbarSlot = player.inventory.currentItem;
        return stack;
    }

    private static boolean itemLost(EntityPlayerSP player) {
        for (int i = 0; i < 9; i++) if (ItemStack.areItemStacksEqual(player.inventory.getStackInSlot(i), activeSchematicItem)) return false;
        return true;
    }

    public static void markDirty() { syncCooldown = SYNC_DELAY; }

    private static void sync() {
        if (activeSchematicItem == null) return;
        BlockPos anchor = transformation.getAnchor();
        ItemSchematic.write(activeSchematicItem, deployed, anchor, transformation.getRotation(), transformation.getMirror());
        CreateLegacyPacketManager.sendToServer(CreateLegacySPackets.SCHEMATIC.sync(activeHotbarSlot, deployed, anchor,
                transformation.getRotation(), transformation.getMirror()));
    }

    static void equip(Tool tool) {
        currentTool = tool;
        selectedPos = null;
        selectedFace = null;
        schematicSelected = false;
        chasingSelectedPos = lastChasingSelectedPos = Vec3d.ZERO;
        renderSelectedFace = tool == Tool.MOVE;
        if (tool == Tool.DEPLOY) selectionRange = -1;
    }

    private static void loadSettings(ItemStack blueprint) {
        transformation = new SchematicTransformation();
        deployed = ItemSchematic.deployed(blueprint);
        BlockPos size = ItemSchematic.bounds(blueprint);
        if (size == null) return;
        bounds = new AxisAlignedBB(0, 0, 0, size.getX(), size.getY(), size.getZ());
        transformation.init(ItemSchematic.anchor(blueprint), ItemSchematic.rotation(blueprint), ItemSchematic.mirror(blueprint), bounds);
    }

    public static void deploy() {
        if (!deployed) setTools(Tool.getTools(Minecraft.getMinecraft().player.isCreative()));
        deployed = true;
        setupRenderer();
    }

    private static void printInstantly() {
        CreateLegacyPacketManager.sendToServer(CreateLegacySPackets.SCHEMATIC.place(activeHotbarSlot));
        ItemSchematic.write(activeSchematicItem, false, ItemSchematic.anchor(activeSchematicItem), ItemSchematic.rotation(activeSchematicItem), ItemSchematic.mirror(activeSchematicItem));
        active = false;
        markDirty();
    }

    // ---------------- input ----------------

    public static boolean onRightClick() {
        if (!active) return false;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player.isSneaking()) return false;
        RayTraceResult hit = mc.objectMouseOver;
        if (hit != null && hit.typeOfHit == RayTraceResult.Type.BLOCK) {
            IBlockState s = mc.world.getBlockState(hit.getBlockPos());
            if (s.getBlock() instanceof BlockSchematicannon) return false;
            if (s.getBlock().getRegistryName() != null && "deployer".equals(s.getBlock().getRegistryName().getResourcePath())) return false;
        }
        switch (currentTool) {
            case DEPLOY: {
                if (selectedPos == null) return false;
                Vec3d c = center();
                BlockPos target = selectedPos.add(-(int) c.x, 0, -(int) c.z);
                ItemSchematic.write(activeSchematicItem, true, target, ItemSchematic.rotation(activeSchematicItem), ItemSchematic.mirror(activeSchematicItem));
                transformation.startAt(target);
                transformation.moveTo(target);
                markDirty();
                deploy();
                return true;
            }
            case FLIP: mirror(); return true;
            case PRINT: printInstantly(); return true;
            default: return false;
        }
    }

    public static boolean mouseScrolled(int delta) {
        if (!active) return false;
        if (focused) {
            selection += delta < 0 ? 1 : -1;
            selection = Math.floorMod(selection, tools.size());
            return true;
        }
        if (!SchematicKeys.ctrlDown()) return false;
        switch (currentTool) {
            case DEPLOY:
                if (!selectIgnoreBlocks) return false;
                selectionRange = MathHelper.clamp(selectionRange + delta, 1, 100);
                return true;
            case MOVE: {
                if (!schematicSelected || !selectedFace.getAxis().isHorizontal()) return true;
                Vec3d v = new Vec3d(selectedFace.getDirectionVec()).scale(-Math.signum(delta));
                v = new Vec3d(v.x * transformation.getMirrorModifier(EnumFacing.Axis.X), 0, v.z * transformation.getMirrorModifier(EnumFacing.Axis.Z));
                v = SchematicTransformation.rotateY(v, transformation.getRotationTarget());
                transformation.move((int) Math.round(v.x), 0, (int) Math.round(v.z));
                markDirty();
                return true;
            }
            case MOVE_Y:
                if (deployed) {
                    transformation.move(0, Integer.signum(delta), 0);
                    markDirty();
                }
                return true;
            case ROTATE:
                transformation.rotate90(delta > 0);
                markDirty();
                return true;
            case FLIP:
                mirror();
                return true;
            default:
                return false;
        }
    }

    private static void mirror() {
        if (schematicSelected && selectedFace.getAxis().isHorizontal()) {
            transformation.flip(selectedFace.getAxis());
            markDirty();
        }
    }

    private static Vec3d center() {
        return new Vec3d((bounds.minX + bounds.maxX) / 2, (bounds.minY + bounds.maxY) / 2, (bounds.minZ + bounds.maxZ) / 2);
    }

    // ---------------- selection (Create's SchematicToolBase.updateSelection / updateTargetPos) ----------------

    private static void updateSelection() {
        Minecraft mc = Minecraft.getMinecraft();
        if (currentTool == Tool.DEPLOY) {
            if (selectionRange == -1) selectionRange = MathHelper.clamp((int) (center().lengthVector() / 2), 1, 100);
            selectIgnoreBlocks = SchematicKeys.down(SchematicKeys.ACTIVATE_TOOL);
        } else selectIgnoreBlocks = false;

        EntityPlayerSP player = mc.player;
        if (deployed && bounds != null) {
            Vec3d eye = player.getPositionEyes(1);
            Vec3d start = transformation.toLocalSpace(eye, 1);
            Vec3d end = transformation.toLocalSpace(eye.add(player.getLookVec().scale(70)), 1);
            SchematicRender.Trace r = SchematicRender.rayTraceUntil(start, end, p -> bounds.contains(SchematicRender.center(p)));
            schematicSelected = r != null;
            selectedFace = r == null ? null : r.facing;
        }

        boolean snap = selectedPos == null;
        if (selectIgnoreBlocks) {
            selectedPos = new BlockPos(player.getPositionEyes(1).add(player.getLookVec().scale(selectionRange)));
            if (snap) lastChasingSelectedPos = chasingSelectedPos = new Vec3d(selectedPos);
        } else {
            selectedPos = null;
            RayTraceResult trace = player.rayTrace(75, 1);
            if (trace != null && trace.typeOfHit == RayTraceResult.Type.BLOCK) {
                BlockPos hit = trace.getBlockPos();
                boolean replaceable = mc.world.getBlockState(hit).getBlock().isReplaceable(mc.world, hit);
                if (trace.sideHit.getAxis().isVertical() && !replaceable) hit = hit.offset(trace.sideHit);
                selectedPos = hit;
                if (snap) lastChasingSelectedPos = chasingSelectedPos = new Vec3d(selectedPos);
            }
        }
        if (selectedPos == null) return;
        lastChasingSelectedPos = chasingSelectedPos;
        Vec3d target = new Vec3d(selectedPos);
        if (target.distanceTo(chasingSelectedPos) < 1 / 512F) chasingSelectedPos = target;
        else chasingSelectedPos = chasingSelectedPos.add(target.subtract(chasingSelectedPos).scale(.5F));
    }

    // ---------------- world rendering ----------------

    public static void render(float pt) {
        if (!active || activeSchematicItem == null || bounds == null) return;
        Vec3d cam = SchematicRender.camera(pt);

        // tool, in world space (Create's renderTool: the deploy tool's box under the cursor)
        if (currentTool == Tool.DEPLOY && selectedPos != null) {
            GlStateManager.pushMatrix();
            double x = lastChasingSelectedPos.x + (chasingSelectedPos.x - lastChasingSelectedPos.x) * pt;
            double y = lastChasingSelectedPos.y + (chasingSelectedPos.y - lastChasingSelectedPos.y) * pt;
            double z = lastChasingSelectedPos.z + (chasingSelectedPos.z - lastChasingSelectedPos.z) * pt;
            Vec3d c = center(), off = transformation.getRotationOffset(true);
            double xo = (bounds.maxX - bounds.minX) / 2, zo = (bounds.maxZ - bounds.minZ) / 2;
            GlStateManager.translate(x - (int) c.x - cam.x, y - cam.y, z - (int) c.z - cam.z);
            GlStateManager.translate(xo + off.x, 0, zo + off.z);
            GlStateManager.rotate(transformation.getCurrentRotation(pt), 0, 1, 0);
            GlStateManager.translate(-xo - off.x, 0, -zo - off.z);
            SchematicRender.outline(bounds, SchematicRender.BLUE, false, null, false);
            GlStateManager.popMatrix();
        }

        GlStateManager.pushMatrix();
        transformation.applyTransformations(cam, pt);
        if (deployed) {
            boolean lr = transformation.scaleLR.get(pt) < 0, fb = transformation.scaleFB.get(pt) < 0;
            SchematicRender.Hologram h = lr && !fb ? renderers[2] : fb && !lr ? renderers[1] : renderers[0];
            if (h != null) h.render(.6F);
        }
        renderOnSchematic();
        GlStateManager.popMatrix();
    }

    /** Create's renderOnSchematic for each tool, in the schematic's local space */
    private static void renderOnSchematic() {
        if (!deployed) return;
        if (currentTool == Tool.ROTATE) {
            double height = (bounds.maxY - bounds.minY) + Math.max(20, bounds.maxY - bounds.minY);
            Vec3d c = center().add(transformation.getRotationOffset(false));
            SchematicRender.line(c.subtract(0, height / 2, 0), c.addVector(0, height / 2, 0), 0xdddddd);
        }
        if (currentTool == Tool.FLIP && schematicSelected && selectedFace.getAxis().isHorizontal()) {
            EnumFacing facing = selectedFace.rotateY();
            Vec3d dir = new Vec3d(EnumFacing.getFacingFromAxis(EnumFacing.AxisDirection.POSITIVE, facing.getAxis()).getDirectionVec());
            Vec3d size = new Vec3d(bounds.maxX - bounds.minX, bounds.maxY - bounds.minY, bounds.maxZ - bounds.minZ);
            Vec3d v = new Vec3d(size.x * dir.x, size.y * dir.y, size.z * dir.z);
            AxisAlignedBB b = bounds.contract(v.x, v.y, v.z).grow(1 - dir.x, 1 - dir.y, 1 - dir.z);
            b = b.offset(dir.x * .5 * size.x, dir.y * .5 * size.y, dir.z * .5 * size.z);
            SchematicRender.outline(b, 0xdddddd, true, null, false);
        }
        SchematicRender.outline(bounds, SchematicRender.BLUE, true, renderSelectedFace ? selectedFace : null, SchematicKeys.ctrlDown());
    }

    // ---------------- overlay ----------------

    public static void renderOverlay(ScaledResolution sr, float pt) {
        Minecraft mc = Minecraft.getMinecraft();
        if (!active || mc.gameSettings.hideGUI) return;
        if (activeSchematicItem != null) {      // Create's SchematicHotbarSlotOverlay
            int x = sr.getScaledWidth() / 2 - 88 + 20 * activeHotbarSlot, y = sr.getScaledHeight() - 19;
            Gui.drawRect(x - 1, y - 1, x + 17, y + 17, 0x806886c5);
        }
        drawToolSelection(sr);
    }

    private static void drawToolSelection(ScaledResolution sr) {
        Minecraft mc = Minecraft.getMinecraft();
        int w = Math.max(tools.size() * 50 + 30, 220), h = 30;
        int x = (sr.getScaledWidth() - w) / 2 + 15, y = sr.getScaledHeight() - h - 75;
        GlStateManager.pushMatrix();
        GlStateManager.translate(0, -yOffset, focused ? 100 : 0);
        GlStateManager.enableBlend();
        Gui.drawRect(x - 15, y, x - 15 + w, y + h, ((int) ((focused ? 7 / 8F : 1 / 2F) * 0x90) << 24) | 0x2a2a2e);

        float tipAlpha = yOffset / 10;
        List<String> tip = tools.get(selection).description();
        if (tipAlpha > .25F) {
            int a = (int) (tipAlpha * 0xC0) << 24;
            Gui.drawRect(x - 15, y + 33, x - 15 + w, y + 33 + h + 22, a | 0x30304a);
            int sa = ((int) (tipAlpha * 0xFF)) << 24;
            int[] colors = {0xEEEEEE, 0xCCDDFF, 0xCCDDFF, 0xCCCCDD};
            int[] ys = {38, 50, 60, 72};
            for (int i = 0; i < tip.size() && i < 4; i++)
                if (!tip.get(i).isEmpty()) mc.fontRenderer.drawString(tip.get(i), x - 10, y + ys[i], colors[i] | sa);
        }
        if (tools.size() > 1) {
            String hint = focused ? I18n.format("create.gui.toolmenu.cycle")
                    : I18n.format("create.gui.toolmenu.focusKey", GameSettings.getKeyDisplayString(SchematicKeys.TOOL_MENU.getKeyCode()));
            mc.fontRenderer.drawStringWithShadow(hint, sr.getScaledWidth() / 2F - mc.fontRenderer.getStringWidth(hint) / 2F, y - 10, 0xCCDDFF);
        } else x += 65;

        for (int i = 0; i < tools.size(); i++) {
            GlStateManager.pushMatrix();
            float alpha = focused ? 1 : .2F;
            if (i == selection) {
                GlStateManager.translate(0, -10, 0);
                String n = tools.get(i).displayName();
                mc.fontRenderer.drawStringWithShadow(n, x + i * 50 + 24 - mc.fontRenderer.getStringWidth(n) / 2F, y + 28, 0xCCDDFF);
                alpha = 1;
            }
            int idx = tools.get(i).icon;
            mc.getTextureManager().bindTexture(ICONS);
            GlStateManager.enableBlend();
            GlStateManager.color(0, 0, 0, alpha);
            Gui.drawModalRectWithCustomSizedTexture(x + i * 50 + 16, y + 12, (idx % 16) * 16, (idx / 16) * 16, 16, 16, 256, 256);
            GlStateManager.color(1, 1, 1, alpha);
            Gui.drawModalRectWithCustomSizedTexture(x + i * 50 + 16, y + 11, (idx % 16) * 16, (idx / 16) * 16, 16, 16, 256, 256);
            GlStateManager.popMatrix();
        }
        GlStateManager.color(1, 1, 1, 1);
        GlStateManager.popMatrix();
    }
}
