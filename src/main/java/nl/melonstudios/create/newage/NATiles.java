package nl.melonstudios.create.newage;

import com.melonstudios.melonlib.network.TrackedByteBuf;
import io.netty.buffer.ByteBuf;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.IEnergyStorage;
import nl.melonstudios.create.init.RecipeInit;
import nl.melonstudios.create.kinetics.BlockStressValues;
import nl.melonstudios.create.legacyplus.LPTileBase;
import nl.melonstudios.create.recipe.sequence.SequenceRecipe;
import nl.melonstudios.create.recipe.sequence.SequenceStep;
import nl.melonstudios.create.recipe.sequence.SequencedRecipes;
import nl.melonstudios.create.tileentity.TileEntityKinetic;
import nl.melonstudios.create.tileentity.TileEntityKineticGeneratorBase;
import nl.melonstudios.create.tileentity.marker.IDepot;
import nl.melonstudios.create.tileentity.marker.IHaltBeltContents;

import javax.annotation.Nullable;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Create: New Age kinetic tile entities on this port's kinetics (TileEntityKinetic / KineticNetwork):
 * GeneratorCoilBlockEntity, CarbonBrushesBlockEntity, MotorBlockEntity, MotorExtensionBlockEntity,
 * EnergiserBlockEntity + EnergiserBehaviour, StirlingEngineBlockEntity.
 * Based on Create: New Age by Antarctic Gardens (BSD-3-Clause).
 */
public final class NATiles {
    private NATiles() { }

    static boolean hasEnergy(@Nullable TileEntity te, EnumFacing side) {
        return te != null && te.hasCapability(CapabilityEnergy.ENERGY, side);
    }

    // ------------------------------------------------------------------------------------------------ coil
    /**
     * Generator coil: a stress consumer (24 su/RPM) whose impact grows by every magnet's strength in the ring two
     * blocks around its axis; that extra stress x RPM x suToEnergy becomes FE for the carbon brushes.
     */
    public static class CoilTE extends TileEntityKinetic {
        public float magnets;
        private int generated;

        public CoilTE() { this.setTickRateLazy(20); }

        /** RelativeBlockPos ring of GeneratorCoilBlockEntity#magnetPositions: 12 spots, 2 out from the axis */
        public static List<BlockPos> ring(BlockPos c, EnumFacing.Axis axis) {
            EnumFacing u = axis == EnumFacing.Axis.Y ? EnumFacing.NORTH : EnumFacing.UP;
            EnumFacing v = axis == EnumFacing.Axis.X ? EnumFacing.SOUTH : EnumFacing.EAST;
            List<BlockPos> l = new ArrayList<>(12);
            for (int k = -1; k <= 1; k++) l.add(c.offset(u, 2).offset(v, k));
            for (int k = -1; k <= 1; k++) l.add(c.offset(v, -2).offset(u, -k));
            for (int k = -1; k <= 1; k++) l.add(c.offset(u, -2).offset(v, -k));
            for (int k = -1; k <= 1; k++) l.add(c.offset(v, 2).offset(u, k));
            return l;
        }

        float magnetStrength() {
            if (this.world == null) return 0;
            IBlockState s = this.world.getBlockState(this.pos);
            if (!(s.getBlock() instanceof NABlocks.GeneratorCoil)) return 0;
            float m = 0;
            for (BlockPos p : ring(this.pos, s.getValue(NABlocks.GeneratorCoil.AXIS))) {
                Block b = this.world.getBlockState(p).getBlock();
                if (b instanceof NABlocks.Magnet) m += ((NABlocks.Magnet) b).strength;
            }
            return m;
        }

        @Override
        public float calculateImpact() {
            return this.lastStressApplied = BlockStressValues.getStressImpact(this.getBlockType()) + this.magnets;
        }

        @Override
        public void tick() {
            super.tick();
            if (this.world.isRemote) return;
            this.generated = (int) (this.magnets * Math.abs(this.getSpeed()) * NAConfig.suToEnergy);
        }

        @Override
        public void tickLazy() {
            if (this.world == null || this.world.isRemote) return;
            float m = this.magnetStrength();
            if (m != this.magnets) {
                this.magnets = m;
                if (this.hasNetwork()) this.getOrCreateNetwork().updateImpactFor(this, this.calculateImpact());
                this.sync();
            }
        }

