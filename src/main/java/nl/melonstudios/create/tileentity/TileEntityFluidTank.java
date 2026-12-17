package nl.melonstudios.create.tileentity;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.FluidTankProperties;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/** One block of a fluid tank column. The capability works on the whole column: fill bottom-up, drain top-down. */
public class TileEntityFluidTank extends TileEntity implements net.minecraft.util.ITickable {
    public static final int CAPACITY = 8000;
    public final FluidTank tank = new FluidTank(CAPACITY) {
        @Override
        protected void onContentsChanged() { TileEntityFluidTank.this.changed(); }
    };
    private final IFluidHandler column = new ColumnHandler();

    private void changed() {
        this.markDirty();
        if (this.world != null && !this.world.isRemote) {
            IBlockState s = this.world.getBlockState(this.pos);
            this.world.notifyBlockUpdate(this.pos, s, s, 3);
        }
    }

    public int comparator() {
        int amt = 0, cap = 0;
        for (TileEntityFluidTank t : this.columnTanks()) { amt += t.tank.getFluidAmount(); cap += CAPACITY; }
        return amt == 0 ? 0 : 1 + (int) (14F * amt / cap);
    }

    /**
     * Create's tank sizes: 1x1, 2x2 or 3x3 wide. {width, minX, minZ} of the square of tank blocks this block's layer
     * belongs to (widest first; anything that isn't a full square stays a 1-wide column).
     */
    public static int[] square(IBlockAccess w, BlockPos p) {
        for (int width = 3; width >= 2; width--)
            for (int ox = 0; ox < width; ox++)
                for (int oz = 0; oz < width; oz++) {
                    int x0 = p.getX() - ox, z0 = p.getZ() - oz;
                    if (full(w, x0, p.getY(), z0, width)) return new int[]{width, x0, z0};
                }
        return new int[]{1, p.getX(), p.getZ()};
    }

    private static boolean full(IBlockAccess w, int x0, int y, int z0, int width) {
        for (int x = 0; x < width; x++)
            for (int z = 0; z < width; z++)
                if (!(w.getBlockState(new BlockPos(x0 + x, y, z0 + z)).getBlock() instanceof nl.melonstudios.create.block.BlockFluidTank)) return false;
        return true;
    }

    /** the layers of this tank, bottom first; each layer is the square's blocks (one block for a 1-wide column) */
    public List<List<TileEntityFluidTank>> layers() {
        int[] sq = square(this.world, this.pos);
        int y = this.pos.getY();
        while (y > 0 && same(sq, y - 1)) y--;
        List<List<TileEntityFluidTank>> out = new ArrayList<>();
        for (; out.size() < 32 && same(sq, y); y++) {
            List<TileEntityFluidTank> layer = new ArrayList<>();
            for (int x = 0; x < sq[0]; x++)
                for (int z = 0; z < sq[0]; z++) {
                    TileEntity te = this.world.getTileEntity(new BlockPos(sq[1] + x, y, sq[2] + z));
                    if (te instanceof TileEntityFluidTank) layer.add((TileEntityFluidTank) te);
                }
            out.add(layer);
        }
        return out;
    }

    private boolean same(int[] sq, int y) {
        if (sq[0] == 1) return this.world.getTileEntity(new BlockPos(sq[1], y, sq[2])) instanceof TileEntityFluidTank;
        int[] o = square(this.world, new BlockPos(sq[1], y, sq[2]));
        return o[0] == sq[0] && o[1] == sq[1] && o[2] == sq[2];
    }

    /** every block of this tank, bottom layer first */
    public List<TileEntityFluidTank> columnTanks() {
        List<TileEntityFluidTank> l = new ArrayList<>();
        for (List<TileEntityFluidTank> layer : this.layers()) l.addAll(layer);
        return l;
    }

    /** one inventory for the whole tank: fills bottom layer first, spread evenly over a layer; drains from the top */
    private class ColumnHandler implements IFluidHandler {
        @Override
        public IFluidTankProperties[] getTankProperties() {
            List<TileEntityFluidTank> l = columnTanks();
            FluidStack contents = null; int amt = 0;
            for (TileEntityFluidTank t : l) if (t.tank.getFluid() != null) { if (contents == null) contents = t.tank.getFluid().copy(); amt += t.tank.getFluidAmount(); }
            if (contents != null) contents.amount = amt;
            return new IFluidTankProperties[]{new FluidTankProperties(contents, CAPACITY * l.size())};
        }

