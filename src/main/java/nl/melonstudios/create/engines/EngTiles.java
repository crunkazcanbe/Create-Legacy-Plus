package nl.melonstudios.create.engines;

import com.melonstudios.melonlib.network.TrackedByteBuf;
import io.netty.buffer.ByteBuf;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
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
import nl.melonstudios.create.block.BlockKineticRotatedPillarBase;
import nl.melonstudios.create.tileentity.TileEntityFlywheel;
import nl.melonstudios.create.tileentity.TileEntityKinetic;
import nl.melonstudios.create.tileentity.TileEntityKineticGeneratorBase;

import javax.annotation.Nullable;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** tile entities of the engine parts */
public final class EngTiles {
    private EngTiles() { }

    /** client: goggle lines of every engine part, by block position, as the engine's first crank block last sent them */
    // ponytail: keyed by position only; add the dimension if two dimensions' engines ever show each other's text
    public static final Map<Long, String> PART_LINES = new ConcurrentHashMap<>();

    /** Orient(axis or facing): model space (Y up) to the world, as the blockstate rotations x, y turn the model */
    static double[] toWorld(int rx, int ry, double x, double y, double z) {
        double a = Math.toRadians(-rx), b = Math.toRadians(-ry);
        double y1 = y * Math.cos(a) - z * Math.sin(a), z1 = y * Math.sin(a) + z * Math.cos(a);
        return new double[] {x * Math.cos(b) + z1 * Math.sin(b), y1, -x * Math.sin(b) + z1 * Math.cos(b)};
    }
    static double[] toModel(int rx, int ry, double x, double y, double z) {
        double a = Math.toRadians(rx), b = Math.toRadians(ry);
        double x1 = x * Math.cos(b) + z * Math.sin(b), z1 = -x * Math.sin(b) + z * Math.cos(b);
        return new double[] {x1, y * Math.cos(a) - z1 * Math.sin(a), y * Math.sin(a) + z1 * Math.cos(a)};
    }
    static int rx(EnumFacing.Axis a) { return a == EnumFacing.Axis.Y ? 0 : 90; }
    static int ry(EnumFacing.Axis a) { return a == EnumFacing.Axis.X ? 90 : a == EnumFacing.Axis.Z ? 180 : 0; }
    static int rx(EnumFacing f) { return f == EnumFacing.UP ? 0 : f == EnumFacing.DOWN ? 180 : 90; }
    static int ry(EnumFacing f) { return f == EnumFacing.EAST ? 90 : f == EnumFacing.SOUTH ? 180 : f == EnumFacing.WEST ? 270 : 0; }

    /**
     * Crank angle at which the pin of a throw set to 0 points along {@code bore} (the original's CrankGeometry: the pin
     * rests on the model's +Z and the crank turns about the model's +Y). A piston's top dead centre is this minus the throw angle.
     */
    public static double bankAngle(EnumFacing.Axis axis, EnumFacing bore) {
        double[] m = toModel(rx(axis), ry(axis), bore.getFrontOffsetX(), bore.getFrontOffsetY(), bore.getFrontOffsetZ());
        return Math.round(Math.toDegrees(Math.atan2(-m[2], m[0])) + 90);
    }

    // ------------------------------------------------------------------ crankshaft / crank throws
    public static class CrankTE extends TileEntityKineticGeneratorBase {
        /** throws: the pin's angle, degrees, 15 degree steps */
        public int throwAngle;
        /** Split Pin (upstream 04f1971/1afa51c): two pins, half the split angle either side of the throw angle, 5 degree steps */
        public boolean splitPin;
        public int splitAngle;
        float genSpeed, cap;
        /** saved motion of the engine (first block only), given back to the simulation after a reload */
        double savedOmega; int savedDir = 1;
        @Nullable EngineCtl ctl;
        /** client, first block: 0 no engine, 1 stopped, 2 cranking, 3 running */
        public int state;
        public String[] lines = new String[0];
        private long[] sentParts = new long[0];

        @Override public float getGeneratedSpeed() { return this.genSpeed; }
        @Override public float calculateCapacity() { return this.lastCapacityProvided = this.cap; }

        public EnumFacing.Axis axis() {
            IBlockState s = this.getState();
            return s.getBlock() instanceof EngBlocks.Crank ? s.getValue(BlockKineticRotatedPillarBase.AXIS) : EnumFacing.Axis.Y;
        }