        public int take() {
            int g = this.generated;
            this.generated = 0;
            return g;
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
            super.writeToNBT(nbt);
            nbt.setFloat("Magnets", this.magnets);
            return nbt;
        }

        @Override
        public void readFromNBT(NBTTagCompound nbt) {
            super.readFromNBT(nbt);
            this.magnets = nbt.getFloat("Magnets");
        }

        @Override
        public void writePacket(TrackedByteBuf buf) throws IOException {
            super.writePacket(buf);
            buf.writeFloat(this.magnets);
        }

        @Override
        public void readPacket(ByteBuf buf) throws IOException {
            super.readPacket(buf);
            this.magnets = buf.readFloat();
        }

        @Override
        protected AxisAlignedBB createRenderBoundingBox() { return new AxisAlignedBB(this.pos).grow(1); }
    }

    // ------------------------------------------------------------------------------------------------ brushes
    /** carbon brushes: collect the FE of up to maxCoils coils in line (both ways) and push it into every neighbour */
    public static class BrushesTE extends TileEntityKinetic {
        public final Energising.Battery storage = new Energising.Battery(0, 0, Integer.MAX_VALUE);
        public int lastOutput, shownOutput;
        private int syncOut;

        public BrushesTE() { this.setTickRateLazy(20); }

        @Override
        public void tick() {
            super.tick();
            if (this.world.isRemote) return;
            IBlockState s = this.world.getBlockState(this.pos);
            if (!(s.getBlock() instanceof NABlocks.CarbonBrushes)) return;
            EnumFacing f = s.getValue(NABlocks.CarbonBrushes.FACING);
            this.storage.setCapacity(Math.max(this.storage.energy, this.lastOutput * 20));
            this.lastOutput = 0;
            int left = this.coils(f, NAConfig.maxCoils);
            this.coils(f.getOpposite(), left);
            this.storage.setCapacity(Math.max(this.storage.energy, this.lastOutput * 20));
            for (EnumFacing d : EnumFacing.VALUES) {
                if (this.storage.energy <= 0) break;
                TileEntity te = this.world.getTileEntity(this.pos.offset(d));
                if (te instanceof BrushesTE || !hasEnergy(te, d.getOpposite())) continue;
                IEnergyStorage e = te.getCapability(CapabilityEnergy.ENERGY, d.getOpposite());
                if (e != null && e.canReceive()) this.storage.energy -= e.receiveEnergy(this.storage.energy, false);
            }
        }

        private int coils(EnumFacing dir, int left) {
            BlockPos p = this.pos;
            while (left > 0) {
                p = p.offset(dir);
                TileEntity te = this.world.getTileEntity(p);
                IBlockState s = this.world.getBlockState(p);
                if (!(te instanceof CoilTE) || s.getValue(NABlocks.GeneratorCoil.AXIS) != dir.getAxis()) break;
                int g = ((CoilTE) te).take();
                this.lastOutput += g;
                this.syncOut += g;
                this.storage.energy += g;
                left--;
            }
            return left;
        }

        @Override
        public void tickLazy() {
            if (this.world == null || this.world.isRemote) return;
            int shown = this.syncOut / 20;
            if (shown != this.shownOutput) { this.shownOutput = shown; this.sync(); }
            this.syncOut = 0;
        }

        @Override
        public boolean hasCapability(Capability<?> cap, @Nullable EnumFacing side) {
            return cap == CapabilityEnergy.ENERGY || super.hasCapability(cap, side);
        }

        @Nullable
        @Override
        public <T> T getCapability(Capability<T> cap, @Nullable EnumFacing side) {
            return cap == CapabilityEnergy.ENERGY ? CapabilityEnergy.ENERGY.cast(this.storage) : super.getCapability(cap, side);
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
            super.writeToNBT(nbt);
            nbt.setInteger("LastOutput", this.lastOutput);
            nbt.setInteger("Energy", this.storage.energy);
            return nbt;
        }

        @Override
        public void readFromNBT(NBTTagCompound nbt) {
            super.readFromNBT(nbt);
            this.lastOutput = nbt.getInteger("LastOutput");
            this.storage.energy = nbt.getInteger("Energy");
            this.storage.setCapacity(Math.max(this.storage.energy, this.lastOutput * 20));
        }