        @Override
        public int fill(FluidStack res, boolean doFill) {
            if (res == null || res.amount <= 0) return 0;
            List<List<TileEntityFluidTank>> layers = layers();
            for (List<TileEntityFluidTank> layer : layers)                     // one fluid per tank
                for (TileEntityFluidTank t : layer)
                    if (t.tank.getFluid() != null && !t.tank.getFluid().isFluidEqual(res)) return 0;
            int left = res.amount;
            for (List<TileEntityFluidTank> layer : layers) {
                for (int pass = 0; pass < 2 && left > 0; pass++) {               // an even share each, then the rest
                    int share = pass == 0 ? Math.max(1, left / layer.size()) : left;
                    for (TileEntityFluidTank t : layer) {
                        if (left <= 0) break;
                        FluidStack part = res.copy(); part.amount = Math.min(share, left);
                        left -= t.tank.fill(part, doFill);
                    }
                }
                if (left <= 0) break;
            }
            return res.amount - left;
        }

        @Nullable
        @Override
        public FluidStack drain(FluidStack res, boolean doDrain) {
            if (res == null) return null;
            List<TileEntityFluidTank> l = columnTanks();
            for (TileEntityFluidTank t : l) if (t.tank.getFluid() != null && !t.tank.getFluid().isFluidEqual(res)) return null;
            return this.drain(res.amount, doDrain);
        }

        @Nullable
        @Override
        public FluidStack drain(int max, boolean doDrain) {
            List<List<TileEntityFluidTank>> layers = layers();
            FluidStack out = null;
            for (int i = layers.size() - 1; i >= 0 && max > 0; i--) {
                List<TileEntityFluidTank> layer = layers.get(i);
                for (int pass = 0; pass < 2 && max > 0; pass++) {
                    int share = pass == 0 ? Math.max(1, max / layer.size()) : max;
                    for (TileEntityFluidTank t : layer) {
                        if (max <= 0) break;
                        FluidStack d = t.tank.drain(Math.min(share, max), doDrain);
                        if (d == null || d.amount <= 0) continue;
                        if (out == null) out = d; else out.amount += d.amount;
                        max -= d.amount;
                    }
                }
            }
            return out;
        }
    }

    // ------------------------------------------------------------------ Create's BoilerData (MIT, 6cd9c9be)
    // A boiler is a whole tank (1x1, 2x2 or 3x3 wide). State lives on its controller: the lowest, min-corner block.
    public static final int WATER_PER_LEVEL = 10;          // mB per tick per heat level
    public int gathered;                                   // water pumped in while a boiler, since the last sample
    public long boilerUntil;                               // world time this block keeps acting as a boiler
    public int engines, whistles, activeHeat, size;
    public boolean passiveHeat;
    public float waterSupply;                              // mB/t, the best of the last few samples
    private final float[] supply = new float[3];
    private int supplyIdx;
    private long lastEval = -1;
    public float gauge, prevGauge;                         // client: the needle

    /** the boiler is the tank this block belongs to (1x1 to 3x3 wide, up to 32 high = Create's largest, 288 blocks) */
    public List<TileEntityFluidTank> boilerGroup() {
        return this.columnTanks();
    }

    public TileEntityFluidTank controller(List<TileEntityFluidTank> group) {
        TileEntityFluidTank c = this;
        for (TileEntityFluidTank t : group) {
            BlockPos a = t.pos, b = c.pos;
            if (a.getY() < b.getY() || a.getY() == b.getY() && (a.getX() < b.getX() || a.getX() == b.getX() && a.getZ() < b.getZ())) c = t;
        }
        return c;
    }