        /** the first block of this crank line: it hosts the engine */
        public BlockPos primaryPos() {
            EnumFacing.Axis a = this.axis();
            EnumFacing back = EnumFacing.getFacingFromAxis(EnumFacing.AxisDirection.NEGATIVE, a);
            BlockPos p = this.pos;
            for (int i = 0; i < 64; i++) {
                IBlockState s = this.world.getBlockState(p.offset(back));
                if (!(s.getBlock() instanceof EngBlocks.Crank) || s.getValue(BlockKineticRotatedPillarBase.AXIS) != a) break;
                p = p.offset(back);
            }
            return p;
        }
        @Nullable public CrankTE primary() {
            TileEntity te = this.world.getTileEntity(this.primaryPos());
            return te instanceof CrankTE ? (CrankTE) te : null;
        }

        @Override
        public void tick() {
            super.tick();
            if (this.world.isRemote) return;
            if (this.primaryPos().equals(this.pos)) {
                if (this.ctl == null) this.ctl = new EngineCtl(this);
                this.ctl.tick();
            } else if (this.ctl != null || this.genSpeed != 0) {   // a block was put in front of this one: that one runs the engine now
                this.ctl = null;
                this.publish(0, 0);
            }
        }

        void publish(float speed, float capacity) {
            boolean speedChanged = speed != this.genSpeed, capChanged = capacity != this.cap;
            this.genSpeed = speed; this.cap = capacity;
            if (speedChanged) this.updateGeneratedRotation();
            else if (capChanged && this.hasNetwork()) this.getOrCreateNetwork().updateCapacityFor(this, this.calculateCapacity());
        }

        void sendLines(int state, String[] lines, Map<BlockPos, String> parts) {
            this.state = state; this.lines = lines;
            this.partPos = new long[parts.size()]; this.partText = new String[parts.size()];
            int i = 0;
            for (Map.Entry<BlockPos, String> e : parts.entrySet()) { this.partPos[i] = e.getKey().toLong(); this.partText[i++] = e.getValue(); }
            this.sync();
        }
        private long[] partPos = new long[0]; private String[] partText = new String[0];

        private static void str(TrackedByteBuf b, String s) { byte[] d = s.getBytes(StandardCharsets.UTF_8); b.writeInt(d.length); b.writeBytes(d); }
        private static String str(ByteBuf b) { byte[] d = new byte[b.readInt()]; b.readBytes(d); return new String(d, StandardCharsets.UTF_8); }