        @Override
        public void writePacket(TrackedByteBuf buf) throws IOException {
            super.writePacket(buf);
            buf.writeInt(this.shownOutput);
        }

        @Override
        public void readPacket(ByteBuf buf) throws IOException {
            super.readPacket(buf);
            this.shownOutput = buf.readInt();
        }
    }

    // ------------------------------------------------------------------------------------------------ motor
    /** electric motor: FE in, a fixed SU budget out at the set speed (stress / speed per RPM) */
    public static class MotorTE extends TileEntityKineticGeneratorBase {
        public final Energising.Battery storage = new Energising.Battery(16000, Integer.MAX_VALUE, 0);
        public int setting = 16, use;
        public boolean needsPower, powered;
        private float actualSpeed, actualStress, lastSpeed, lastStress;
        private int lastSyncedEnergy = -1;

        NABlocks.Motor block() {
            Block b = this.world.getBlockState(this.pos).getBlock();
            return b instanceof NABlocks.Motor ? (NABlocks.Motor) b : (NABlocks.Motor) NAInit.BASIC_MOTOR;
        }

        @Override
        public void initialize() {
            this.powered = this.world.isBlockPowered(this.pos);
            super.initialize();
        }

        @Override
        public float getGeneratedSpeed() { return this.actualSpeed; }

        @Override
        public float calculateCapacity() {
            float c = this.actualSpeed == 0 ? 0 : Math.abs(this.actualStress / this.actualSpeed);
            return this.lastCapacityProvided = Float.isFinite(c) ? c : 0;
        }

        @Override
        public float calculateImpact() { return this.lastStressApplied = 0; }

        @Override
        public void tick() {
            super.tick();
            if (this.world.isRemote) return;
            NABlocks.Motor b = this.block();
            IBlockState s = this.world.getBlockState(this.pos);
            EnumFacing dir = s.getBlock() instanceof NABlocks.Motor ? s.getValue(NABlocks.Motor.FACING) : EnumFacing.NORTH;
            double mult = 1;
            int extra = 0;
            BlockPos back = this.pos.offset(dir.getOpposite());
            IBlockState bs = this.world.getBlockState(back);
            TileEntity bt = this.world.getTileEntity(back);
            if (bs.getBlock() instanceof NABlocks.MotorExtension && bs.getValue(NABlocks.FACING) == dir && bt instanceof ExtensionTE) {
                mult = ((ExtensionTE) bt).percent / 100.0;
                extra = ((NABlocks.MotorExtension) bs.getBlock()).extraCapacity();
            }
            this.storage.setCapacity(b.capacity() + extra);
            this.setting = Math.max(-b.maxSpeed(), Math.min(b.maxSpeed(), this.setting));
            double su = b.stress() * mult * NAConfig.motorSuMultiplier;
            int needed = (int) Math.ceil(su * NAConfig.suToEnergy);
            this.use = this.needsPower == this.powered ? this.storage.extractInternal(needed) : 0;
            if (this.use > 0) {
                this.actualSpeed = this.setting;
                this.actualStress = (float) Math.ceil(su * (this.use / (float) Math.max(1, needed)));
            } else {
                this.actualSpeed = 0;
                this.actualStress = 0;
            }
            if (this.actualSpeed != this.lastSpeed || this.actualStress != this.lastStress) {
                this.updateGeneratedRotation();
                this.lastSpeed = this.actualSpeed;
                this.lastStress = this.actualStress;
            } else if (this.world.getTotalWorldTime() % 20 == 0 && this.storage.energy != this.lastSyncedEnergy) {
                this.lastSyncedEnergy = this.storage.energy;
                this.sync();
            }
        }

        @Override
        public void tickLazy() { }

        @Override
        public boolean hasCapability(Capability<?> cap, @Nullable EnumFacing side) {
            return cap == CapabilityEnergy.ENERGY || super.hasCapability(cap, side);
        }

        @Nullable
        @Override
        public <T> T getCapability(Capability<T> cap, @Nullable EnumFacing side) {
            return cap == CapabilityEnergy.ENERGY ? CapabilityEnergy.ENERGY.cast(this.storage) : super.getCapability(cap, side);
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
            super.writeToNBT(nbt);
            nbt.setInteger("Energy", this.storage.energy);
            nbt.setInteger("Setting", this.setting);
            nbt.setBoolean("NeedsPower", this.needsPower);
            nbt.setFloat("ASpeed", this.actualSpeed);
            nbt.setFloat("AStress", this.actualStress);
            return nbt;
        }

