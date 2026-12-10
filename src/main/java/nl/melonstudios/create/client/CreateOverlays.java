package nl.melonstudios.create.client;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import java.util.List;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import nl.melonstudios.create.block.actor.BlockChainConveyor;
import nl.melonstudios.create.init.BlockInit;
import nl.melonstudios.create.init.ItemInit;
import nl.melonstudios.create.tileentity.TileEntityFrogport;
import nl.melonstudios.create.tileentity.actor.TileEntityChainConveyor;
import org.lwjgl.opengl.GL11;

import javax.annotation.Nullable;

/**
 * Create 6's placement overlays (Outliner look, Create's colours): frogport target on a chain conveyor (green / red
 * square where the frog goes, point on the chain, dust line flying frog -> chain), chain conveyor connection preview,
 * mechanical arm input / output outlines, display link target. Logic follows Create's PackagePortTargetSelectionHandler,
 * ChainConveyorConnectionHandler, ArmInteractionPointHandler and ClickToLinkBlockItem (MIT, simibubi).
 */
@Mod.EventBusSubscriber(value = Side.CLIENT, modid = "create")
public final class CreateOverlays {
    private CreateOverlays() { }

    static final int VALID = 0x9EDE73, INVALID = 0xFF7171;          // frogport
    static final int CHAIN_OK = 0x95CD41, CHAIN_BAD = 0xEA5C2B;     // chain connection
    static final int ARM_IN = 0x7FCDE0, ARM_OUT = 0xDDC166, LINK = 0xFFCB74;

    /** frogport preview for this frame (computed in the tick, drawn in the render) */
    @Nullable private static Vec3d frogTarget;
    @Nullable private static BlockPos frogPos, frogConveyor;
    private static boolean frogValid;
    private static String lastStatus = "";

    private static ItemStack held(EntityPlayerSP p) { return p.getHeldItemMainhand(); }

    private static boolean isFrog(ItemStack s) { return s.getItem() == Item.getItemFromBlock(BlockInit.FROGPORT); }

    /** the rim point of a conveyor wheel that faces a frog, like Create's chain point */
    private static Vec3d chainPoint(World w, BlockPos conveyor, BlockPos frog) {
        TileEntity te = w.getTileEntity(conveyor);
        if (!(te instanceof TileEntityChainConveyor)) return new Vec3d(conveyor).addVector(0.5, 0.5, 0.5);
        BlockPos rel = frog.subtract(conveyor);
        return ((TileEntityChainConveyor) te).rimPoint(conveyor, rel.getX() == 0 && rel.getZ() == 0 ? 0 : TileEntityChainConveyor.dirTo(rel));
    }

    @Nullable
    private static BlockPos nearestConveyor(World w, BlockPos pos, double range) {
        BlockPos best = null;
        double bd = range * range;
        for (TileEntity te : w.loadedTileEntityList) {
            if (!(te instanceof TileEntityChainConveyor)) continue;
            double d = te.getPos().distanceSq(pos);
            if (d < bd) { bd = d; best = te.getPos(); }
        }
        return best;
    }