    /** Create's BoilerHeater: -1 no heat, 0 passive (fire, lava, a lit or smouldering burner), 1 kindled burner, 2 seething */
    public static int heatAt(World w, BlockPos p) {
        IBlockState hs = w.getBlockState(p);
        Block b = hs.getBlock();
        if (b instanceof nl.melonstudios.create.block.BlockBlazeBurner) {
            nl.melonstudios.create.block.BlockBlazeBurner.Variant v = hs.getValue(nl.melonstudios.create.block.BlockBlazeBurner.VARIANT);
            return v == nl.melonstudios.create.block.BlockBlazeBurner.Variant.SUPERHEATED ? 2 : v == nl.melonstudios.create.block.BlockBlazeBurner.Variant.HEATED ? 1
                    : v == nl.melonstudios.create.block.BlockBlazeBurner.Variant.EMPTY ? -1 : 0;
        }
        int h = nl.melonstudios.create.newage.NABlocks.boilerHeat(hs);                       // New Age heaters (old 4-per-burner scale)
        if (h < 0 && b instanceof nl.melonstudios.create.util.interfaces.IHeatProvider)          // Clockwork gas heater
            h = ((nl.melonstudios.create.util.interfaces.IHeatProvider) b).boilerHeat(w, p, hs);
        if (h >= 0) return h == 0 ? -1 : h < 4 ? 0 : h / 4;
        return b == Blocks.FIRE || b == Blocks.LAVA || b == Blocks.FLOWING_LAVA || b == Blocks.MAGMA ? 0 : -1;
    }

    /** server, once a second per boiler (the first engine to ask does it): engines, whistles, heat, size, water supply */
    public void evaluateBoiler() {
        long now = this.world.getTotalWorldTime();
        if (this.lastEval == now) return;
        long since = this.lastEval < 0 ? 20 : Math.max(1, now - this.lastEval);
        this.lastEval = now;
        List<TileEntityFluidTank> group = this.boilerGroup();
        int e = 0, wh = 0, heat = 0, water = 0;
        boolean passive = false;
        for (TileEntityFluidTank t : group) {
            for (EnumFacing d : EnumFacing.VALUES) {
                BlockPos n = t.pos.offset(d);
                TileEntity o = this.world.getTileEntity(n);
                if (o instanceof nl.melonstudios.create.tileentity.generator.TileEntitySteamEngine
                        && n.offset(((nl.melonstudios.create.tileentity.generator.TileEntitySteamEngine) o).facing().getOpposite()).equals(t.pos)) e++;
                else if (o instanceof nl.melonstudios.create.util.interfaces.IBoilerAttachment
                        && n.offset(((nl.melonstudios.create.util.interfaces.IBoilerAttachment) o).boilerSide()).equals(t.pos)) e++;   // Clockwork Steam Extractor
                IBlockState ns = this.world.getBlockState(n);
                if (ns.getBlock() instanceof nl.melonstudios.create.block.BlockSteamWhistle
                        && n.offset(nl.melonstudios.create.block.BlockSteamWhistle.attached(ns)).equals(t.pos)) wh++;
            }
            if (!(this.world.getTileEntity(t.pos.down()) instanceof TileEntityFluidTank)) {
                int h = heatAt(this.world, t.pos.down());
                if (h == 0) passive = true; else if (h > 0) heat += h;
            }
            water += t.gathered;
            t.gathered = 0;
        }
        for (TileEntityFluidTank t : group) t.boilerUntil = e + wh > 0 ? now + 60 : 0;
        this.engines = e; this.whistles = wh; this.size = group.size();
        this.activeHeat = heat; this.passiveHeat = passive && heat == 0;
        this.supply[this.supplyIdx] = water / (float) since;
        this.supplyIdx = (this.supplyIdx + 1) % this.supply.length;
        float best = 0;
        for (float f : this.supply) best = Math.max(best, f);
        this.waterSupply = best;
        this.changed();
    }

    public int maxHeatForSize() { return Math.min(18, this.size / 4); }
    public int maxHeatForWater() { return Math.min(18, MathHelper.ceil(this.waterSupply) / WATER_PER_LEVEL); }
    public boolean isPassive() { return this.passiveHeat && this.maxHeatForSize() > 0 && this.maxHeatForWater() > 0; }
    public int boilerLevel() { return Math.min(this.activeHeat, Math.min(this.maxHeatForWater(), this.maxHeatForSize())); }

    /** Create's getEngineEfficiency: each engine's share of the boiler (1 = full 64 rpm engine) */
    public float engineEfficiency() {
        if (this.engines == 0) return 0;
        if (this.isPassive()) return 1 / 8F / this.engines;
        if (this.activeHeat == 0) return 0;
        int actual = this.boilerLevel();
        return this.engines <= actual ? 1 : (float) actual / this.engines;
    }