        @Override
        public void writePacket(TrackedByteBuf buf) throws IOException {
            super.writePacket(buf);
            buf.writeInt(this.throwAngle); buf.writeInt(this.state); buf.writeBoolean(this.splitPin); buf.writeInt(this.splitAngle);
            buf.writeInt(this.lines.length);
            for (String s : this.lines) str(buf, s);
            buf.writeInt(this.partPos.length);
            for (int i = 0; i < this.partPos.length; i++) { buf.writeLong(this.partPos[i]); str(buf, this.partText[i]); }
        }
        @Override
        public void readPacket(ByteBuf buf) throws IOException {
            super.readPacket(buf);
            this.throwAngle = buf.readInt(); this.state = buf.readInt(); this.splitPin = buf.readBoolean(); this.splitAngle = buf.readInt();
            this.lines = new String[buf.readInt()];
            for (int i = 0; i < this.lines.length; i++) this.lines[i] = str(buf);
            for (long p : this.sentParts) PART_LINES.remove(p);
            this.sentParts = new long[buf.readInt()];
            for (int i = 0; i < this.sentParts.length; i++) { this.sentParts[i] = buf.readLong(); PART_LINES.put(this.sentParts[i], str(buf)); }
        }
        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound t) {
            super.writeToNBT(t);
            t.setInteger("Throw", this.throwAngle);
            if (this.splitPin) { t.setBoolean("SplitPin", true); t.setInteger("SplitAngle", this.splitAngle); }
            if (this.ctl != null && this.ctl.sim != null) { t.setDouble("Omega", this.ctl.sim.omega()); t.setInteger("Dir", this.ctl.sim.direction()); }
            return t;
        }
        @Override
        public void readFromNBT(NBTTagCompound t) {
            super.readFromNBT(t);
            this.splitPin = t.getBoolean("SplitPin"); this.splitAngle = t.getInteger("SplitAngle");
            this.throwAngle = t.getInteger("Throw"); this.savedOmega = t.getDouble("Omega"); this.savedDir = t.hasKey("Dir") ? t.getInteger("Dir") : 1;
            this.genSpeed = 0;
        }
        @Override protected AxisAlignedBB createRenderBoundingBox() { return new AxisAlignedBB(this.pos).grow(0.5); }
    }

    // ------------------------------------------------------------------ camshaft / cam lobe
    public static class CamTE extends TileEntityKinetic {
        /** lobes: cam degrees, 7.5 degree steps; a cylinder fires at twice this rotor angle */
        public double lobeAngle;
        @Override public void writePacket(TrackedByteBuf buf) throws IOException { super.writePacket(buf); buf.writeDouble(this.lobeAngle); }
        @Override public void readPacket(ByteBuf buf) throws IOException { super.readPacket(buf); this.lobeAngle = buf.readDouble(); }
        @Override public NBTTagCompound writeToNBT(NBTTagCompound t) { super.writeToNBT(t); t.setDouble("Lobe", this.lobeAngle); return t; }
        @Override public void readFromNBT(NBTTagCompound t) { super.readFromNBT(t); this.lobeAngle = t.getDouble("Lobe"); }
        void set(double a) { this.lobeAngle = ((a % 360) + 360) % 360; this.sync(); }
    }

    /** the starter: what turning the engine over costs shows as stress on its own shaft */
    public static class StarterTE extends TileEntityKinetic {
        float impact;
        @Override public float calculateImpact() { return this.lastStressApplied = this.impact; }
        void setImpact(float v) {
            if (Math.abs(v - this.impact) <= Math.max(0.5F, this.impact * 0.1F)) return;
            this.impact = v;
            if (this.hasNetwork()) this.getOrCreateNetwork().updateImpactFor(this, this.calculateImpact());
        }
    }

    public static class CastFlyTE extends TileEntityFlywheel { }

    // ------------------------------------------------------------------ plain synced tiles
    public abstract static class Synced extends TileEntity {
        @Override public NBTTagCompound getUpdateTag() { return this.writeToNBT(new NBTTagCompound()); }
        @Override public SPacketUpdateTileEntity getUpdatePacket() { return new SPacketUpdateTileEntity(this.pos, 0, this.getUpdateTag()); }
        @Override public void onDataPacket(NetworkManager n, SPacketUpdateTileEntity p) { this.readFromNBT(p.getNbtCompound()); this.world.markBlockRangeForRenderUpdate(this.pos, this.pos); }
        @Override public boolean shouldRefresh(net.minecraft.world.World w, BlockPos p, IBlockState o, IBlockState n) { return o.getBlock() != n.getBlock(); }
        void changed() {
            this.markDirty();
            IBlockState s = this.world.getBlockState(this.pos);
            this.world.notifyBlockUpdate(this.pos, s, s, 3);
        }
    }

    public static class CylTE extends Synced {
        /** 0 none, 1 Engine Piston, 2 Forged Piston */
        public int piston; public boolean rod;
        @Override public NBTTagCompound writeToNBT(NBTTagCompound t) { super.writeToNBT(t); t.setInteger("Piston", this.piston); t.setBoolean("Rod", this.rod); return t; }
        @Override public void readFromNBT(NBTTagCompound t) { super.readFromNBT(t); this.piston = t.getInteger("Piston"); this.rod = t.getBoolean("Rod"); }
        @Override public AxisAlignedBB getRenderBoundingBox() { return new AxisAlignedBB(this.pos).grow(1); }
    }

    public static class HeadTE extends Synced {
        /** 0 none, 1 Fuel Injector, 2 Precision Injector */
        public int injector; public boolean plug;
        /** the original's Fuel Metering: share of the usual shot, 0.25 to 2 */
        public double metering = 1;
        public final FluidTank tank = new FluidTank(1000) {
            @Override public boolean canFillFluidType(FluidStack f) { return Engines.fuel(f) != null; }
            @Override protected void onContentsChanged() { HeadTE.this.markDirty(); }
        };
        @Override public NBTTagCompound writeToNBT(NBTTagCompound t) {
            super.writeToNBT(t); this.tank.writeToNBT(t);
            t.setInteger("Injector", this.injector); t.setBoolean("Plug", this.plug); t.setDouble("Metering", this.metering);
            return t;
        }
        @Override public void readFromNBT(NBTTagCompound t) {
            super.readFromNBT(t); this.tank.readFromNBT(t);
            this.injector = t.getInteger("Injector"); this.plug = t.getBoolean("Plug"); this.metering = t.hasKey("Metering") ? t.getDouble("Metering") : 1;
        }
        @Override public boolean hasCapability(Capability<?> c, @Nullable EnumFacing f) { return c == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY || super.hasCapability(c, f); }
        @Nullable @Override public <T> T getCapability(Capability<T> c, @Nullable EnumFacing f) {
            return c == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY ? CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY.cast(this.tank) : super.getCapability(c, f);
        }
    }

    static boolean is(Block b, Block... of) { for (Block o : of) if (b == o) return true; return false; }
}