    private static void status(EntityPlayerSP p, String s) {
        if (s.equals(lastStatus) && p.ticksExisted % 20 != 0) return;
        lastStatus = s;
        p.sendStatusMessage(new TextComponentString(s), true);
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayerSP p = mc.player;
        frogTarget = null; frogPos = null; frogConveyor = null;
        if (p == null || mc.world == null || mc.isGamePaused()) return;
        ItemStack held = held(p);
        RayTraceResult hit = mc.objectMouseOver;
        boolean block = hit != null && hit.typeOfHit == RayTraceResult.Type.BLOCK;

        if (isFrog(held)) {
            BlockPos selected = TileEntityFrogport.selectedTarget(mc.world, held);
            if (!block) {
                if (selected != null) { frogConveyor = selected; frogTarget = new Vec3d(selected).addVector(0.5, TileEntityChainConveyor.HEIGHT, 0.5); frogValid = true; }
                return;
            }
            BlockPos pos = hit.getBlockPos();
            if (mc.world.getTileEntity(pos) instanceof TileEntityChainConveyor) {   // aiming at the chain: show the pick
                frogConveyor = pos; frogValid = true;
                frogTarget = new Vec3d(pos).addVector(0.5, TileEntityChainConveyor.HEIGHT, 0.5);
                status(p, "§7Click to make the Frogport catch on this chain");
                return;
            }
            if (!mc.world.getBlockState(pos).getBlock().isReplaceable(mc.world, pos)) pos = pos.offset(hit.sideHit);
            BlockPos conv = selected != null ? selected : nearestConveyor(mc.world, pos, TileEntityFrogport.REACH + 8);
            if (conv == null) return;   // no chain anywhere near: plain block placing, no overlay
            frogValid = TileEntityFrogport.inReach(pos, conv);
            frogPos = pos; frogConveyor = conv;
            frogTarget = chainPoint(mc.world, conv, pos);
            int c = frogValid ? VALID : INVALID;
            status(p, frogValid ? "§aValid location" : "§cToo far from the chain conveyor (max " + TileEntityFrogport.REACH + " blocks)");
            dustLine(mc.world, new Vec3d(pos).addVector(0.5, 0, 0.5), frogTarget, c);
            return;
        }

        if (held.getItem() == ItemInit.WRENCH && block) {   // Create: wrench on a frogport shows its connection
            TileEntity te = mc.world.getTileEntity(hit.getBlockPos());
            if (te instanceof TileEntityFrogport && ((TileEntityFrogport) te).conveyor != null) {
                BlockPos pos = hit.getBlockPos();
                frogValid = true; frogConveyor = ((TileEntityFrogport) te).conveyor;
                frogTarget = chainPoint(mc.world, frogConveyor, pos);
                dustLine(mc.world, new Vec3d(pos).addVector(0.5, 0, 0.5), frogTarget, VALID);
            }
            return;
        }

        BlockPos trackStart = nl.melonstudios.create.block.train.TrackRun.start(mc.world, held);
        if (trackStart != null && block) {
            nl.melonstudios.create.block.train.TrackRun.Plan plan = nl.melonstudios.create.block.train.TrackRun.plan(mc.world, p, trackStart, hit.getBlockPos(), hit.sideHit);
            if (plan.error == null) status(p, "\u00a7aValid connection - " + plan.cost + " track" + (plan.curve != null ? ", curve radius " + plan.radius : ""));
            else if (!plan.error.isEmpty()) status(p, "\u00a7c" + plan.error);
            return;
        }

        if (held.getItem() == Items.IRON_NUGGET && BlockChainConveyor.clientFirst != null) {
            BlockPos first = BlockChainConveyor.clientFirst;
            if (!(mc.world.getTileEntity(first) instanceof TileEntityChainConveyor)) {
                BlockChainConveyor.clientFirst = null;
                status(p, "Selection cleared");
                return;
            }
            if (block && mc.world.getTileEntity(hit.getBlockPos()) instanceof TileEntityChainConveyor) {
                String err = chainError(mc.world, first, hit.getBlockPos(), p, held);
                if (err == null) status(p, "§aValid connection");
                else if (!err.isEmpty()) status(p, "§c" + err);
                else status(p, "Select a second chain conveyor");
            }
        }
    }

    /** same checks as BlockChainConveyor#onBlockActivated; "" = same conveyor */
    @Nullable
    static String chainError(World w, BlockPos first, BlockPos pos, EntityPlayerSP p, ItemStack held) {
        if (first.equals(pos)) return "";
        TileEntityChainConveyor a = (TileEntityChainConveyor) w.getTileEntity(first), b = (TileEntityChainConveyor) w.getTileEntity(pos);
        if (a == null || b == null) return "The first conveyor is gone";
        if (a.links.contains(pos.subtract(first))) return "Already connected";
        double d2 = first.distanceSq(pos);
        if (d2 > TileEntityChainConveyor.MAX_LENGTH * TileEntityChainConveyor.MAX_LENGTH) return "Too far (max " + TileEntityChainConveyor.MAX_LENGTH + " blocks)";
        if (Math.abs(first.getY() - pos.getY()) * 2 > Math.sqrt(d2)) return "Too steep";
        if (a.links.size() >= 4 || b.links.size() >= 4) return "A conveyor can only take 4 chains";
        int cost = Math.max(1, (int) Math.ceil(Math.sqrt(d2) / 2));
        if (!p.capabilities.isCreativeMode && held.getCount() < cost) return "Needs " + cost + " iron nuggets";
        return null;
    }