        @Override
        public void readFromNBT(NBTTagCompound nbt) {
            super.readFromNBT(nbt);
            this.storage.setCapacity(Math.max(this.storage.capacity, nbt.getInteger("Energy")));
            this.storage.energy = nbt.getInteger("Energy");
            this.setting = nbt.hasKey("Setting") ? nbt.getInteger("Setting") : 16;
            this.needsPower = nbt.getBoolean("NeedsPower");
            this.actualSpeed = this.lastSpeed = nbt.getFloat("ASpeed");
            this.actualStress = this.lastStress = nbt.getFloat("AStress");
        }

        @Override
        public void writePacket(TrackedByteBuf buf) throws IOException {
            super.writePacket(buf);
            buf.writeInt(this.storage.energy);
            buf.writeInt(this.storage.capacity);
            buf.writeInt(this.setting);
            buf.writeInt(this.use);
            buf.writeBoolean(this.needsPower);
        }

        @Override
        public void readPacket(ByteBuf buf) throws IOException {
            super.readPacket(buf);
            this.storage.energy = buf.readInt();
            this.storage.capacity = buf.readInt();
            this.setting = buf.readInt();
            this.use = buf.readInt();
            this.needsPower = buf.readBoolean();
        }
    }

    public static class ExtensionTE extends LPTileBase {
        public int percent = 100;

        @Override
        protected void save(NBTTagCompound tag) { tag.setInteger("Percent", this.percent); }

        @Override
        protected void load(NBTTagCompound tag) { this.percent = tag.hasKey("Percent") ? tag.getInteger("Percent") : 100; }
    }

    // ------------------------------------------------------------------------------------------------ energiser
    /**
     * Energiser: an FE store that, while turning, pours 4^tier x (RPM / 10) FE per tick into the item on the depot /
     * belt two blocks below: energising recipes (incl. the sequenced-assembly "energising" step), or charging any FE
     * item (capacitor mode).
     */
    public static class EnergiserTE extends TileEntityKinetic implements IHaltBeltContents {
        public final Energising.Battery storage = new Energising.Battery(10000, Integer.MAX_VALUE, 0);
        public int charged, needed, lastCharged = -1;
        public boolean charging;
        private int sinceUpdate, lastSyncedEnergy = -1;
        /** client: animated beam size */
        public float size, prevSize;

        int tier() {
            Block b = this.world.getBlockState(this.pos).getBlock();
            return b instanceof NABlocks.Energiser ? ((NABlocks.Energiser) b).tier : 1;
        }

        int rate() { return NABlocks.Energiser.strength(this.tier()) * (int) Math.abs(this.getSpeed() * 0.1); }

        @Nullable
        static IEnergyStorage itemEnergy(ItemStack s) {
            return !s.isEmpty() && s.hasCapability(CapabilityEnergy.ENERGY, null) ? s.getCapability(CapabilityEnergy.ENERGY, null) : null;
        }

        /** energy the item needs from us: 0 = nothing to do */
        int need(ItemStack stack) {
            IEnergyStorage e = itemEnergy(stack);
            if (e != null && e.canReceive() && e.getEnergyStored() < e.getMaxEnergyStored()) return -1;   // capacitor mode
            Energising.Recipe r = Energising.find(stack, this.world.isRemote);
            if (r != null) return Math.max(1, r.energy);
            SequenceStep step = this.sequenceStep(stack);
            return step != null ? Math.max(1, step.data.getInteger("Energy")) : 0;
        }

        @Nullable
        private SequenceStep sequenceStep(ItemStack stack) {
            if (SequenceRecipe.isInSequence(stack)) {
                SequenceStep next = SequenceRecipe.getNextStep(stack);
                return "energising".equals(next.name) ? next : null;
            }
            String id = SequencedRecipes.getRecipeForInput(stack, this.world.isRemote);
            if (id == null) return null;
            SequenceRecipe r = RecipeInit.getSequenceRecipes(this.world.isRemote).getRecipe(id);
            return r != null && "energising".equals(r.getFirstStep().name) ? r.getFirstStep() : null;
        }

