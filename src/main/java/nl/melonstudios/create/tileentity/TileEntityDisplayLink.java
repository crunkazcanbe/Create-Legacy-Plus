package nl.melonstudios.create.tileentity;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import nl.melonstudios.create.block.BlockDisplayLink;
import nl.melonstudios.create.init.BlockInit;

import javax.annotation.Nullable;
import java.util.List;

public class TileEntityDisplayLink extends TileEntity implements ITickable {
    @Nullable public BlockPos target;
    private String last = "";
    /** factory gauges connected to this link: it shows their status instead (Create's FactoryGaugeDisplaySource) */
    public final nl.melonstudios.create.legacyplus.FactoryPanels.Support panelSupport = new nl.melonstudios.create.legacyplus.FactoryPanels.Support();

    /** a connected gauge changed: rewrite on the next update */
    public void refresh() { this.last = ""; }

    /** two gauges per board row (top|bottom line), going down the board */
    private void writeGauges(boolean nixie) {
        List<String> rows = nl.melonstudios.create.legacyplus.FactoryPanels.displayRows(this.world, this.panelSupport);
        String all = String.join("|", rows);
        if (all.equals(this.last)) return;
        this.last = all;
        for (int k = 0; k * 2 < Math.max(1, rows.size()); k++) {
            BlockPos row = this.target.down(k);
            boolean board = this.world.getBlockState(row).getBlock() == BlockInit.DISPLAY_BOARD;
            if (!(k == 0 && nixie) && !board) break;
            String text = (2 * k < rows.size() ? rows.get(2 * k) : "") + "|" + (2 * k + 1 < rows.size() ? rows.get(2 * k + 1) : "");
            if (nixie) { nl.melonstudios.create.bitsnbobs.Nixie.writeRow(this.world, row, text); break; }
            TileEntityFlapDisplay.writeRow(this.world, row, text);
        }
    }

    @Nullable
    public static BlockPos nearestBoard(World w, BlockPos pos) {
        BlockPos best = null; double bd = Double.MAX_VALUE;
        for (BlockPos p : BlockPos.getAllInBoxMutable(pos.add(-16, -8, -16), pos.add(16, 8, 16))) {
            if (w.getBlockState(p).getBlock() != BlockInit.DISPLAY_BOARD && !(w.getBlockState(p).getBlock() instanceof nl.melonstudios.create.bitsnbobs.Nixie.NixieBlock)) continue;
            double d = p.distanceSq(pos);
            if (d < bd) { bd = d; best = p.toImmutable(); }
        }
        return best;
    }

    private static String compact(long n) {
        return n >= 1000000 ? (n / 100000) / 10.0 + "M" : n >= 10000 ? (n / 1000) + "K" : String.valueOf(n);
    }

    /** add-ons: display sources for any block (also ones without a tile entity); null = not theirs */
    public interface Source { @javax.annotation.Nullable String read(net.minecraft.world.World world, BlockPos src, TileEntityDisplayLink link); }
    public static final java.util.List<Source> EXTRA = new java.util.ArrayList<>();

    /** what the block we sit on has to say: "TOP|BOTTOM" */
    private String read() {
        EnumFacing f = this.world.getBlockState(this.pos).getValue(BlockDisplayLink.FACING);
        BlockPos src = this.pos.offset(f.getOpposite());
        for (Source x : EXTRA) { String t = x.read(this.world, src, this); if (t != null) return t; }
        TileEntity te = this.world.getTileEntity(src);
        if (te instanceof IDisplaySource) return ((IDisplaySource) te).displayText();
        if (te instanceof TileEntityNixieTube && ((TileEntityNixieTube) te).text != null) return ((TileEntityNixieTube) te).text + "|";
        if (te instanceof nl.melonstudios.create.tileentity.train.TileEntityTrainStation) {
            String name = nl.melonstudios.create.logistics.StockNetworks.signText(this.world, src, "STATION");
            // departure-board rows (Create's station source): destination left, time right-aligned at the board end
            boolean here = ((nl.melonstudios.create.tileentity.train.TileEntityTrainStation) te).trainHere();
            return name + "\t" + clock(this.world, 15) + "|" + (here ? "TRAIN HERE\tNOW" : "ON THE WAY\tSOON");
        }
        if (te instanceof TileEntityKinetic) return "SPEED|" + Math.round(Math.abs(((TileEntityKinetic) te).getSpeed())) + " RPM";
        if (te != null && te.hasCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, f)) {
            IFluidHandler h = te.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, f);
            long amt = 0; String name = "EMPTY";
            for (IFluidTankProperties p : h.getTankProperties()) {
                FluidStack fs = p.getContents();
                if (fs != null && fs.amount > 0) { amt += fs.amount; name = fs.getLocalizedName(); }
            }
            return name + "|" + compact(amt) + " MB";
        }
        if (te != null && te.hasCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, f)) {
            IItemHandler h = te.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, f);
            long n = 0; int used = 0;
            for (int i = 0; i < h.getSlots(); i++) { ItemStack s = h.getStackInSlot(i); if (!s.isEmpty()) { n += s.getCount(); used++; } }
            return "ITEMS " + compact(n) + "|" + used + "/" + h.getSlots() + " SLOTS";
        }
        return "TIME|" + clock(this.world, 1);
    }

    /** game clock as HH:MM, minutes rounded down to 'step' (a departure time should not flip every second) */
    private static String clock(World w, int step) {
        long t = (w.getWorldTime() + 6000) % 24000;   // 0 = midnight
        return String.format("%02d:%02d", t / 1000, (t % 1000) * 60 / 1000 / step * step);
    }

    @Override
    public void update() {
        if (this.world.isRemote || this.target == null || this.world.getTotalWorldTime() % 20 != 0) return;
        if (this.world.isBlockPowered(this.pos)) return;                 // Create: redstone pauses a link
        boolean nixie = this.world.getBlockState(this.target).getBlock() instanceof nl.melonstudios.create.bitsnbobs.Nixie.NixieBlock;   // Bits 'n' Bobs
        if (!nixie && this.world.getBlockState(this.target).getBlock() != BlockInit.DISPLAY_BOARD) return;
        if (!this.panelSupport.panels.isEmpty()) { this.writeGauges(nixie); return; }
        String now = this.read();
        if (now.equals(this.last)) return;
        this.last = now;
        if (nixie) nl.melonstudios.create.bitsnbobs.Nixie.writeRow(this.world, this.target, now.replace('\t', ' '));
        else TileEntityFlapDisplay.writeRow(this.world, this.target, now);
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) { super.writeToNBT(nbt); if (this.target != null) nbt.setLong("Target", this.target.toLong()); this.panelSupport.write(nbt); return nbt; }

    @Override
    public void readFromNBT(NBTTagCompound nbt) { super.readFromNBT(nbt); this.target = nbt.hasKey("Target") ? BlockPos.fromLong(nbt.getLong("Target")) : null; this.panelSupport.read(nbt); }
}