    /** Create's animateConnection: 4 dust specks flying source -> target over 10 ticks */
    private static void dustLine(World w, Vec3d from, Vec3d to, int color) {
        float r = Math.max(0.001F, (color >> 16 & 255) / 255F), g = (color >> 8 & 255) / 255F, b = (color & 255) / 255F;
        double total = 10, segs = 4, step = total / segs;
        long t = Minecraft.getMinecraft().world.getTotalWorldTime();
        for (int i = 0; i < segs; i++) {
            double k = ((t / 3.0) % step + i * step) / total;
            Vec3d v = from.add(to.subtract(from).scale(k));
            w.spawnParticle(EnumParticleTypes.REDSTONE, v.x, v.y, v.z, r, g, b);
        }
    }

    // ---------------------------------------------------------------- render

    @SubscribeEvent
    public static void render(RenderWorldLastEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayerSP p = mc.player;
        if (p == null || mc.world == null) return;
        ItemStack held = held(p);
        boolean frog = frogTarget != null;
        boolean chain = held.getItem() == Items.IRON_NUGGET && BlockChainConveyor.clientFirst != null;
        boolean arm = held.getItem() == Item.getItemFromBlock(BlockInit.MECHANICAL_ARM) && held.hasTagCompound();
        boolean link = held.getItem() == Item.getItemFromBlock(BlockInit.DISPLAY_LINK) && held.hasTagCompound() && held.getTagCompound().hasKey("Target");
        BlockPos trackStart = nl.melonstudios.create.block.train.TrackRun.start(mc.world, held);
        boolean glue = held.getItem() instanceof nl.melonstudios.create.item.ItemGlue;
        if (!frog && !chain && !arm && !link && !glue && trackStart == null) return;

        Entity cam = mc.getRenderViewEntity();
        if (cam == null) return;
        float pt = event.getPartialTicks();
        GlStateManager.pushMatrix();
        GlStateManager.translate(-(cam.lastTickPosX + (cam.posX - cam.lastTickPosX) * pt),
                -(cam.lastTickPosY + (cam.posY - cam.lastTickPosY) * pt), -(cam.lastTickPosZ + (cam.posZ - cam.lastTickPosZ) * pt));
        GlStateManager.disableTexture2D();
        GlStateManager.disableLighting();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        GlStateManager.depthMask(false);

        if (frog) renderFrog(mc);
        if (trackStart != null) renderTrack(mc, p, trackStart);
        if (glue) renderGlue(mc, p, held);
        if (chain) renderChain(mc, p, held);
        if (arm) {
            NBTTagList list = held.getTagCompound().getTagList("ArmPoints", 10);
            for (int i = 0; i < list.tagCount(); i++) {
                NBTTagCompound t = list.getCompoundTagAt(i);
                BlockPos pos = BlockPos.fromLong(t.getLong("Pos"));
                IBlockState st = mc.world.getBlockState(pos);
                box(st.getBoundingBox(mc.world, pos).offset(pos), t.getBoolean("Output") ? ARM_OUT : ARM_IN, 2.5F);
            }
        }
        if (link) {
            BlockPos pos = BlockPos.fromLong(held.getTagCompound().getLong("Target"));
            box(mc.world.getBlockState(pos).getBoundingBox(mc.world, pos).offset(pos), LINK, 2.5F);
        }

        GlStateManager.depthMask(true);
        GlStateManager.glLineWidth(1F);
        GlStateManager.enableTexture2D();
        GlStateManager.disableBlend();
        GlStateManager.enableLighting();
        GlStateManager.popMatrix();
    }

    private static void renderFrog(Minecraft mc) {
        int c = frogValid ? VALID : INVALID;
        Vec3d t = frogTarget;
        double s = 0.1;   // Create's chunky 1/5 line-width point
        box(new AxisAlignedBB(t.x - s, t.y - s, t.z - s, t.x + s, t.y + s, t.z + s), c, 4F);
        if (frogPos != null) {   // flat square where the frog will stand (Create: AABB(pos).contract(0,1,0).deflate(.125,0,.125))
            box(new AxisAlignedBB(frogPos.getX() + 0.125, frogPos.getY(), frogPos.getZ() + 0.125,
                    frogPos.getX() + 0.875, frogPos.getY() + 0.002, frogPos.getZ() + 0.875), c, 2F);
        }
        if (frogConveyor != null) ring(frogConveyor, c);
    }

