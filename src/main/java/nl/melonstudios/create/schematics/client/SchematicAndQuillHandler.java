package nl.melonstudios.create.schematics.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.gen.structure.template.Template;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.CreateLegacy;
import nl.melonstudios.create.init.ItemInit;
import nl.melonstudios.create.schematics.Schematic;

import javax.annotation.Nullable;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;

/**
 * Create's SchematicAndQuillHandler + SchematicExport (MIT, simibubi/Create): R-Click two corners (hold Ctrl to pick a
 * spot in mid-air, Ctrl-scroll for the distance), Ctrl-scroll a face of the box to grow/shrink it, R-Click again to name
 * and save it to schematics/[name].nbt; Shift-R-Click drops the selection.
 */
@SideOnly(Side.CLIENT)
public final class SchematicAndQuillHandler {
    public static BlockPos firstPos, secondPos;
    private static BlockPos selectedPos;
    private static EnumFacing selectedFace;
    private static int range = 10;

    private SchematicAndQuillHandler() { }

    static boolean isActive() {
        Minecraft mc = Minecraft.getMinecraft();
        return mc.world != null && mc.player != null && mc.currentScreen == null && mc.player.getHeldItemMainhand().getItem() == ItemInit.SCHEMATIC_AND_QUILL;
    }

    private static void status(String key, Object... args) {
        Minecraft.getMinecraft().player.sendStatusMessage(new TextComponentString(I18n.format(key, args)), true);
    }

    public static boolean mouseScrolled(int delta) {
        if (!isActive() || !SchematicKeys.ctrlDown()) return false;
        if (secondPos == null) range = MathHelper.clamp(range + delta, 1, 100);
        if (selectedFace == null) return true;

        AxisAlignedBB bb = new AxisAlignedBB(firstPos, secondPos);
        Vec3d cam = SchematicRender.camera(1);
        if (bb.contains(cam)) delta *= -1;
        int x = selectedFace.getFrontOffsetX() * delta, y = selectedFace.getFrontOffsetY() * delta, z = selectedFace.getFrontOffsetZ() * delta;
        int step = selectedFace.getAxisDirection().getOffset();
        if (selectedFace.getAxisDirection() == EnumFacing.AxisDirection.NEGATIVE) bb = bb.offset(-x, -y, -z);
        double maxX = Math.max(bb.maxX - x * step, bb.minX), maxY = Math.max(bb.maxY - y * step, bb.minY), maxZ = Math.max(bb.maxZ - z * step, bb.minZ);
        bb = new AxisAlignedBB(bb.minX, bb.minY, bb.minZ, maxX, maxY, maxZ);
        firstPos = new BlockPos(bb.minX, bb.minY, bb.minZ);
        secondPos = new BlockPos(bb.maxX, bb.maxY, bb.maxZ);
        status("create.schematicAndQuill.dimensions", (int) (bb.maxX - bb.minX) + 1, (int) (bb.maxY - bb.minY) + 1, (int) (bb.maxZ - bb.minZ) + 1);
        return true;
    }

    public static boolean onRightClick() {
        if (!isActive()) return false;
        EntityPlayerSP player = Minecraft.getMinecraft().player;
        if (player.isSneaking()) {
            discard();
            return true;
        }
        if (secondPos != null) {
            Minecraft.getMinecraft().displayGuiScreen(new GuiSchematicPrompt());
            return true;
        }
        if (selectedPos == null) {
            status("create.schematicAndQuill.noTarget");
            return true;
        }
        if (firstPos != null) {
            secondPos = selectedPos;
            status("create.schematicAndQuill.secondPos");
            return true;
        }
        firstPos = selectedPos;
        status("create.schematicAndQuill.firstPos");
        return true;
    }

    public static void discard() {
        firstPos = secondPos = null;
        status("create.schematicAndQuill.abort");
    }

