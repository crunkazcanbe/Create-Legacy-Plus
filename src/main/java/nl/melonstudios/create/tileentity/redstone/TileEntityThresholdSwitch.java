package nl.melonstudios.create.tileentity.redstone;

import net.minecraft.block.state.IBlockState;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.MathHelper;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import net.minecraftforge.items.IItemHandler;
import nl.melonstudios.create.block.redstone.BlockThresholdSwitch;

/**
 * Threshold Switch (Create's stockpile_switch), ported from ThresholdSwitchBlockEntity (MIT, simibubi &amp;
 * contributors): reads the fill level of the attached inventory/tank every 10 ticks, turns on at or above the upper
 * threshold and off at or below the lower one (hysteresis), optionally inverted, the output lagging 2 ticks.
 */
public class TileEntityThresholdSwitch extends TileEntityFilteredDetector implements ITickable {
    public static final int UNSUPPORTED = 0, ITEM = 1, FLUID = 2;

    public int onWhenAbove = 128, offWhenBelow = 64;
    public int currentMinLevel, currentLevel = -1, currentMaxLevel;
    public boolean inStacks;
    public int type = UNSUPPORTED;
    private boolean redstoneState, inverted, poweredAfterDelay;
    private int lazy;

    @Override
    public EnumFacing getTarget() {
        IBlockState s = this.world.getBlockState(this.pos);
        return s.getBlock() instanceof BlockThresholdSwitch ? s.getValue(BlockThresholdSwitch.FACING) : EnumFacing.NORTH;
    }

    @Override
    protected boolean hasSlotAtBottom() { return true; }

    @Override
    protected void onFilterChanged() { this.updateCurrentLevel(); }

    @Override
    public void update() {
        if (this.world.isRemote || ++this.lazy < 10) return;
        this.lazy = 0;
        this.updateCurrentLevel();
    }

    public void updateCurrentLevel() {
        if (this.world == null || this.world.isRemote) return;
        int prevLevel = this.currentLevel, prevType = this.type, prevMax = this.currentMaxLevel;
        IItemHandler inv = this.targetItems();
        IFluidHandler tank = this.targetFluids();
        if (inv == null && tank == null) {
            this.currentMinLevel = -1;
            this.currentMaxLevel = -1;
            this.type = UNSUPPORTED;
            if (this.currentLevel == -1 && prevType == UNSUPPORTED) return;
            this.currentLevel = -1;
            this.redstoneState = false;
            this.setDisplayLevel(0);
            this.sync();
            this.scheduleBlockTick();
            return;
        }
        this.type = inv != null ? ITEM : FLUID;
        this.currentMinLevel = 0;
        this.currentLevel = 0;
        this.currentMaxLevel = 0;
        if (inv != null) {
            for (int slot = 0; slot < inv.getSlots(); slot++) {
                ItemStack s = inv.getStackInSlot(slot);
                int space = Math.min(s.getMaxStackSize(), inv.getSlotLimit(slot));
                if (space == 0) continue;
                this.currentMaxLevel += space;
                if (this.test(s)) this.currentLevel += s.getCount();
            }
        }
        if (tank != null) {
            for (IFluidTankProperties p : tank.getTankProperties()) {
                if (p.getCapacity() == 0) continue;
                this.currentMaxLevel += p.getCapacity();
                FluidStack f = p.getContents();
                if (f != null && this.test(f)) this.currentLevel += f.amount;
            }
        }
        this.currentLevel = MathHelper.clamp(this.currentLevel, this.currentMinLevel, this.currentMaxLevel);
        boolean changed = this.currentLevel != prevLevel || this.type != prevType || this.currentMaxLevel != prevMax;

        boolean previouslyPowered = this.redstoneState;
        if (this.redstoneState && this.currentLevel <= this.offWhenBelow) this.redstoneState = false;
        else if (!this.redstoneState && this.currentLevel >= this.onWhenAbove) this.redstoneState = true;
        boolean update = previouslyPowered != this.redstoneState;

        int display = 0;
        if (this.currentLevel > 0 && this.currentMaxLevel > this.currentMinLevel) {
            float normed = (float) (this.currentLevel - this.currentMinLevel) / (this.currentMaxLevel - this.currentMinLevel);
            display = (int) (1 + normed * 4);
        }
        this.setDisplayLevel(display);
        if (update) this.scheduleBlockTick();
        if (changed || update) this.sync();
    }

    /** the 0-5 bar on the front; kept in the TE (no room in the meta), read by getActualState */
    public int displayLevel;

    private void setDisplayLevel(int level) {
        if (this.displayLevel == level) return;
        this.displayLevel = level;
        this.sync();
    }

    private void scheduleBlockTick() {
        if (!this.world.isUpdateScheduled(this.pos, this.getBlockType())) this.world.scheduleUpdate(this.pos, this.getBlockType(), 2);
    }

    public boolean shouldBePowered() { return this.inverted != this.redstoneState; }

    public void updatePowerAfterDelay() {
        this.poweredAfterDelay = this.shouldBePowered();
        this.world.notifyNeighborsOfStateChange(this.pos, this.getBlockType(), false);
        this.sync();
    }

    public boolean isPowered() { return this.poweredAfterDelay; }
    public boolean isInverted() { return this.inverted; }
    public boolean getState() { return this.redstoneState; }

    /** from the GUI packet (Create's ConfigureThresholdSwitchPacket) */
    public void configure(int offBelow, int onAbove, boolean invert, boolean stacks) {
        this.offWhenBelow = offBelow;
        this.onWhenAbove = onAbove;
        this.inStacks = stacks;
        if (invert != this.inverted) {
            this.inverted = invert;
            this.updatePowerAfterDelay();
        }
        this.updateCurrentLevel();
        this.sync();
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        nbt.setInteger("OnAboveAmount", this.onWhenAbove);
        nbt.setInteger("OffBelowAmount", this.offWhenBelow);
        nbt.setInteger("CurrentAmount", this.currentLevel);
        nbt.setInteger("CurrentMinAmount", this.currentMinLevel);
        nbt.setInteger("CurrentMaxAmount", this.currentMaxLevel);
        nbt.setBoolean("InStacks", this.inStacks);
        nbt.setBoolean("Powered", this.redstoneState);
        nbt.setBoolean("Inverted", this.inverted);
        nbt.setBoolean("PoweredAfterDelay", this.poweredAfterDelay);
        nbt.setByte("Type", (byte) this.type);
        nbt.setByte("Display", (byte) this.displayLevel);
        return nbt;
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        int oldDisplay = this.displayLevel;
        this.onWhenAbove = nbt.getInteger("OnAboveAmount");
        this.offWhenBelow = nbt.getInteger("OffBelowAmount");
        this.currentLevel = nbt.getInteger("CurrentAmount");
        this.currentMinLevel = nbt.getInteger("CurrentMinAmount");
        this.currentMaxLevel = nbt.getInteger("CurrentMaxAmount");
        this.inStacks = nbt.getBoolean("InStacks");
        this.redstoneState = nbt.getBoolean("Powered");
        this.inverted = nbt.getBoolean("Inverted");
        this.poweredAfterDelay = nbt.getBoolean("PoweredAfterDelay");
        this.type = nbt.getByte("Type");
        this.displayLevel = nbt.getByte("Display");
        if (this.world != null && this.world.isRemote && oldDisplay != this.displayLevel) this.world.markBlockRangeForRenderUpdate(this.pos, this.pos);
    }
}
