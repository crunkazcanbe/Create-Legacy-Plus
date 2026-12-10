package nl.melonstudios.create.loconautics;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagLong;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.*;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.opengl.GL11;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Loconautics panel binding (controls/panel/*, upstream 12-09: LinkBoundBlockItem, PanelTarget(s), binding lines):
 * a Gauge Button / Lever / Switch is bound to targets before (or after) it goes on a dashboard: sneak + right-click a
 * headlight, small combustion engine, transmission, firebox or safety valve with the part in hand (again = unbind,
 * sneak + right-click air = clear). Placed, the part drives every bound target with its own signal: headlights on/off,
 * engine run/stop, transmission reverse, firebox banked, valve blow-off. Range 64 blocks, same dimension; targets may
 * ride a physics car. Holding a bound part (or looking at a placed one with goggles) draws the binding lines with a cube
 * on every bound block.
 */
public final class Panels {
    private Panels() { }

    public static final int RANGE = 64;

    /** a block a panel part can drive */
    public interface Target { void panelSignal(World w, BlockPos pos, int power); }

    static List<BlockPos> read(@Nullable NBTTagCompound t) {
        List<BlockPos> out = new ArrayList<>();
        if (t == null) return out;
        NBTTagList l = t.getTagList("Targets", 4);
        for (int i = 0; i < l.tagCount(); i++) out.add(BlockPos.fromLong(((NBTTagLong) l.get(i)).getLong()));
        return out;
    }

    static void write(NBTTagCompound t, List<BlockPos> targets) {
        NBTTagList l = new NBTTagList();
        for (BlockPos p : targets) l.appendTag(new NBTTagLong(p.toLong()));
        t.setTag("Targets", l);
    }

    static boolean targetable(World w, BlockPos p) { return w.getBlockState(p).getBlock() instanceof Target; }

    /** the placed part: its bound targets */
    public static class PartTE extends TileEntity {
        public final List<BlockPos> targets = new ArrayList<>();
        int last = -1;

        void drive(int power) {
            if (power == this.last || this.world.isRemote) return;
            this.last = power;
            Vec3d me = LocoPhysInit.worldPos(this.world, this.pos, false);
            for (BlockPos p : this.targets) {
                if (LocoPhysInit.worldPos(this.world, p, false).squareDistanceTo(me) > RANGE * RANGE) continue;
                IBlockState s = this.world.getBlockState(p);
                if (s.getBlock() instanceof Target) ((Target) s.getBlock()).panelSignal(this.world, p, power);
            }
        }

        @Override public NBTTagCompound writeToNBT(NBTTagCompound t) { super.writeToNBT(t); write(t, this.targets); return t; }
        @Override public void readFromNBT(NBTTagCompound t) { super.readFromNBT(t); this.targets.clear(); this.targets.addAll(read(t)); }
        @Override public NBTTagCompound getUpdateTag() { return this.writeToNBT(new NBTTagCompound()); }
        @Nullable @Override public net.minecraft.network.play.server.SPacketUpdateTileEntity getUpdatePacket() { return new net.minecraft.network.play.server.SPacketUpdateTileEntity(this.pos, 0, this.getUpdateTag()); }
        @Override public void onDataPacket(net.minecraft.network.NetworkManager n, net.minecraft.network.play.server.SPacketUpdateTileEntity p) { this.readFromNBT(p.getNbtCompound()); }
        @Override public boolean shouldRefresh(World w, BlockPos p, IBlockState o, IBlockState n) { return o.getBlock() != n.getBlock(); }
    }

    /** called by the part blocks after their POWERED state changed */
    static void changed(World w, BlockPos pos, boolean powered) {
        TileEntity te = w.getTileEntity(pos);
        if (te instanceof PartTE) ((PartTE) te).drive(powered ? 15 : 0);
    }

    /** the part's item: binds targets (LinkBoundBlockItem), carries them onto the placed part */
    public static class PartItem extends ItemBlock {
        public PartItem(Block b) { super(b); this.setRegistryName(b.getRegistryName()); }

        @Override
        public EnumActionResult onItemUse(EntityPlayer p, World w, BlockPos pos, EnumHand hand, EnumFacing f, float hx, float hy, float hz) {
            ItemStack st = p.getHeldItem(hand);
            if (p.isSneaking() && targetable(w, pos)) {
                if (w.isRemote) return EnumActionResult.SUCCESS;
                NBTTagCompound t = st.hasTagCompound() ? st.getTagCompound() : new NBTTagCompound();
                List<BlockPos> l = read(t);
                BlockPos k = pos.toImmutable();
                boolean added = !l.remove(k);
                if (added) l.add(k);
                write(t, l); st.setTagCompound(t);
                p.sendStatusMessage(new TextComponentString((added ? TextFormatting.GREEN + "Bound to " : TextFormatting.GOLD + "Unbound ")
                        + w.getBlockState(pos).getBlock().getLocalizedName() + TextFormatting.GRAY + " (" + l.size() + " target" + (l.size() == 1 ? "" : "s") + ")"), true);
                return EnumActionResult.SUCCESS;
            }
            return super.onItemUse(p, w, pos, hand, f, hx, hy, hz);
        }

        @Override
        public ActionResult<ItemStack> onItemRightClick(World w, EntityPlayer p, EnumHand hand) {
            ItemStack st = p.getHeldItem(hand);
            if (p.isSneaking() && st.hasTagCompound()) {
                st.setTagCompound(null);
                if (!w.isRemote) p.sendStatusMessage(new TextComponentString(TextFormatting.GOLD + "Bindings cleared"), true);
                return new ActionResult<>(EnumActionResult.SUCCESS, st);
            }
            return super.onItemRightClick(w, p, hand);
        }

        @Override
        public boolean placeBlockAt(ItemStack st, EntityPlayer p, World w, BlockPos pos, EnumFacing side, float hx, float hy, float hz, IBlockState ns) {
            if (!super.placeBlockAt(st, p, w, pos, side, hx, hy, hz, ns)) return false;
            TileEntity te = w.getTileEntity(pos);
            if (te instanceof PartTE) { ((PartTE) te).targets.clear(); ((PartTE) te).targets.addAll(read(st.getTagCompound())); te.markDirty(); }
            return true;
        }

        @Override
        public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) {
            super.addInformation(st, w, tip, f);
            List<BlockPos> l = read(st.getTagCompound());
            tip.add(TextFormatting.GRAY + (l.isEmpty() ? "Sneak + right-click a headlight / engine / transmission / firebox / valve to bind" : "Bound to " + l.size() + " target" + (l.size() == 1 ? "" : "s")));
            for (BlockPos p : l) tip.add(TextFormatting.DARK_GRAY + " " + p.getX() + " " + p.getY() + " " + p.getZ());
            tip.add(TextFormatting.DARK_GRAY + "Sneak + right-click air: clear. Works on dashboards, range " + RANGE);
        }
    }

    // ------------------------------------------------------------------ client: binding lines (PanelTargets / binding line renderer)
    @Mod.EventBusSubscriber(value = Side.CLIENT, modid = "create")
    @SideOnly(Side.CLIENT)
    public static final class Lines {
        private Lines() { }

        @SubscribeEvent
        public static void render(RenderWorldLastEvent e) {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc.player == null || mc.world == null) return;
            Vec3d from = null; List<BlockPos> targets = null;
            ItemStack held = mc.player.getHeldItemMainhand();
            if (held.getItem() instanceof PartItem && held.hasTagCompound()) {
                targets = read(held.getTagCompound());
                from = mc.player.getPositionEyes(e.getPartialTicks()).add(mc.player.getLookVec().scale(0.6)).subtract(0, 0.3, 0);
            } else if (mc.objectMouseOver != null && mc.objectMouseOver.typeOfHit == RayTraceResult.Type.BLOCK
                    && mc.player.getItemStackFromSlot(net.minecraft.inventory.EntityEquipmentSlot.HEAD).getItem() instanceof nl.melonstudios.create.item.ItemGoggles) {
                TileEntity te = mc.world.getTileEntity(mc.objectMouseOver.getBlockPos());
                if (te instanceof PartTE) { targets = ((PartTE) te).targets; from = LocoPhysInit.worldPos(mc.world, te.getPos(), true); }
            }
            if (targets == null || targets.isEmpty()) return;
            net.minecraft.entity.Entity cam = mc.getRenderViewEntity();
            float pt = e.getPartialTicks();
            double cx = cam.lastTickPosX + (cam.posX - cam.lastTickPosX) * pt, cy = cam.lastTickPosY + (cam.posY - cam.lastTickPosY) * pt, cz = cam.lastTickPosZ + (cam.posZ - cam.lastTickPosZ) * pt;
            GlStateManager.pushMatrix();
            GlStateManager.disableTexture2D(); GlStateManager.disableLighting(); GlStateManager.disableDepth();
            GlStateManager.glLineWidth(2.5f);
            Tessellator t = Tessellator.getInstance(); BufferBuilder bb = t.getBuffer();
            bb.begin(GL11.GL_LINES, DefaultVertexFormats.POSITION_COLOR);
            for (BlockPos p : targets) {
                Vec3d to = LocoPhysInit.worldPos(mc.world, p, true);
                boolean ok = to.squareDistanceTo(from) <= RANGE * RANGE && targetable(mc.world, p);
                float r = ok ? 0.35f : 1f, g = ok ? 0.85f : 0.3f, b = ok ? 1f : 0.3f;
                bb.pos(from.x - cx, from.y - cy, from.z - cz).color(r, g, b, 1f).endVertex();
                bb.pos(to.x - cx, to.y - cy, to.z - cz).color(r, g, b, 1f).endVertex();
                double s = 0.52;   // cube on the bound block
                double[][] c = {{-s, -s, -s}, {s, -s, -s}, {s, -s, s}, {-s, -s, s}, {-s, s, -s}, {s, s, -s}, {s, s, s}, {-s, s, s}};
                int[][] edges = {{0, 1}, {1, 2}, {2, 3}, {3, 0}, {4, 5}, {5, 6}, {6, 7}, {7, 4}, {0, 4}, {1, 5}, {2, 6}, {3, 7}};
                for (int[] ed : edges) {
                    bb.pos(to.x + c[ed[0]][0] - cx, to.y + c[ed[0]][1] - cy, to.z + c[ed[0]][2] - cz).color(r, g, b, 1f).endVertex();
                    bb.pos(to.x + c[ed[1]][0] - cx, to.y + c[ed[1]][1] - cy, to.z + c[ed[1]][2] - cz).color(r, g, b, 1f).endVertex();
                }
            }
            t.draw();
            GlStateManager.enableDepth(); GlStateManager.enableLighting(); GlStateManager.enableTexture2D();
            GlStateManager.popMatrix();
        }
    }
}