    /** Create's TrackPlacement preview: the start highlighted, the run to be laid green (or red with the reason) */
    private static void renderTrack(Minecraft mc, EntityPlayerSP p, BlockPos start) {
        box(new AxisAlignedBB(start).setMaxY(start.getY() + 4 / 16.0), 0xFFFFFF, 2.5F);
        RayTraceResult hit = mc.objectMouseOver;
        if (hit == null || hit.typeOfHit != RayTraceResult.Type.BLOCK) return;
        nl.melonstudios.create.block.train.TrackRun.Plan plan = nl.melonstudios.create.block.train.TrackRun.plan(mc.world, p, start, hit.getBlockPos(), hit.sideHit);
        if (plan.error != null && plan.error.isEmpty()) return;
        int c = plan.error == null ? CHAIN_OK : CHAIN_BAD;
        double off = 0.5 - 4.5 / 16;   // rails ~4.5px either side of the centre, like Create's ghost rails
        for (BlockPos cell : plan.cells) {
            box(new AxisAlignedBB(cell).setMaxY(cell.getY() + 2 / 16.0).shrink(1 / 16.0), c, 2F);
            double y = cell.getY() + 3 / 16.0;
            Vec3d a, b;
            for (int side = -1; side <= 1; side += 2) {
                if (plan.axis == net.minecraft.util.EnumFacing.Axis.X) {
                    a = new Vec3d(cell.getX(), y, cell.getZ() + 0.5 + side * off); b = a.addVector(1, 0, 0);
                } else {
                    a = new Vec3d(cell.getX() + 0.5 + side * off, y, cell.getZ()); b = a.addVector(0, 0, 1);
                }
                GlStateManager.glLineWidth(4F);
                line(a, b, c);
            }
        }
        if (plan.curve != null) {   // Create 6 curve placement: ghost rails along the bezier/arc, end cell marked
            List<Vec3d> arc = plan.arc;
            GlStateManager.glLineWidth(4F);
            for (int side = -1; side <= 1; side += 2) {
                for (int i = 1; i < arc.size(); i++) {
                    Vec3d a0 = arc.get(i - 1), b0 = arc.get(i);
                    Vec3d t = b0.subtract(a0).normalize();
                    Vec3d n = new Vec3d(-t.z * off * side, 3 / 16.0 - 0.5, t.x * off * side);
                    line(a0.add(n), b0.add(n), c);
                }
            }
            for (int i = 0; i < arc.size(); i += 2) {   // ties
                Vec3d m = arc.get(i), t = arc.get(Math.min(arc.size() - 1, i + 1)).subtract(arc.get(Math.max(0, i - 1))).normalize();
                Vec3d n = new Vec3d(-t.z * 0.45, 0, t.x * 0.45);
                GlStateManager.glLineWidth(2F);
                line(m.add(n).addVector(0, 2 / 16.0 - 0.5, 0), m.subtract(n).addVector(0, 2 / 16.0 - 0.5, 0), c);
            }
            box(new AxisAlignedBB(plan.end).setMaxY(plan.end.getY() + 2 / 16.0).shrink(1 / 16.0), c, 2.5F);
        }
    }

    static final int GLUE = 0xB5F2B5, GLUE_SEL = 0x68C586, GLUE_BAD = 0xFF5D6C;