    public static void tick() {
        if (!isActive()) return;
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayerSP player = mc.player;
        if (SchematicKeys.down(SchematicKeys.ACTIVATE_TOOL)) {
            Vec3d v = player.getPositionEyes(1).add(player.getLookVec().scale(range));
            selectedPos = new BlockPos(v);
        } else {
            RayTraceResult trace = player.rayTrace(75, 1);
            if (trace != null && trace.typeOfHit == RayTraceResult.Type.BLOCK) {
                BlockPos hit = trace.getBlockPos();
                boolean replaceable = mc.world.getBlockState(hit).getBlock().isReplaceable(mc.world, hit);
                if (trace.sideHit.getAxis().isVertical() && !replaceable) hit = hit.offset(trace.sideHit);
                selectedPos = hit;
            } else selectedPos = null;
        }

        selectedFace = null;
        if (secondPos != null) {
            AxisAlignedBB bb = new AxisAlignedBB(firstPos, secondPos).expand(1, 1, 1).grow(.45F);
            Vec3d cam = player.getPositionEyes(1);
            boolean inside = bb.contains(cam);
            SchematicRender.Trace r = SchematicRender.rayTraceUntil(cam, cam.add(player.getLookVec().scale(70)),
                    p -> inside ^ bb.contains(SchematicRender.center(p)));
            selectedFace = r == null ? null : inside ? r.facing.getOpposite() : r.facing;
        }
    }

    @Nullable
    private static AxisAlignedBB currentBox() {
        if (secondPos == null) {
            if (firstPos == null) return selectedPos == null ? null : new AxisAlignedBB(selectedPos);
            return selectedPos == null ? new AxisAlignedBB(firstPos) : new AxisAlignedBB(firstPos, selectedPos).expand(1, 1, 1);
        }
        return new AxisAlignedBB(firstPos, secondPos).expand(1, 1, 1);
    }

    public static void render(float pt) {
        if (!isActive()) return;
        AxisAlignedBB box = currentBox();
        if (box == null) return;
        Vec3d cam = SchematicRender.camera(pt);
        GlStateManager.pushMatrix();
        GlStateManager.translate(-cam.x, -cam.y, -cam.z);
        SchematicRender.outline(box.grow(1 / 128D), SchematicRender.BLUE, true, selectedFace, SchematicKeys.ctrlDown());
        GlStateManager.popMatrix();
    }

    /** Create's SchematicExport.saveSchematic: blocks (no air) + entities, structure voids kept as "clear this spot" */
    public static void saveSchematic(String name) {
        Minecraft mc = Minecraft.getMinecraft();
        if (firstPos == null || secondPos == null) return;
        try {
            BlockPos origin = new BlockPos(Math.min(firstPos.getX(), secondPos.getX()), Math.min(firstPos.getY(), secondPos.getY()), Math.min(firstPos.getZ(), secondPos.getZ()));
            BlockPos size = new BlockPos(Math.abs(firstPos.getX() - secondPos.getX()) + 1, Math.abs(firstPos.getY() - secondPos.getY()) + 1, Math.abs(firstPos.getZ() - secondPos.getZ()) + 1);
            Template t = new Template();
            t.takeBlocksFromWorld(mc.world, origin, size, true, Blocks.AIR);
            t.setAuthor(mc.player.getName());
            NBTTagCompound nbt = t.writeToNBT(new NBTTagCompound());
            String air = String.valueOf(Blocks.AIR.getRegistryName()), voidName = String.valueOf(Blocks.STRUCTURE_VOID.getRegistryName());
            NBTTagList palette = nbt.getTagList("palette", 10);
            for (int i = 0; i < palette.tagCount(); i++)
                if (voidName.equals(palette.getCompoundTagAt(i).getString("Name"))) palette.getCompoundTagAt(i).setString("Name", air);

            if (!Schematic.SCHEMATICS_DIR.isDirectory() && !Schematic.SCHEMATICS_DIR.mkdirs()) throw new java.io.IOException("cannot create " + Schematic.SCHEMATICS_DIR);
            String base = name.trim().isEmpty() ? I18n.format("create.schematicAndQuill.fallbackName") : name.trim();
            base = base.replaceAll("[^A-Za-z0-9 _\\-.]", "_");
            if (base.endsWith(".nbt")) base = base.substring(0, base.length() - 4);
            File file = new File(Schematic.SCHEMATICS_DIR, base + ".nbt");
            for (int i = 2; file.exists(); i++) file = new File(Schematic.SCHEMATICS_DIR, base + "_" + i + ".nbt");
            try (OutputStream out = new FileOutputStream(file)) {
                CompressedStreamTools.writeCompressed(nbt, out);
            }
            status("create.schematicAndQuill.saved", file.getName());
            firstPos = secondPos = null;
        } catch (Exception e) {
            CreateLegacy.logger.error("Failed to save schematic", e);
            mc.player.sendStatusMessage(new TextComponentString(TextFormatting.RED + I18n.format("create.schematicAndQuill.failed")), true);
        }
    }
}