        @Nullable
        private ItemStack result(ItemStack stack) {
            Energising.Recipe r = Energising.find(stack, false);
            if (r != null) return r.result.copy();
            if (SequenceRecipe.isInSequence(stack)) { ItemStack one = stack.copy(); one.setCount(1); return SequenceRecipe.advance(one).copy(); }   // one item, not the stack (dupe)
            String id = SequencedRecipes.getRecipeForInput(stack, false);
            SequenceRecipe sr = id == null ? null : RecipeInit.getSequenceRecipes(false).getRecipe(id);
            if (sr == null) return null;
            ItemStack p = sr.processing.copy();
            SequenceRecipe.initialize(p, id);
            return SequenceRecipe.advance(p).copy();
        }

        @Override
        public boolean shouldHaltItem(ItemStack stack) { return this.getSpeed() != 0 && this.need(stack) != 0; }

        @Override
        public void tick() {
            super.tick();
            this.prevSize = this.size;
            if (this.world.isRemote) {
                float target = this.needed > 0 ? this.charged / (float) this.needed : 0;
                this.size = this.needed > 0 && this.charged > 0 ? this.size + (target - this.size) * 0.6F : Math.max(0, this.size - 0.15F);
                return;
            }
            this.storage.setCapacity(NABlocks.Energiser.capacity(this.tier()));
            this.lastCharged = -1;
            IDepot depot = this.getSpeed() == 0 ? null : IDepot.get(this.world, this.pos.down(2));
            ItemStack stack = depot == null ? ItemStack.EMPTY : depot.getPresentedItem();
            int need = stack.isEmpty() ? 0 : this.need(stack);
            if (need == 0) {
                if (this.needed > 0 && --this.sinceUpdate <= 0) {   // item left: give the energy back
                    this.storage.insertInternal(this.charged);
                    this.charged = this.needed = 0;
                    this.charging = false;
                    this.sync();
                }
                this.syncEnergy();
                return;
            }
            this.sinceUpdate = 10;
            int rate = this.rate();
            if (need < 0) {   // capacitor mode: fill the item's own battery
                IEnergyStorage e = itemEnergy(stack);
                this.charging = true;
                int moved = e.receiveEnergy(Math.min(rate, this.storage.energy), true);
                moved = e.receiveEnergy(this.storage.extractInternal(moved), false);
                this.lastCharged = moved;
                this.charged = e.getEnergyStored();
                this.needed = e.getMaxEnergyStored();
                if (this.charged >= this.needed) {
                    ItemStack one = stack.copy(); one.setCount(1);
                    depot.decreasePresentedAndAddOutput(one);   // one charged item per cycle (was the whole stack: dupe)
                    this.done();
                }
                this.syncEnergy();
                return;
            }
            this.charging = false;
            this.needed = need;
            int got = this.storage.extractInternal(Math.min(rate, this.needed - this.charged));
            this.charged += got;
            this.lastCharged = got;
            if (this.charged >= this.needed) {
                ItemStack out = this.result(stack);
                if (out != null) {
                    if (this.charged > this.needed) this.storage.insertInternal(this.charged - this.needed);
                    depot.decreasePresentedAndAddOutput(out);
                }
                this.done();
            } else if (this.world.getTotalWorldTime() % 4 == 0) this.sync();
            this.syncEnergy();
        }

        private void done() {
            this.charged = this.needed = 0;
            this.charging = false;
            this.world.playSound(null, this.pos.down(2), SoundEvents.ENTITY_ENDEREYE_DEATH, SoundCategory.BLOCKS, 0.3F, 2.0F);
            ((net.minecraft.world.WorldServer) this.world).spawnParticle(EnumParticleTypes.END_ROD,
                    this.pos.getX() + 0.5, this.pos.getY() - 1.4, this.pos.getZ() + 0.5, 6, 0.2, 0.2, 0.2, 0.05);
            this.sync();
        }

        private void syncEnergy() {
            if (this.world.getTotalWorldTime() % 20 == 0 && this.storage.energy != this.lastSyncedEnergy) {
                this.lastSyncedEnergy = this.storage.energy;
                this.sync();
            }
        }

        @Override
        public void tickLazy() { }

        @Override
        public boolean hasCapability(Capability<?> cap, @Nullable EnumFacing side) {
            return cap == CapabilityEnergy.ENERGY || super.hasCapability(cap, side);
        }