    public float gaugeTarget() {
        int forSize = this.maxHeatForSize();
        return this.isPassive() ? 1 / 8F : forSize == 0 ? 0 : this.boilerLevel() / (float) forSize;
    }

    @Override
    public void update() {
        if (!this.world.isRemote || this.engines + this.whistles == 0) return;
        this.prevGauge = this.gauge;
        this.gauge += (this.gaugeTarget() - this.gauge) * 0.125F;                    // LerpedFloat chase .125 EXP
        if (this.gauge > 1 && this.world.rand.nextFloat() < 0.5F)                     // Create's over-pressure jitter
            this.gauge += Math.min(-(this.gauge - 1) * this.world.rand.nextFloat(), 0);
    }

    private boolean isBoiler() {
        return this.world != null && this.boilerUntil > this.world.getTotalWorldTime();
    }

    /** Create's BoilerFluidHandler: a working boiler takes any amount of water and counts it as supply */
    private final IFluidHandler boilerHandler = new IFluidHandler() {
        @Override
        public IFluidTankProperties[] getTankProperties() { return new IFluidTankProperties[]{new FluidTankProperties(null, 10000)}; }
        @Override
        public int fill(FluidStack res, boolean doFill) {
            if (res == null || res.getFluid() != FluidRegistry.WATER) return 0;
            if (doFill) TileEntityFluidTank.this.gathered += res.amount;
            return res.amount;
        }
        @Nullable @Override
        public FluidStack drain(FluidStack res, boolean doDrain) { return null; }
        @Nullable @Override
        public FluidStack drain(int max, boolean doDrain) { return null; }
    };

    @Override
    public boolean hasCapability(Capability<?> cap, @Nullable EnumFacing facing) {
        return cap == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY || super.hasCapability(cap, facing);
    }

    @SuppressWarnings("unchecked")
    @Nullable
    @Override
    public <T> T getCapability(Capability<T> cap, @Nullable EnumFacing facing) {
        if (cap == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY) return (T) (this.isBoiler() ? this.boilerHandler : this.column);
        return super.getCapability(cap, facing);
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt); this.tank.readFromNBT(nbt.getCompoundTag("Tank"));
        NBTTagCompound b = nbt.getCompoundTag("Boiler");
        this.engines = b.getInteger("Engines"); this.whistles = b.getInteger("Whistles"); this.size = b.getInteger("Size");
        this.activeHeat = b.getInteger("ActiveHeat"); this.passiveHeat = b.getBoolean("PassiveHeat");
        this.waterSupply = b.getFloat("Supply"); this.boilerUntil = b.getLong("Until");
        java.util.Arrays.fill(this.supply, this.waterSupply);
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        nbt.setTag("Tank", this.tank.writeToNBT(new NBTTagCompound()));
        if (this.engines + this.whistles > 0 || this.boilerUntil != 0) {
            NBTTagCompound b = new NBTTagCompound();
            b.setInteger("Engines", this.engines); b.setInteger("Whistles", this.whistles); b.setInteger("Size", this.size);
            b.setInteger("ActiveHeat", this.activeHeat); b.setBoolean("PassiveHeat", this.passiveHeat);
            b.setFloat("Supply", this.waterSupply); b.setLong("Until", this.boilerUntil);
            nbt.setTag("Boiler", b);
        }
        return nbt;
    }

    @Override
    public NBTTagCompound getUpdateTag() { return this.writeToNBT(new NBTTagCompound()); }

    @Nullable
    @Override
    public SPacketUpdateTileEntity getUpdatePacket() { return new SPacketUpdateTileEntity(this.pos, 0, this.getUpdateTag()); }

    @Override
    public void onDataPacket(NetworkManager net, SPacketUpdateTileEntity pkt) { this.readFromNBT(pkt.getNbtCompound()); }

    @Override
    public AxisAlignedBB getRenderBoundingBox() { return new AxisAlignedBB(this.pos, this.pos.add(3, 1, 3)).grow(0.25, 0, 0.25); }   // a wide boiler's gauges sit on its outer faces
}