    /** Create 6 SuperGlueSelectionHandler look: every glue box near you outlined, the box being dragged from the first corner */
    private static void renderGlue(Minecraft mc, EntityPlayerSP p, ItemStack held) {
        RayTraceResult hit = mc.objectMouseOver;
        BlockPos look = hit != null && hit.typeOfHit == RayTraceResult.Type.BLOCK ? hit.getBlockPos() : null;
        for (nl.melonstudios.create.entity.EntityGlueBox g : nl.melonstudios.create.entity.EntityGlueBox.all(mc.world)) {
            if (g.getDistanceSq(p) > 64 * 64) continue;
            boolean hover = look != null && g.contains(look) && nl.melonstudios.create.item.ItemGlue.first(held) == null;
            box(g.box().grow(1 / 64.0), hover ? 0xFFFFFF : GLUE, hover ? 3F : 2F);
        }
        BlockPos first = nl.melonstudios.create.item.ItemGlue.first(held);
        if (first == null) return;
        BlockPos to = look != null ? look : first;
        String err = nl.melonstudios.create.item.ItemGlue.boxError(first, to);
        AxisAlignedBB bb = new AxisAlignedBB(first).union(new AxisAlignedBB(to)).grow(1 / 32.0);
        box(bb, err == null ? GLUE_SEL : GLUE_BAD, 3F);
        status(p, err == null ? "\u00a7aGlue " + (int) Math.round(bb.maxX - bb.minX) + "x" + (int) Math.round(bb.maxY - bb.minY) + "x"
                + (int) Math.round(bb.maxZ - bb.minZ) + " - right-click to confirm" : "\u00a7c" + err);
    }

    private static void renderChain(Minecraft mc, EntityPlayerSP p, ItemStack held) {
        BlockPos first = BlockChainConveyor.clientFirst;
        RayTraceResult hit = mc.objectMouseOver;
        BlockPos pos = hit != null && hit.typeOfHit == RayTraceResult.Type.BLOCK ? hit.getBlockPos() : null;
        if (pos == null || pos.equals(first) || !(mc.world.getTileEntity(pos) instanceof TileEntityChainConveyor)) {
            ring(first, 0xFFFFFF);
            return;
        }
        int c = chainError(mc.world, first, pos, p, held) == null ? CHAIN_OK : CHAIN_BAD;
        ring(first, c);
        ring(pos, c);
        Vec3d from = new Vec3d(pos).addVector(0.5, 0.5, 0.5), to = new Vec3d(first).addVector(0.5, 0.5, 0.5);
        Vec3d diff = from.subtract(to);
        if (diff.lengthVector() < 1) return;
        from = from.subtract(diff.normalize().scale(0.5));
        to = to.add(diff.normalize().scale(0.5));
        Vec3d n = diff.crossProduct(new Vec3d(0, 1, 0));
        n = n.lengthSquared() < 1e-6 ? new Vec3d(0.875, 0, 0) : n.normalize().scale(0.875);
        GlStateManager.glLineWidth(3F);
        line(from.add(n), to.add(n), c);
        line(from.subtract(n), to.subtract(n), c);
    }

    /** Create's highlightConveyor: two octagons (radius 1.25) round the wheel */
    private static void ring(BlockPos pos, int color) {
        GlStateManager.glLineWidth(3F);
        for (int y = 0; y < 2; y++) {
            double h = pos.getY() + 0.125 + y * 0.75;
            for (int i = 0; i < 8; i++) {
                double a0 = Math.toRadians(-22.5 + i * 45), a1 = Math.toRadians(22.5 + i * 45);
                line(new Vec3d(pos.getX() + 0.5 + 1.25 * Math.sin(a0), h, pos.getZ() + 0.5 + 1.25 * Math.cos(a0)),
                        new Vec3d(pos.getX() + 0.5 + 1.25 * Math.sin(a1), h, pos.getZ() + 0.5 + 1.25 * Math.cos(a1)), color);
            }
        }
    }

    private static void box(AxisAlignedBB bb, int color, float width) {
        GlStateManager.glLineWidth(width);
        RenderGlobal.drawSelectionBoundingBox(bb.grow(0.002), (color >> 16 & 255) / 255F, (color >> 8 & 255) / 255F, (color & 255) / 255F, 1F);
    }

    private static void line(Vec3d a, Vec3d b, int color) {
        BufferBuilder buf = Tessellator.getInstance().getBuffer();
        buf.begin(GL11.GL_LINES, DefaultVertexFormats.POSITION_COLOR);
        int r = color >> 16 & 255, g = color >> 8 & 255, bl = color & 255;
        buf.pos(a.x, a.y, a.z).color(r, g, bl, 255).endVertex();
        buf.pos(b.x, b.y, b.z).color(r, g, bl, 255).endVertex();
        Tessellator.getInstance().draw();
    }
}