        @Nullable
        @Override
        public <T> T getCapability(Capability<T> cap, @Nullable EnumFacing side) {
            return cap == CapabilityEnergy.ENERGY ? CapabilityEnergy.ENERGY.cast(this.storage) : super.getCapability(cap, side);
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
            super.writeToNBT(nbt);
            nbt.setInteger("Energy", this.storage.energy);
            nbt.setInteger("Charged", this.charged);
            nbt.setInteger("Needed", this.needed);
            nbt.setBoolean("Charging", this.charging);
            return nbt;
        }

        @Override
        public void readFromNBT(NBTTagCompound nbt) {
            super.readFromNBT(nbt);
            this.storage.setCapacity(Math.max(this.storage.capacity, nbt.getInteger("Energy")));
            this.storage.energy = nbt.getInteger("Energy");
            this.charged = nbt.getInteger("Charged");
            this.needed = nbt.getInteger("Needed");
            this.charging = nbt.getBoolean("Charging");
        }

        @Override
        public void writePacket(TrackedByteBuf buf) throws IOException {
            super.writePacket(buf);
            buf.writeInt(this.storage.energy);
            buf.writeInt(this.storage.capacity);
            buf.writeInt(this.charged);
            buf.writeInt(this.needed);
            buf.writeBoolean(this.charging);
        }

        @Override
        public void readPacket(ByteBuf buf) throws IOException {
            super.readPacket(buf);
            this.storage.energy = buf.readInt();
            this.storage.capacity = buf.readInt();
            this.charged = buf.readInt();
            this.needed = buf.readInt();
            this.charging = buf.readBoolean();
        }

        @Override
        protected AxisAlignedBB createRenderBoundingBox() { return new AxisAlignedBB(this.pos.add(-1, -3, -1), this.pos.add(2, 2, 2)); }
    }

    // ------------------------------------------------------------------------------------------------ stirling
    /** stirling engine: heat from below (50 / 100 per second) turns it at 16 / 32 RPM, 32 su per RPM */
    public static class StirlingTE extends TileEntityKineticGeneratorBase implements Heat.HeatTE {
        public float heat, gen;

        @Override
        public float getGeneratedSpeed() { return this.gen; }

        @Override
        public float getHeat() { return this.heat; }

        @Override
        public void setHeat(float heat) {
            this.heat = heat;
            this.markDirty();
        }

        @Override
        public boolean canConnect(EnumFacing from) { return from == EnumFacing.UP; }

        @Nullable
        @Override
        public float[] tiers() { return new float[]{50, 100}; }

        @Override
        public float tierHeat() { return this.gen * 3.125F; }

        @Override
        public float perSecond() { return this.gen * 3.125F; }

        @Override
        public String perSecondKey() { return "create.newage.using"; }

        @Override
        public void tick() {
            super.tick();
            if (this.world.isRemote || this.world.getTotalWorldTime() % 20 != 0) return;
            Heat.transferAround(this);
            float g;
            if (this.heat > 100) { this.heat -= 100; g = 32; }
            else if (this.heat > 50) { this.heat -= 50; g = 16; }
            else g = 0;
            if (g != this.gen) {
                this.gen = g;
                this.updateGeneratedRotation();
            }
            if (g == 32) Heat.meltIfHot(this);
            if ((this.world.getTotalWorldTime() / 20) % 8 == 0) this.sync();
        }

        @Override
        public void tickLazy() { }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
            super.writeToNBT(nbt);
            nbt.setFloat("Heat", this.heat);
            nbt.setFloat("GSpeed", this.gen);
            return nbt;
        }

        @Override
        public void readFromNBT(NBTTagCompound nbt) {
            super.readFromNBT(nbt);
            this.heat = nbt.getFloat("Heat");
            this.gen = nbt.getFloat("GSpeed");
        }

        @Override
        public void writePacket(TrackedByteBuf buf) throws IOException {
            super.writePacket(buf);
            buf.writeFloat(this.heat);
            buf.writeFloat(this.gen);
        }

        @Override
        public void readPacket(ByteBuf buf) throws IOException {
            super.readPacket(buf);
            this.heat = buf.readFloat();
            this.gen = buf.readFloat();
        }
    }
}
