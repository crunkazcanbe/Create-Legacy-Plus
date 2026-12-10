package nl.melonstudios.create.loconautics;

import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.init.SoundEvents;
import net.minecraft.inventory.InventoryHelper;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityFurnace;
import net.minecraft.util.*;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;
import nl.melonstudios.create.block.BlockKineticDirectionalBase;
import nl.melonstudios.create.tileentity.TileEntityKinetic;
import nl.melonstudios.create.tileentity.TileEntityKineticGeneratorBase;
import nl.melonstudios.create.util.interfaces.IGoggleInfo;

import javax.annotation.Nullable;
import java.util.*;

/**
 * Loconautics boilerworks (Create: Loconautics by Lycoris, MIT - content/boiler/*), rebuilt for 1.12:
 * boiler bodies (5 styles x 16 dyes + 5 metals), fireboxes (same), the firebox controller that runs the whole boiler
 * (fuel grades, warm-up state machine, pressure pool, waste gas / draft choke, crown-sheet and over-pressure failure =
 * the fire is snuffed out, no explosion), steam takeoff (rotation out), smart safety valve, firebox stocker, barrel pipe
 * connector and nozzle sockets (water injectors). Constants are upstream's config defaults.
 */
public final class Boilers {
    private Boilers() { }

    public static final String[] STYLES = {"ribbed", "paneled", "plated", "framed", "slatted"};
    public static final String[] METALS = {"andesite", "brass", "copper", "industrial", "zinc"};
    private static final int[] METAL_RGB = {0xA9AA9F, 0xD9A84A, 0xC9774E, 0x55595D, 0x9DB3B1};

    // upstream config defaults (LoconauticsConfig)
    static final float RISE = 0.0015f, BURST = 1.6f, BANKED = 0.05f, SU_PER_LEVEL = 16384f, BOGEY_TARGET = 0.7f;
    static final int WARMUP = 1800, WARMUP_PER_LEVEL = 333, MAX_LEVEL = 12, MAX_LENGTH = 12, BODY_WATER = 8000;
    static final int CHOKE_TICKS = 900, CROWN_TICKS = 600, POOR_LIMIT = 400, PREMIUM_LIMIT = 3200;
    static final float TAKEOFF_MIN = 4, TAKEOFF_MAX = 128, AMBIENT = 20, WORKING = 200;

    /** paint colour: dye or metal name -> rgb (tint on the greyscale paint layer) */
    public static int rgb(String color) {
        for (int i = 0; i < METALS.length; i++) if (METALS[i].equals(color)) return METAL_RGB[i];
        for (EnumDyeColor c : EnumDyeColor.values()) if (c.getName().equals(color)) return c.getColorValue();
        return 0xFFFFFF;
    }

    public static List<String> colors() {
        List<String> l = new ArrayList<>();
        for (EnumDyeColor c : EnumDyeColor.values()) l.add(c.getName());
        Collections.addAll(l, METALS);
        return l;
    }

    public interface Painted { String color(); }

    static boolean isBody(IBlockState s) { return s.getBlock() instanceof Body; }
    static boolean isFirebox(IBlockState s) { return s.getBlock() instanceof Firebox; }

    // ------------------------------------------------------------------ boiler body (a horizontal or upright barrel)
    public static class Body extends Block implements Painted, IGoggleInfo {
        public static final PropertyEnum<EnumFacing.Axis> AXIS = PropertyEnum.create("axis", EnumFacing.Axis.class);
        public static final PropertyBool POS = PropertyBool.create("pos"), NEG = PropertyBool.create("neg");
        public final String style, color;

        public Body(String style, String color) {
            super(Material.IRON, MapColor.IRON);
            this.style = style; this.color = color;
            this.setSoundType(SoundType.METAL);
            this.setHardness(3.0F).setResistance(8.0F);
            this.setHarvestLevel("pickaxe", 0);
            this.setDefaultState(this.blockState.getBaseState().withProperty(AXIS, EnumFacing.Axis.Z).withProperty(POS, false).withProperty(NEG, false));
        }

        @Override public String color() { return this.color; }
        @Override protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, AXIS, POS, NEG); }
        @Override public int getMetaFromState(IBlockState s) { return s.getValue(AXIS).ordinal(); }
        @Override @SuppressWarnings("deprecation") public IBlockState getStateFromMeta(int m) { return this.getDefaultState().withProperty(AXIS, EnumFacing.Axis.values()[m % 3]); }

        @Override
        public IBlockState getStateForPlacement(World w, BlockPos pos, EnumFacing face, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            IBlockState against = w.getBlockState(pos.offset(face.getOpposite()));
            EnumFacing.Axis axis;
            if (isBody(against)) axis = against.getValue(AXIS);                         // continue the run
            else if (isFirebox(against) && face.getAxis() != EnumFacing.Axis.Y) axis = face.getAxis();
            else if (placer.rotationPitch < -60 || placer.rotationPitch > 60) axis = EnumFacing.Axis.Y;
            else axis = placer.getHorizontalFacing().getAxis();
            return this.getDefaultState().withProperty(AXIS, axis);
        }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getActualState(IBlockState s, IBlockAccess w, BlockPos pos) {
            EnumFacing.Axis a = s.getValue(AXIS);
            return s.withProperty(POS, joins(w, pos, EnumFacing.getFacingFromAxis(EnumFacing.AxisDirection.POSITIVE, a), a))
                    .withProperty(NEG, joins(w, pos, EnumFacing.getFacingFromAxis(EnumFacing.AxisDirection.NEGATIVE, a), a));
        }

        private static boolean joins(IBlockAccess w, BlockPos pos, EnumFacing f, EnumFacing.Axis a) {
            IBlockState n = w.getBlockState(pos.offset(f));
            return (isBody(n) && n.getValue(AXIS) == a) || isFirebox(n);
        }

        @Override public boolean isOpaqueCube(IBlockState s) { return false; }
        @Override public boolean isFullCube(IBlockState s) { return false; }
        @Override public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return BlockFaceShape.UNDEFINED; }
        @SideOnly(Side.CLIENT) @Override public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

        @Override
        public List<String> getGoggleInfo(World w, BlockPos pos, IBlockState s) {
            FireboxTE c = controllerFor(w, pos);
            return c == null ? Collections.singletonList(TextFormatting.GRAY + "Boiler body - put a Firebox at one end") : c.goggles();
        }

        @Override
        public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) {
            tip.add(TextFormatting.GRAY + "Boiler barrel: line them up behind a Firebox");
            tip.add(TextFormatting.DARK_GRAY + "Each body adds size + " + BODY_WATER + " mB of water room (max " + MAX_LENGTH + " long)");
        }
    }

    /** the firebox controller of the boiler this body / firebox belongs to (walks along the barrel) */
    @Nullable
    public static FireboxTE controllerFor(World w, BlockPos start) {
        Deque<BlockPos> q = new ArrayDeque<>(); Set<BlockPos> seen = new HashSet<>();
        q.add(start); seen.add(start);
        while (!q.isEmpty() && seen.size() < 96) {
            BlockPos p = q.poll();
            TileEntity te = w.getTileEntity(p);
            if (te instanceof FireboxTE) return ((FireboxTE) te).controller();
            for (EnumFacing f : EnumFacing.VALUES) {
                BlockPos n = p.offset(f);
                IBlockState ns = w.getBlockState(n);
                if ((isBody(ns) || isFirebox(ns)) && seen.add(n)) q.add(n);
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ firebox
    public static class Firebox extends Block implements ITileEntityProvider, Painted, IGoggleInfo, Panels.Target {
        @Override public void panelSignal(World w, BlockPos pos, int power) { TileEntity te = w.getTileEntity(pos); if (te instanceof FireboxTE) ((FireboxTE) te).panel = power; }
        public static final PropertyDirection FACING = PropertyDirection.create("facing", EnumFacing.Plane.HORIZONTAL);
        public static final PropertyBool LIT = PropertyBool.create("lit");
        public final String style, color;

        public Firebox(String style, String color) {
            super(Material.IRON, MapColor.IRON);
            this.style = style; this.color = color;
            this.setSoundType(SoundType.METAL);
            this.setHardness(3.5F).setResistance(10.0F);
            this.setHarvestLevel("pickaxe", 0);
            this.setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH).withProperty(LIT, false));
        }

        @Override public String color() { return this.color; }
        @Override protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING, LIT); }
        @Override public int getMetaFromState(IBlockState s) { return s.getValue(FACING).getHorizontalIndex() | (s.getValue(LIT) ? 4 : 0); }
        @Override @SuppressWarnings("deprecation") public IBlockState getStateFromMeta(int m) { return this.getDefaultState().withProperty(FACING, EnumFacing.getHorizontal(m & 3)).withProperty(LIT, (m & 4) != 0); }
        @Override public TileEntity createNewTileEntity(World w, int meta) { return new FireboxTE(); }
        @Override public int getLightValue(IBlockState s, IBlockAccess w, BlockPos p) { return s.getBlock() == this && s.getValue(LIT) ? 9 : 0; }
        @Override public boolean isOpaqueCube(IBlockState s) { return false; }
        @Override public boolean isFullCube(IBlockState s) { return false; }
        @SideOnly(Side.CLIENT) @Override public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

        @Override
        public IBlockState getStateForPlacement(World w, BlockPos pos, EnumFacing face, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(FACING, placer.getHorizontalFacing().getOpposite());
        }

        @Override
        public boolean onBlockActivated(World w, BlockPos pos, IBlockState s, EntityPlayer p, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            TileEntity te = w.getTileEntity(pos);
            if (!(te instanceof FireboxTE)) return false;
            FireboxTE me = (FireboxTE) te, c = me.controller();
            ItemStack held = p.getHeldItem(hand);
            if (held.getItem() == Items.FLINT_AND_STEEL || held.getItem() == Items.FIRE_CHARGE) {
                if (w.isRemote) return true;
                if (c.ignite()) {
                    w.playSound(null, pos, held.getItem() == Items.FIRE_CHARGE ? SoundEvents.ITEM_FIRECHARGE_USE : SoundEvents.ITEM_FLINTANDSTEEL_USE, SoundCategory.BLOCKS, 1, 1);
                    if (held.getItem() == Items.FIRE_CHARGE) { if (!p.capabilities.isCreativeMode) held.shrink(1); }
                    else held.damageItem(1, p);
                } else p.sendStatusMessage(new TextComponentString(TextFormatting.GOLD + "No fuel in the firebox"), true);
                return true;
            }
            if (FireboxTE.isFuel(held)) {
                if (w.isRemote) return true;
                ItemStack rest = me.fuel.insertItem(0, held.copy(), false);
                if (rest.getCount() != held.getCount()) {
                    if (!p.capabilities.isCreativeMode) p.setHeldItem(hand, rest);
                    w.playSound(null, pos, SoundEvents.BLOCK_GRAVEL_PLACE, SoundCategory.BLOCKS, 0.6f, 0.8f);
                }
                return true;
            }
            if (held.isEmpty() && hand == EnumHand.MAIN_HAND) {
                if (!w.isRemote) me.toggleDoors();
                return true;
            }
            return false;
        }

        @Override
        public void breakBlock(World w, BlockPos pos, IBlockState s) {
            TileEntity te = w.getTileEntity(pos);
            if (te instanceof FireboxTE) InventoryHelper.spawnItemStack(w, pos.getX(), pos.getY(), pos.getZ(), ((FireboxTE) te).fuel.getStackInSlot(0));
            super.breakBlock(w, pos, s);
        }

        @Override
        public List<String> getGoggleInfo(World w, BlockPos pos, IBlockState s) {
            TileEntity te = w.getTileEntity(pos);
            return te instanceof FireboxTE ? ((FireboxTE) te).controller().goggles() : Collections.emptyList();
        }

        @SideOnly(Side.CLIENT)
        @Override
        public void randomDisplayTick(IBlockState s, World w, BlockPos pos, Random r) {
            if (!s.getValue(LIT)) return;
            EnumFacing f = s.getValue(FACING);
            double x = pos.getX() + 0.5 + f.getFrontOffsetX() * 0.52, z = pos.getZ() + 0.5 + f.getFrontOffsetZ() * 0.52;
            if (r.nextInt(6) == 0) w.playSound(x, pos.getY() + 0.3, z, SoundEvents.BLOCK_FURNACE_FIRE_CRACKLE, SoundCategory.BLOCKS, 0.6f, 0.9f, false);
            TileEntity te = w.getTileEntity(pos);
            if (te instanceof FireboxTE && ((FireboxTE) te).doorOpen)
                w.spawnParticle(EnumParticleTypes.FLAME, x + (r.nextFloat() - 0.5) * 0.3, pos.getY() + 0.3, z + (r.nextFloat() - 0.5) * 0.3, 0, 0.01, 0);
        }

        @Override
        public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) {
            tip.add(TextFormatting.GRAY + "Heats the boiler bodies behind it. Fuel: right-click any furnace fuel");
            tip.add(TextFormatting.DARK_GRAY + "Light with flint and steel; empty hand opens the doors");
            tip.add(TextFormatting.DARK_GRAY + "Needs: a body, water (nozzle socket / pipe connector / tank), a smokestack");
            tip.add(TextFormatting.DARK_GRAY + "Redstone banks the fire (15 = 5% burn)");
        }
    }

    public enum State { COLD, WARMING, HOT, STARVED }

    /** one per firebox; the controller (lowest position of a joined group) runs the boiler */
    public static class FireboxTE extends TileEntity implements ITickable {
        final ItemStackHandler fuel = new ItemStackHandler(1) {
            @Override public boolean isItemValid(int slot, ItemStack s) { return isFuel(s); }
            @Override protected void onContentsChanged(int slot) { FireboxTE.this.markDirty(); }
        };
        final FluidTank water = new FluidTank(BODY_WATER) {
            @Override public boolean canFillFluidType(FluidStack f) { return f != null && f.getFluid() == FluidRegistry.WATER; }
        };
        // controller state
        State state = State.COLD;
        int warmup, rescan, dryTicks, wasteGas, display, grade = 1, lastDrawn;
        float pressure, burnLeft, lastBurnRate, lastVented;
        boolean ignited, burning, doorOpen;
        @Nullable Structure structure;
        @Nullable String missing;
        @Nullable String failure;
        private final Map<BlockPos, float[]> demands = new HashMap<>();   // bogey -> {su, gameTime}
        // client / goggles copy
        public float dPressure, dFire, dTemp, dRpm, dSu, dDemand, doorAnim, prevDoorAnim;
        public int dLevel, dSize, dFireLv, dWater, dWaterCap, dFuel, dFuelCap, dGas, dSeconds;
        public String dState = "COLD", dStep = "", dFuelName = "";
        @Nullable public BlockPos dStack;

        public static boolean isFuel(ItemStack s) { return !s.isEmpty() && TileEntityFurnace.getItemBurnTime(s) > 0 && s.getItem() != Items.LAVA_BUCKET; }

        static int gradeOf(ItemStack s) {
            int t = TileEntityFurnace.getItemBurnTime(s);
            return t <= POOR_LIMIT ? 0 : t > PREMIUM_LIMIT ? 2 : 1;
        }

        static int levelsPerFirebox(int grade) { return grade == 0 ? 2 : grade == 2 ? 4 : 3; }

        List<BlockPos> members() {
            List<BlockPos> out = new ArrayList<>();
            Deque<BlockPos> q = new ArrayDeque<>(); Set<BlockPos> seen = new HashSet<>();
            q.add(this.pos); seen.add(this.pos);
            while (!q.isEmpty() && out.size() < 27) {
                BlockPos p = q.poll(); out.add(p);
                for (EnumFacing f : EnumFacing.VALUES) {
                    BlockPos n = p.offset(f);
                    if (isFirebox(this.world.getBlockState(n)) && seen.add(n)) q.add(n);
                }
            }
            return out;
        }

        public FireboxTE controller() {
            if (this.world == null) return this;
            BlockPos best = this.pos;
            for (BlockPos p : this.members()) if (p.toLong() < best.toLong()) best = p;
            TileEntity te = this.world.getTileEntity(best);
            return te instanceof FireboxTE ? (FireboxTE) te : this;
        }

        boolean isController() { return this.controller() == this; }

        boolean ignite() {
            if (this.fuelCount() <= 0 && this.burnLeft <= 0) return false;
            this.ignited = true; this.failure = null; this.markDirty(); this.sync();
            return true;
        }

        void toggleDoors() {
            this.doorOpen = !this.doorOpen;
            this.world.playSound(null, this.pos, this.doorOpen ? SoundEvents.BLOCK_IRON_TRAPDOOR_OPEN : SoundEvents.BLOCK_IRON_TRAPDOOR_CLOSE, SoundCategory.BLOCKS, 0.8f, 0.8f);
            FireboxTE c = this.controller();
            // fumes that piled up with no smokestack rush out of the open door (upstream DOOR_FUME_RELEASE)
            if (this.doorOpen && c.wasteGas > 60 && this.world instanceof WorldServer) {
                EnumFacing f = this.world.getBlockState(this.pos).getValue(Firebox.FACING);
                int n = Math.min(60, c.wasteGas / 10);
                ((WorldServer) this.world).spawnParticle(EnumParticleTypes.SMOKE_LARGE, this.pos.getX() + 0.5 + f.getFrontOffsetX() * 0.7, this.pos.getY() + 0.5,
                        this.pos.getZ() + 0.5 + f.getFrontOffsetZ() * 0.7, n, 0.15, 0.2, 0.15, 0.08);
                this.world.playSound(null, this.pos, SoundEvents.ENTITY_GENERIC_EXTINGUISH_FIRE, SoundCategory.BLOCKS, 0.7f, 0.6f);
                c.wasteGas = Math.max(0, c.wasteGas - 300);
            }
            this.markDirty(); this.sync();
        }

        int fuelCount() {
            int n = 0;
            for (BlockPos p : this.members()) {
                TileEntity te = this.world.getTileEntity(p);
                if (te instanceof FireboxTE) n += ((FireboxTE) te).fuel.getStackInSlot(0).getCount();
            }
            return n;
        }

        @Nullable
        private ItemStack takeFuel() {
            for (BlockPos p : this.members()) {
                TileEntity te = this.world.getTileEntity(p);
                if (te instanceof FireboxTE) {
                    ItemStack s = ((FireboxTE) te).fuel.extractItem(0, 1, false);
                    if (!s.isEmpty()) {
                        ItemStack rem = s.getItem().getContainerItem(s);
                        if (!rem.isEmpty()) InventoryHelper.spawnItemStack(this.world, p.getX() + 0.5, p.getY() + 1, p.getZ() + 0.5, rem);
                        return s;
                    }
                }
            }
            return null;
        }

        // ---- the boiler
        @Override
        public void update() {
            if (this.world.isRemote) {
                this.prevDoorAnim = this.doorAnim;
                this.doorAnim = Math.max(0, Math.min(1, this.doorAnim + (this.doorOpen ? 0.12f : -0.12f)));
                if (this.dStack != null && this.dFire > 0 && this.world.rand.nextFloat() < 0.25f + this.dFire)
                    this.world.spawnParticle(EnumParticleTypes.SMOKE_LARGE, this.dStack.getX() + 0.5, this.dStack.getY() + 1.05, this.dStack.getZ() + 0.5, 0, 0.08 + 0.1 * this.dFire, 0);
                if (this.dStack == null && this.dGas > 200 && this.world.rand.nextInt(4) == 0) {   // fumes leak from the seams
                    this.world.spawnParticle(EnumParticleTypes.SMOKE_NORMAL, this.pos.getX() + this.world.rand.nextFloat(), this.pos.getY() + 1, this.pos.getZ() + this.world.rand.nextFloat(), 0, 0.02, 0);
                }
                return;
            }
            if (!this.isController()) { this.mirrorController(); return; }
            if (--this.rescan <= 0) { this.rescan = 20; this.scan(); }
            if (this.structure == null) { this.forceCold(); this.tickDisplay(); return; }
            this.water.setCapacity(Math.max(1000, this.structure.waterCapacity));
            this.refill();
            boolean burning = this.consumeFuel();
            boolean watered = this.drawWater();
            this.tickState(burning, watered);
            if (this.tickPressure(burning && watered, watered)) return;
            this.tickWaste(burning);
            if (this.tickDry(watered)) return;
            this.setLit(burning);
            this.tickDisplay();
        }

        private void mirrorController() {
            if (this.world.getTotalWorldTime() % 20 != 0) return;
            FireboxTE c = this.controller();
            if (c == this) return;
            this.setLit(c.burning);
            NBTTagCompound t = new NBTTagCompound(); c.writeDisplay(t); this.readDisplay(t);
            this.sync();
        }

        private void setLit(boolean lit) {
            this.burning = lit;
            IBlockState s = this.world.getBlockState(this.pos);
            if (s.getBlock() instanceof Firebox && s.getValue(Firebox.LIT) != lit) this.world.setBlockState(this.pos, s.withProperty(Firebox.LIT, lit), 3);
        }

        private void forceCold() {
            if (this.state == State.COLD && this.pressure == 0) return;
            this.state = State.COLD; this.warmup = 0; this.pressure = 0; this.setLit(false); this.markDirty();
        }

        private void scan() {
            Structure s = Structure.scan(this.world, this);
            this.missing = s == null ? Structure.lastMissing : null;
            this.structure = s;
        }

        /** a bound panel part banks the fire like redstone does */
        int panel;

        float masterFraction() {
            int sig = 0;
            for (BlockPos p : this.members()) { TileEntity te = this.world.getTileEntity(p); if (te instanceof FireboxTE) sig = Math.max(sig, ((FireboxTE) te).panel); }
            for (BlockPos p : this.members()) sig = Math.max(sig, this.world.isBlockIndirectlyGettingPowered(p));
            return 1f - (sig / 15f) * (1f - BANKED);
        }

        int warmupTarget() { return WARMUP + WARMUP_PER_LEVEL * Math.max(0, this.structure == null ? 0 : this.structure.sizeLevels() - 3); }
        float temperatureFraction() { int t = this.warmupTarget(); return t <= 0 ? 0 : this.warmup / (float) t; }

        float warmthEfficiency() {
            double ratio = Math.max(0, (100 - AMBIENT) / (WORKING - AMBIENT));
            float boiling = (float) (ratio * ratio), t = this.temperatureFraction();
            if (t < boiling) return 0;
            return 0.15f + 0.85f * Math.min(1, (t - boiling) / (1 - boiling));
        }

        float draftChoke() { return Math.max(0, 1f - this.wasteGas / (float) CHOKE_TICKS); }
        public float outputFraction() { return this.structure == null ? 0 : Math.min(Math.min(1, this.pressure), this.structure.temperatureCap()); }
        public float drivePressure() { return this.outputFraction(); }
        int level() { return this.structure == null ? 0 : this.structure.level(this.grade); }
        float poolMax() { return this.level() * SU_PER_LEVEL * Math.max(0, Math.min(1, this.drivePressure())); }

        float bogeyDemand() {
            float tot = 0; long now = this.world.getTotalWorldTime();
            Iterator<float[]> it = this.demands.values().iterator();
            while (it.hasNext()) { float[] d = it.next(); if (now - (long) d[1] > 40) it.remove(); else tot += d[0]; }
            return tot;
        }

        public void reportBogeyDemand(BlockPos bogey, float su) { this.demands.put(bogey.toImmutable(), new float[]{su, this.world.getTotalWorldTime()}); }
        public boolean bogeysOverdrawn() { return this.bogeyDemand() > this.poolMax(); }
        float poolRemainder() { return Math.max(0, this.poolMax() - (this.bogeysOverdrawn() ? 0 : this.bogeyDemand())); }

        float poolUsedFraction() {
            float max = this.poolMax(); if (max <= 0) return 0;
            float used = (this.bogeysOverdrawn() ? 0 : this.bogeyDemand()) + this.takeoffUse();
            return Math.min(1, used / max);
        }

        float takeoffUse() {
            Takeoff t = this.takeoff();
            if (t == null || t.capacityRpm <= 0) return 0;
            return t.stressRatio() * t.capacityRpm * t.rpm;
        }

        float shaftRpm() {
            float f = this.outputFraction();
            if (f <= 0) return 0;
            Takeoff t = this.takeoff();
            float reg = t == null ? 1 : t.regulator;
            return Math.round((TAKEOFF_MIN + (TAKEOFF_MAX - TAKEOFF_MIN) * f) * reg / 2f) * 2f;
        }

        @Nullable
        Takeoff takeoff() {
            if (this.structure == null || this.structure.takeoff == null) return null;
            TileEntity te = this.world.getTileEntity(this.structure.takeoff);
            return te instanceof Takeoff ? (Takeoff) te : null;
        }

        private boolean consumeFuel() {
            if (!this.ignited) return false;
            float rate = (1 + this.poolUsedFraction()) * this.structure.burnMultiplier() * this.masterFraction();
            this.lastBurnRate = rate;
            boolean burned = false;
            while (rate > 0) {
                if (this.burnLeft > 0) { float u = Math.min(rate, this.burnLeft); this.burnLeft -= u; rate -= u; burned = true; continue; }
                ItemStack f = this.takeFuel();
                if (f == null) { this.ignited = false; break; }
                this.grade = gradeOf(f);
                this.burnLeft = Math.max(1, TileEntityFurnace.getItemBurnTime(f));
            }
            this.markDirty();
            return burned;
        }

        private void refill() {
            int room = this.water.getCapacity() - this.water.getFluidAmount();
            if (room <= 0) return;
            for (BlockPos p : this.structure.waterSources) {
                if (room <= 0) break;
                TileEntity te = this.world.getTileEntity(p);
                if (te == null) continue;
                IFluidHandler h = te.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, null);
                if (h == null) continue;
                FluidStack got = h.drain(new FluidStack(FluidRegistry.WATER, Math.min(room, 250)), true);
                if (got != null && got.amount > 0) { this.water.fillInternal(got, true); room -= got.amount; }
            }
        }

        float steamLeaving() {
            float full = RISE * 2.5f, vented = full <= 0 ? 0 : Math.min(1, this.lastVented / full);
            return Math.max(this.outputFraction(), vented) * (1 + this.poolUsedFraction());
        }

        private boolean drawWater() {
            int wanted = Math.round(this.structure.capacity * 2.0f * this.steamLeaving());
            if (wanted <= 0) { this.lastDrawn = 0; return this.water.getFluidAmount() > 0; }
            FluidStack d = this.water.drainInternal(wanted, true);
            this.lastDrawn = d == null ? 0 : d.amount;
            if (this.lastDrawn <= 0) return false;
            this.water.fillInternal(new FluidStack(FluidRegistry.WATER, (int) (this.lastDrawn * 0.65f)), true);   // condensate goes back
            return true;
        }

        private void tickState(boolean burning, boolean watered) {
            State prev = this.state; int target = this.warmupTarget(); boolean fed = burning && watered;
            switch (this.state) {
                case COLD: if (fed) this.state = State.WARMING; break;
                case WARMING:
                    if (fed) { this.warmup = Math.min(target, this.warmup + 1); if (this.warmup >= target) this.state = State.HOT; }
                    else if (burning || watered) this.state = State.STARVED;
                    else this.coolDown();
                    break;
                case HOT: if (!fed) this.state = State.STARVED; break;
                case STARVED:
                    if (fed) this.state = State.WARMING;
                    else if (burning) this.warmup = Math.min(target, this.warmup + 1);
                    else this.coolDown();
                    break;
            }
            if (prev != this.state) { this.markDirty(); this.display = 0; }
        }

        private void coolDown() { this.warmup = Math.max(0, this.warmup - 1); if (this.warmup == 0) this.state = State.COLD; }

        private boolean tickPressure(boolean fed, boolean watered) {
            Valve valve = this.valve();
            float rise = fed ? RISE * this.structure.temperatureCap() * this.draftChoke() * this.warmthEfficiency() * this.masterFraction()
                    * (1 + (1 - Math.min(1, this.water.getFluidAmount() / (float) Math.max(1, this.water.getCapacity()))))
                    : (watered && this.pressure < this.temperatureFraction() ? RISE * 2 * this.temperatureFraction() : 0);
            float vent = valve == null ? 0 : 0.004f * valve.opening(this.pressure / BURST);
            boolean canLose = this.structure.takeoff != null || valve != null;
            float bleed = fed ? 0 : (canLose ? 0.002f : 0) * (1 - this.temperatureFraction());
            float trim = 0;
            if (this.bogeyDemand() > 0) trim = Math.max(0, Math.min((this.pressure - BOGEY_TARGET * BURST) * 0.05f, 0.0008f));
            float draw = RISE * this.poolUsedFraction() * 2.5f + trim;
            this.lastVented = Math.min(vent, this.pressure + rise);
            this.pressure = Math.max(0, this.pressure + rise - vent - bleed - draw);
            if (valve != null) valve.setVenting(vent > 0, this.pressure / BURST);
            if (this.pressure >= BURST) { this.fail("overpressure", "the fire was snuffed out - fit a Smart Safety Valve or use the steam"); return true; }
            return false;
        }

        private void tickWaste(boolean burning) {
            if (burning && this.structure.stack == null) {
                boolean open = false;
                for (BlockPos p : this.members()) { TileEntity te = this.world.getTileEntity(p); if (te instanceof FireboxTE && ((FireboxTE) te).doorOpen) open = true; }
                this.wasteGas = open ? Math.max(0, this.wasteGas - 6) : Math.min(this.wasteGas + 1, CHOKE_TICKS);
            } else this.wasteGas = Math.max(0, this.wasteGas - 2);
        }

        private boolean tickDry(boolean watered) {
            this.dryTicks = !watered && this.warmup > 0 ? this.dryTicks + 1 : Math.max(0, this.dryTicks - 2);
            if (this.dryTicks >= CROWN_TICKS) { this.fail("crown sheet", "the boiler ran dry and the fire was put out - keep water in it"); return true; }
            return false;
        }

        private void fail(String cause, String fix) {
            this.failure = cause;
            for (EntityPlayer p : this.world.playerEntities)
                if (p.getDistanceSq(this.pos) < 64 * 64)
                    p.sendMessage(new TextComponentString(TextFormatting.GOLD + "Boiler failed: " + TextFormatting.RED + cause + " " + TextFormatting.GRAY + fix));
            if (this.world instanceof WorldServer)
                ((WorldServer) this.world).spawnParticle(EnumParticleTypes.CLOUD, this.pos.getX() + 0.5, this.pos.getY() + 1.2, this.pos.getZ() + 0.5, 40, 0.6, 0.4, 0.6, 0.05);
            this.world.playSound(null, this.pos, SoundEvents.BLOCK_FIRE_EXTINGUISH, SoundCategory.BLOCKS, 1.2f, 0.6f);
            this.pressure = 0; this.dryTicks = 0; this.warmup = 0; this.state = State.COLD; this.ignited = false; this.burnLeft = 0;
            this.setLit(false); this.markDirty(); this.display = 0; this.tickDisplay();
        }

        @Nullable
        Valve valve() {
            if (this.structure == null || this.structure.valve == null) return null;
            TileEntity te = this.world.getTileEntity(this.structure.valve);
            return te instanceof Valve ? (Valve) te : null;
        }

        String nextStep() {
            if (this.structure == null) return this.missing == null ? "Place a Boiler Body against the firebox" : this.missing;
            if (this.water.getFluidAmount() <= 0) return this.structure.waterSources.isEmpty() ? "Connect a pipe or hose connector (Nozzle Socket / Barrel Pipe Connector)" : "Fill it with water";
            if (this.fuelCount() <= 0 && this.burnLeft <= 0) return "Add fuel";
            if (!this.ignited) return "Light it with flint and steel";
            if (this.structure.stack == null) return "Add a smokestack";
            if (this.state != State.HOT) return "Warming up...";
            if (this.structure.takeoff == null) return "Use the steam: Steam Takeoff or Boiler Bogey";
            return "";
        }

        private void tickDisplay() {
            if (--this.display > 0) return;
            this.display = 20;
            Takeoff t = this.takeoff();
            float rpm = this.shaftRpm();
            if (t != null) t.supply(rpm, rpm <= 0 ? 0 : Math.round(this.poolRemainder() / 2f) * 2f / rpm);
            this.dState = this.failure != null && this.state == State.COLD ? "FAILED: " + this.failure : this.ignited || this.state != State.COLD ? this.state.name() : "FIRE OUT";
            this.dPressure = this.pressure / BURST;
            this.dFire = this.burning ? this.masterFraction() : 0;
            this.dTemp = (float) (AMBIENT + (WORKING - AMBIENT) * Math.sqrt(this.temperatureFraction()));
            this.dRpm = rpm;
            this.dSu = t == null ? 0 : t.capacityRpm * rpm;
            this.dDemand = this.bogeyDemand();
            this.dLevel = this.level();
            this.dSize = this.structure == null ? 0 : this.structure.sizeLevels();
            this.dFireLv = this.structure == null ? 0 : this.structure.fireLevels(this.grade);
            this.dWater = this.water.getFluidAmount();
            this.dWaterCap = this.water.getCapacity();
            this.dFuel = this.fuelCount();
            this.dFuelCap = 64 * this.members().size();
            ItemStack f = ItemStack.EMPTY;
            for (BlockPos p : this.members()) { TileEntity te = this.world.getTileEntity(p); if (te instanceof FireboxTE && !((FireboxTE) te).fuel.getStackInSlot(0).isEmpty()) { f = ((FireboxTE) te).fuel.getStackInSlot(0); break; } }
            this.dFuelName = f.isEmpty() ? "Empty" : f.getDisplayName();
            this.dGas = this.wasteGas;
            this.dStep = this.nextStep();
            this.dStack = this.structure == null ? null : this.structure.stackTop(this.world);
            this.dSeconds = this.lastBurnRate <= 0 ? 0 : Math.round((this.burnLeft + this.dFuel * 1600f) / this.lastBurnRate / 20f);
            this.markDirty();
            this.sync();
        }

        void sync() {
            IBlockState s = this.world.getBlockState(this.pos);
            this.world.notifyBlockUpdate(this.pos, s, s, 2);
        }

        public List<String> goggles() {
            List<String> l = new ArrayList<>();
            TextFormatting g = TextFormatting.GRAY, w = TextFormatting.WHITE;
            l.add(TextFormatting.GOLD + "Boiler Status: " + w + pretty(this.dState) + (this.dLevel > 0 ? g + "  lvl " + this.dLevel : ""));
            l.add(g + " Size  " + bars(this.dSize, MAX_LEVEL, TextFormatting.AQUA));
            l.add(g + " Water " + bars(this.dWaterCap <= 0 ? 0 : Math.round(12f * this.dWater / this.dWaterCap), 12, TextFormatting.BLUE) + g + " " + this.dWater + "/" + this.dWaterCap + " mB");
            l.add(g + " Fire  " + bars(this.dFireLv, MAX_LEVEL, TextFormatting.RED));
            l.add(g + " Pressure " + w + String.format("%.0f%%", this.dPressure * 100) + g + "  Temp " + w + String.format("%.0f C", this.dTemp));
            l.add(TextFormatting.GOLD + "Firebox Status:");
            l.add(g + " " + this.dFuelName + " " + w + this.dFuel + "/" + this.dFuelCap + (this.dSeconds > 0 ? g + "  ~" + this.dSeconds / 60 + "m " + this.dSeconds % 60 + "s" : ""));
            if (this.dGas > 60) l.add(TextFormatting.DARK_GRAY + " Fumes building up: " + this.dGas * 100 / CHOKE_TICKS + "% draft lost");
            if (this.dRpm > 0 && this.dSu > 0) l.add(g + " Steam out " + w + (int) this.dRpm + " rpm" + g + (this.dSu > 0 ? "  " + (int) this.dSu + " su" : ""));
            if (this.dDemand > 0) {
                l.add(TextFormatting.GOLD + "Bogey Status:");
                l.add(g + " Power " + bars(Math.round(12 * Math.min(1, this.dPressure * BURST)), 12, TextFormatting.GREEN) + g + " " + (int) this.dDemand + " su");
            }
            if (!this.dStep.isEmpty()) l.add(TextFormatting.YELLOW + " Next step: " + TextFormatting.WHITE + "-> " + this.dStep);
            return l;
        }

        static String pretty(String s) { return s.isEmpty() ? s : s.charAt(0) + s.substring(1).toLowerCase(Locale.ROOT); }

        static String bars(int n, int max, TextFormatting on) {
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < max; i++) b.append(i < n ? on : TextFormatting.DARK_GRAY).append('|');
            return b.toString();
        }

        // ---- save / sync
        void writeDisplay(NBTTagCompound t) {
            t.setString("St", this.dState); t.setString("Step", this.dStep); t.setString("FN", this.dFuelName);
            t.setFloat("P", this.dPressure); t.setFloat("F", this.dFire); t.setFloat("T", this.dTemp); t.setFloat("R", this.dRpm); t.setFloat("Su", this.dSu); t.setFloat("D", this.dDemand);
            t.setIntArray("I", new int[]{this.dLevel, this.dSize, this.dFireLv, this.dWater, this.dWaterCap, this.dFuel, this.dFuelCap, this.dGas, this.dSeconds});
            if (this.dStack != null) t.setLong("Stk", this.dStack.toLong());
        }

        void readDisplay(NBTTagCompound t) {
            this.dState = t.getString("St"); this.dStep = t.getString("Step"); this.dFuelName = t.getString("FN");
            this.dPressure = t.getFloat("P"); this.dFire = t.getFloat("F"); this.dTemp = t.getFloat("T"); this.dRpm = t.getFloat("R"); this.dSu = t.getFloat("Su"); this.dDemand = t.getFloat("D");
            int[] i = t.getIntArray("I");
            if (i.length == 9) { this.dLevel = i[0]; this.dSize = i[1]; this.dFireLv = i[2]; this.dWater = i[3]; this.dWaterCap = i[4]; this.dFuel = i[5]; this.dFuelCap = i[6]; this.dGas = i[7]; this.dSeconds = i[8]; }
            this.dStack = t.hasKey("Stk") ? BlockPos.fromLong(t.getLong("Stk")) : null;
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound t) {
            super.writeToNBT(t);
            t.setTag("Fuel", this.fuel.serializeNBT());
            t.setTag("Water", this.water.writeToNBT(new NBTTagCompound()));
            t.setInteger("State", this.state.ordinal()); t.setInteger("Warm", this.warmup); t.setInteger("Dry", this.dryTicks); t.setInteger("Gas", this.wasteGas); t.setInteger("Grade", this.grade);
            t.setFloat("Pressure", this.pressure); t.setFloat("Burn", this.burnLeft);
            t.setBoolean("Ignited", this.ignited); t.setBoolean("Door", this.doorOpen);
            if (this.failure != null) t.setString("Fail", this.failure);
            this.writeDisplay(t);
            return t;
        }

        @Override
        public void readFromNBT(NBTTagCompound t) {
            super.readFromNBT(t);
            this.fuel.deserializeNBT(t.getCompoundTag("Fuel"));
            this.water.setCapacity(Math.max(BODY_WATER, t.getCompoundTag("Water").getInteger("Amount")));
            this.water.readFromNBT(t.getCompoundTag("Water"));
            this.state = State.values()[t.getInteger("State") % 4]; this.warmup = t.getInteger("Warm"); this.dryTicks = t.getInteger("Dry"); this.wasteGas = t.getInteger("Gas"); this.grade = t.hasKey("Grade") ? t.getInteger("Grade") : 1;
            this.pressure = t.getFloat("Pressure"); this.burnLeft = t.getFloat("Burn");
            this.ignited = t.getBoolean("Ignited"); this.doorOpen = t.getBoolean("Door");
            this.failure = t.hasKey("Fail") ? t.getString("Fail") : null;
            this.readDisplay(t);
        }

        @Override public NBTTagCompound getUpdateTag() { NBTTagCompound t = super.getUpdateTag(); t.setBoolean("Door", this.doorOpen); t.setInteger("FuelN", this.fuel.getStackInSlot(0).getCount()); this.writeDisplay(t); return t; }
        @Override public void handleUpdateTag(NBTTagCompound t) { this.doorOpen = t.getBoolean("Door"); this.clientFuel = t.getInteger("FuelN"); this.readDisplay(t); }
        @Nullable @Override public SPacketUpdateTileEntity getUpdatePacket() { return new SPacketUpdateTileEntity(this.pos, 0, this.getUpdateTag()); }
        @Override public void onDataPacket(NetworkManager net, SPacketUpdateTileEntity pkt) { this.handleUpdateTag(pkt.getNbtCompound()); }
        @Override public boolean shouldRefresh(World w, BlockPos p, IBlockState o, IBlockState n) { return o.getBlock() != n.getBlock(); }
        /** this firebox's own coal count (client: the pile seen through the window) */
        public int clientFuel;

        @Override public boolean hasCapability(Capability<?> cap, @Nullable EnumFacing f) {
            return cap == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY || cap == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY || super.hasCapability(cap, f);
        }

        @Nullable @Override public <T> T getCapability(Capability<T> cap, @Nullable EnumFacing f) {
            if (cap == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY) return CapabilityItemHandler.ITEM_HANDLER_CAPABILITY.cast(this.fuel);
            if (cap == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY) return CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY.cast(this.world == null ? this.water : this.controller().water);
            return super.getCapability(cap, f);
        }

        @SideOnly(Side.CLIENT) @Override public AxisAlignedBB getRenderBoundingBox() { return new AxisAlignedBB(this.pos).grow(1); }
    }

    // ------------------------------------------------------------------ the multiblock scan (BoilerMultiblockValidator)
    static final class Structure {
        static String lastMissing;
        final List<BlockPos> fireboxes, bodies, waterSources = new ArrayList<>();
        @Nullable BlockPos stack, takeoff, valve;
        final float heat, capacity; final int waterCapacity;

        Structure(List<BlockPos> fb, List<BlockPos> bodies, float heat, float capacity, int water) {
            this.fireboxes = fb; this.bodies = bodies; this.heat = heat; this.capacity = capacity; this.waterCapacity = water;
        }

        int sizeLevels() { return (int) Math.floor(this.capacity + 0.001f); }
        int fireLevels(int grade) { return (int) Math.floor(this.heat * FireboxTE.levelsPerFirebox(grade) + 0.001f); }
        int level(int grade) { return Math.max(0, Math.min(Math.min(this.sizeLevels(), this.fireLevels(grade)), MAX_LEVEL)); }
        float heatRatio() { float opt = this.capacity / 3f; return opt <= 0 ? 0 : this.heat / opt; }
        float temperatureCap() { return Math.min(1, this.heatRatio()); }
        float burnMultiplier() { return Math.max(1, this.heatRatio()); }

        @Nullable
        BlockPos stackTop(World w) {
            if (this.stack == null) return null;
            BlockPos p = this.stack;
            for (int i = 0; i < 6 && w.getBlockState(p.up()).getBlock() == LocoInit.SMOKESTACK; i++) p = p.up();
            return p;
        }

        @Nullable
        static Structure scan(World w, FireboxTE c) {
            List<BlockPos> fbs = c.members();
            int counted = Math.min(fbs.size(), 3);
            float heat = counted * 1.0f, capacity = counted * 0.25f;
            int water = Math.round(counted * 0.25f * BODY_WATER);
            List<BlockPos> bodies = new ArrayList<>();
            Set<BlockPos> seen = new HashSet<>(fbs);
            Deque<BlockPos> q = new ArrayDeque<>();
            for (BlockPos f : fbs) for (EnumFacing d : EnumFacing.VALUES) {
                BlockPos n = f.offset(d); IBlockState s = w.getBlockState(n);
                if (isBody(s) && (d.getAxis() == EnumFacing.Axis.Y || s.getValue(Body.AXIS) == d.getAxis() || s.getValue(Body.AXIS) == EnumFacing.Axis.Y) && seen.add(n)) q.add(n);
            }
            EnumFacing.Axis axis = null;
            while (!q.isEmpty() && bodies.size() < 256) {
                BlockPos p = q.poll(); IBlockState s = w.getBlockState(p);
                EnumFacing.Axis a = s.getValue(Body.AXIS);
                if (axis != null && a != axis) { lastMissing = "Line all boiler bodies up the same way"; return null; }
                axis = a;
                if (bodies.size() < 9) { capacity += 1; water += BODY_WATER; }
                bodies.add(p);
                for (EnumFacing d : EnumFacing.VALUES) {
                    BlockPos n = p.offset(d);
                    if (d.getAxis() == a && isBody(w.getBlockState(n)) && seen.add(n)) q.add(n);
                }
            }
            if (bodies.isEmpty()) { lastMissing = "Place a Boiler Body against the firebox"; return null; }
            if (axis != null) {
                int min = Integer.MAX_VALUE, max = Integer.MIN_VALUE;
                for (BlockPos p : bodies) { int v = axis == EnumFacing.Axis.X ? p.getX() : axis == EnumFacing.Axis.Y ? p.getY() : p.getZ(); min = Math.min(min, v); max = Math.max(max, v); }
                if (max - min + 1 > MAX_LENGTH) { lastMissing = "Boiler too long (max " + MAX_LENGTH + ")"; return null; }
            }
            Structure st = new Structure(fbs, bodies, heat, capacity, water);
            List<BlockPos> parts = new ArrayList<>(fbs); parts.addAll(bodies);
            Set<BlockPos> claimed = new HashSet<>(parts);
            for (BlockPos p : parts) for (EnumFacing d : EnumFacing.VALUES) {
                BlockPos n = p.offset(d);
                if (claimed.contains(n)) continue;
                IBlockState s = w.getBlockState(n);
                TileEntity te = w.getTileEntity(n);
                if (st.stack == null && d != EnumFacing.DOWN && s.getBlock() == LocoInit.SMOKESTACK) st.stack = n;
                else if (st.takeoff == null && te instanceof Takeoff) st.takeoff = n;
                else if (st.valve == null && te instanceof Valve) st.valve = n;
                else if (te instanceof Socket || te instanceof nl.melonstudios.create.tileentity.TileEntityFluidTank) st.waterSources.add(n);
                else continue;
                claimed.add(n);
            }
            return st;
        }
    }

    // ------------------------------------------------------------------ steam takeoff: boiler steam -> rotation
    public static class TakeoffBlock extends BlockKineticDirectionalBase implements ITileEntityProvider {
        public TakeoffBlock() { super(Material.IRON, MapColor.IRON); this.setSoundType(SoundType.METAL); this.setHardness(3.0F); }
        @Override public boolean hasShaftTowards(World w, BlockPos pos, IBlockState s, EnumFacing side) { return side == s.getValue(FACING); }
        @Override public EnumFacing.Axis getRotationAxis(IBlockState s) { return s.getValue(FACING).getAxis(); }
        @Override public TileEntity createNewTileEntity(World w, int meta) { return new Takeoff(); }
        @Override public boolean isOpaqueCube(IBlockState s) { return false; }
        @Override public boolean isFullCube(IBlockState s) { return false; }

        @Override
        public IBlockState getStateForPlacement(World w, BlockPos pos, EnumFacing face, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(FACING, face);   // shaft points away from the boiler it was put on
        }

        @Override
        public boolean onBlockActivated(World w, BlockPos pos, IBlockState s, EntityPlayer p, EnumHand hand, EnumFacing f, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND || !p.getHeldItem(hand).isEmpty()) return false;
            TileEntity te = w.getTileEntity(pos);
            if (!(te instanceof Takeoff)) return false;
            if (!w.isRemote) {
                Takeoff t = (Takeoff) te;
                t.regulator = t.regulator <= 0.25f ? 1f : t.regulator - 0.25f;
                t.markDirty();
                p.sendStatusMessage(new TextComponentString("Regulator " + (int) (t.regulator * 100) + "%"), true);
            }
            return true;
        }

        @Override
        public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) {
            tip.add(TextFormatting.GRAY + "Put on a boiler: turns its steam into rotation (" + (int) TAKEOFF_MIN + "-" + (int) TAKEOFF_MAX + " rpm by pressure)");
            tip.add(TextFormatting.DARK_GRAY + "Empty hand: regulator 100/75/50/25%. Stress = what the bogeys leave of the pool");
        }
    }

    public static class Takeoff extends TileEntityKineticGeneratorBase {
        float rpm, capacityRpm, regulator = 1f;
        int since = 60;

        void supply(float r, float suPerRpm) {
            this.since = 0;
            if (r == this.rpm && suPerRpm == this.capacityRpm) return;
            this.rpm = Math.max(0, r); this.capacityRpm = suPerRpm;
            this.updateGeneratedRotation();
        }

        float stressRatio() {
            return this.capacityRpm <= 0 || !this.hasNetwork() ? 0 : Math.min(1, this.lastStressApplied * Math.abs(this.getSpeed()) / Math.max(1, this.capacityRpm * this.rpm));
        }

        @Override
        public float getGeneratedSpeed() {
            IBlockState s = this.world == null ? null : this.world.getBlockState(this.pos);
            if (s == null || !(s.getBlock() instanceof TakeoffBlock)) return 0;
            return convertToDirection(this.rpm, s.getValue(BlockKineticDirectionalBase.FACING));
        }

        @Override public float calculateCapacity() { return this.lastCapacityProvided = this.capacityRpm; }

        @Override
        public void tick() {
            super.tick();
            if (this.world.isRemote || this.rpm <= 0) return;
            if (++this.since >= 60) { this.rpm = 0; this.capacityRpm = 0; this.updateGeneratedRotation(); }
        }

        @Override public NBTTagCompound writeToNBT(NBTTagCompound t) { super.writeToNBT(t); t.setFloat("Rpm", this.rpm); t.setFloat("Cap", this.capacityRpm); t.setFloat("Reg", this.regulator); return t; }
        @Override public void readFromNBT(NBTTagCompound t) { super.readFromNBT(t); this.rpm = t.getFloat("Rpm"); this.capacityRpm = t.getFloat("Cap"); this.regulator = t.hasKey("Reg") ? t.getFloat("Reg") : 1; }
    }

    // ------------------------------------------------------------------ simple attached parts
    /** a small facing block glued onto the boiler (safety valve, stocker, pipe connector, nozzle socket) */
    public abstract static class Attached extends Block implements ITileEntityProvider {
        public static final PropertyDirection FACING = PropertyDirection.create("facing");
        private final AxisAlignedBB[] boxes = new AxisAlignedBB[6];

        protected Attached(double w, double depth) {
            super(Material.IRON, MapColor.IRON);
            this.setSoundType(SoundType.METAL); this.setHardness(2.5F);
            this.setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.UP));
            double a = (1 - w) / 2, b = 1 - a;
            for (EnumFacing f : EnumFacing.VALUES) {   // sits on the face opposite FACING, sticks out toward FACING
                double x0 = a, y0 = a, z0 = a, x1 = b, y1 = b, z1 = b;
                switch (f) {
                    case UP: y0 = 0; y1 = depth; break; case DOWN: y0 = 1 - depth; y1 = 1; break;
                    case SOUTH: z0 = 0; z1 = depth; break; case NORTH: z0 = 1 - depth; z1 = 1; break;
                    case EAST: x0 = 0; x1 = depth; break; default: x0 = 1 - depth; x1 = 1;
                }
                this.boxes[f.getIndex()] = new AxisAlignedBB(x0, y0, z0, x1, y1, z1);
            }
        }

        @Override protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING); }
        @Override public int getMetaFromState(IBlockState s) { return s.getValue(FACING).getIndex(); }
        @Override @SuppressWarnings("deprecation") public IBlockState getStateFromMeta(int m) { return this.getDefaultState().withProperty(FACING, EnumFacing.getFront(m)); }
        @Override public IBlockState getStateForPlacement(World w, BlockPos pos, EnumFacing face, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) { return this.getDefaultState().withProperty(FACING, face); }
        @Override @SuppressWarnings("deprecation") public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return this.boxes[s.getValue(FACING).getIndex()]; }
        @Override public boolean isOpaqueCube(IBlockState s) { return false; }
        @Override public boolean isFullCube(IBlockState s) { return false; }
        @Override public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return BlockFaceShape.UNDEFINED; }
        @SideOnly(Side.CLIENT) @Override public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }
        @Override @SuppressWarnings("deprecation") public IBlockState withRotation(IBlockState s, Rotation r) { return s.withProperty(FACING, r.rotate(s.getValue(FACING))); }
    }

    /** Smart Safety Valve: opens toward burst pressure (75%+ of burst), sneak-click = manual blow-off, comparator = pressure */
    public static class ValveBlock extends Attached implements IGoggleInfo, Panels.Target {
        @Override public void panelSignal(World w, BlockPos pos, int power) { TileEntity te = w.getTileEntity(pos); if (te instanceof Valve) { ((Valve) te).manual = power > 0; te.markDirty(); } }
        public ValveBlock() { super(0.5, 0.75); }
        @Override public TileEntity createNewTileEntity(World w, int meta) { return new Valve(); }
        @Override public boolean hasComparatorInputOverride(IBlockState s) { return true; }
        @Override public int getComparatorInputOverride(IBlockState s, World w, BlockPos p) { TileEntity te = w.getTileEntity(p); return te instanceof Valve ? Math.round(((Valve) te).fraction * 15) : 0; }

        @Override
        public boolean onBlockActivated(World w, BlockPos pos, IBlockState s, EntityPlayer p, EnumHand hand, EnumFacing f, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND || !p.getHeldItem(hand).isEmpty()) return false;
            TileEntity te = w.getTileEntity(pos);
            if (te instanceof Valve && !w.isRemote) {
                Valve v = (Valve) te; v.manual = !v.manual; v.markDirty();
                p.sendStatusMessage(new TextComponentString(v.manual ? "Blowing off steam" : "Automatic (opens at 75% of burst)"), true);
            }
            return true;
        }

        @Override
        public List<String> getGoggleInfo(World w, BlockPos pos, IBlockState s) {
            TileEntity te = w.getTileEntity(pos);
            if (!(te instanceof Valve)) return Collections.emptyList();
            Valve v = (Valve) te;
            return Arrays.asList(TextFormatting.GOLD + "Smart Safety Valve", TextFormatting.GRAY + " Pressure " + TextFormatting.WHITE + Math.round(v.fraction * 100) + "% of burst",
                    TextFormatting.GRAY + (v.venting ? " Venting" : " Shut") + (v.manual ? " (manual)" : ""));
        }

        @Override
        public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) {
            tip.add(TextFormatting.GRAY + "Put on a boiler: vents steam before it bursts and the fire is snuffed out");
            tip.add(TextFormatting.DARK_GRAY + "Empty hand: manual blow-off. Comparator: pressure");
        }
    }

    public static class Valve extends TileEntity implements ITickable {
        boolean manual, venting; float fraction; int seen;
        float opening(float frac) { this.seen = 0; return this.manual ? 1 : Math.max(0, Math.min(1, (frac - 0.75f) / 0.2f)); }
        void setVenting(boolean v, float frac) {
            boolean ch = v != this.venting || Math.abs(frac - this.fraction) > 0.03f;
            this.venting = v; this.fraction = frac;
            if (ch) { IBlockState s = this.world.getBlockState(this.pos); this.world.notifyBlockUpdate(this.pos, s, s, 2); this.world.updateComparatorOutputLevel(this.pos, s.getBlock()); }
        }
        @Override public void update() {
            if (!this.world.isRemote) { if (++this.seen > 60 && this.venting) this.setVenting(false, 0); return; }
            if (this.venting) {
                EnumFacing f = this.world.getBlockState(this.pos).getValue(Attached.FACING);
                this.world.spawnParticle(EnumParticleTypes.CLOUD, this.pos.getX() + 0.5 + f.getFrontOffsetX() * 0.4, this.pos.getY() + 0.5 + f.getFrontOffsetY() * 0.4, this.pos.getZ() + 0.5 + f.getFrontOffsetZ() * 0.4,
                        f.getFrontOffsetX() * 0.2, 0.05 + f.getFrontOffsetY() * 0.2, f.getFrontOffsetZ() * 0.2);
                if (this.world.rand.nextInt(10) == 0) this.world.playSound(this.pos.getX() + 0.5, this.pos.getY() + 0.5, this.pos.getZ() + 0.5, SoundEvents.BLOCK_FIRE_EXTINGUISH, SoundCategory.BLOCKS, 0.3f, 1.6f, false);
            }
        }
        @Override public NBTTagCompound writeToNBT(NBTTagCompound t) { super.writeToNBT(t); t.setBoolean("Manual", this.manual); t.setBoolean("Vent", this.venting); t.setFloat("Frac", this.fraction); return t; }
        @Override public void readFromNBT(NBTTagCompound t) { super.readFromNBT(t); this.manual = t.getBoolean("Manual"); this.venting = t.getBoolean("Vent"); this.fraction = t.getFloat("Frac"); }
        @Override public NBTTagCompound getUpdateTag() { return this.writeToNBT(new NBTTagCompound()); }
        @Nullable @Override public SPacketUpdateTileEntity getUpdatePacket() { return new SPacketUpdateTileEntity(this.pos, 0, this.getUpdateTag()); }
        @Override public void onDataPacket(NetworkManager n, SPacketUpdateTileEntity p) { this.readFromNBT(p.getNbtCompound()); }
    }

    /** Firebox Stocker: a 9-slot fuel store that keeps the firebox it faces topped up (chutes / hoppers fill it) */
    public static class StockerBlock extends Attached {
        public StockerBlock() { super(1.0, 1.0); }
        @Override public TileEntity createNewTileEntity(World w, int meta) { return new Stocker(); }
        @Override public IBlockState getStateForPlacement(World w, BlockPos pos, EnumFacing face, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) { return this.getDefaultState().withProperty(FACING, face.getOpposite()); }
        @Override public boolean isOpaqueCube(IBlockState s) { return true; }
        @Override public boolean isFullCube(IBlockState s) { return true; }
        @Override public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return BlockFaceShape.SOLID; }
        @Override public void breakBlock(World w, BlockPos pos, IBlockState s) {
            TileEntity te = w.getTileEntity(pos);
            if (te instanceof Stocker) for (int i = 0; i < 9; i++) InventoryHelper.spawnItemStack(w, pos.getX(), pos.getY(), pos.getZ(), ((Stocker) te).inv.getStackInSlot(i));
            super.breakBlock(w, pos, s);
        }
        @Override
        public boolean onBlockActivated(World w, BlockPos pos, IBlockState s, EntityPlayer p, EnumHand hand, EnumFacing f, float hx, float hy, float hz) {
            TileEntity te = w.getTileEntity(pos);
            if (!(te instanceof Stocker)) return false;
            ItemStack held = p.getHeldItem(hand);
            if (w.isRemote) return FireboxTE.isFuel(held) || held.isEmpty();
            if (FireboxTE.isFuel(held)) {
                ItemStack rest = held.copy();
                for (int i = 0; i < 9 && !rest.isEmpty(); i++) rest = ((Stocker) te).inv.insertItem(i, rest, false);
                if (!p.capabilities.isCreativeMode) p.setHeldItem(hand, rest);
                return true;
            }
            if (held.isEmpty()) {
                int n = 0; for (int i = 0; i < 9; i++) n += ((Stocker) te).inv.getStackInSlot(i).getCount();
                p.sendStatusMessage(new TextComponentString("Stocker: " + n + " fuel"), true);
                return true;
            }
            return false;
        }
        @Override public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) {
            tip.add(TextFormatting.GRAY + "Face it at a firebox: keeps the firebox stoked from 9 slots of fuel");
            tip.add(TextFormatting.DARK_GRAY + "Fill it by hand, chute, hopper or funnel");
        }
    }

    public static class Stocker extends TileEntity implements ITickable {
        final ItemStackHandler inv = new ItemStackHandler(9) {
            @Override public boolean isItemValid(int slot, ItemStack s) { return FireboxTE.isFuel(s); }
            @Override protected void onContentsChanged(int slot) { Stocker.this.markDirty(); }
        };
        @Override public void update() {
            if (this.world.isRemote || this.world.getTotalWorldTime() % 10 != 0) return;
            IBlockState s = this.world.getBlockState(this.pos);
            TileEntity te = this.world.getTileEntity(this.pos.offset(s.getValue(Attached.FACING)));
            if (!(te instanceof FireboxTE)) return;
            ItemStackHandler box = ((FireboxTE) te).fuel;
            for (int i = 0; i < 9; i++) {
                ItemStack st = this.inv.getStackInSlot(i);
                if (st.isEmpty()) continue;
                ItemStack rest = box.insertItem(0, st.copy().splitStack(Math.min(8, st.getCount())), false);
                int moved = Math.min(8, st.getCount()) - rest.getCount();
                if (moved > 0) { this.inv.extractItem(i, moved, false); return; }
            }
        }
        @Override public boolean hasCapability(Capability<?> c, @Nullable EnumFacing f) { return c == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY || super.hasCapability(c, f); }
        @Nullable @Override public <T> T getCapability(Capability<T> c, @Nullable EnumFacing f) { return c == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY ? CapabilityItemHandler.ITEM_HANDLER_CAPABILITY.cast(this.inv) : super.getCapability(c, f); }
        @Override public NBTTagCompound writeToNBT(NBTTagCompound t) { super.writeToNBT(t); t.setTag("Inv", this.inv.serializeNBT()); return t; }
        @Override public void readFromNBT(NBTTagCompound t) { super.readFromNBT(t); this.inv.deserializeNBT(t.getCompoundTag("Inv")); }
    }

    /**
     * Nozzle Socket (17 colours, upstream's water hatch / injector) and Barrel Pipe Connector: a water inlet on the boiler
     * with its own 8000 mB tank. Pipes, hoses and buckets fill it; the boiler draws from it.
     */
    public static class SocketBlock extends Attached implements Painted, IGoggleInfo {
        public final String color; final boolean connector;
        public SocketBlock(String color, boolean connector) { super(connector ? 0.5 : 0.75, connector ? 0.5 : 0.375); this.color = color; this.connector = connector; }
        @Override public String color() { return this.color; }
        @Override public TileEntity createNewTileEntity(World w, int meta) { return new Socket(); }

        @Override
        public boolean onBlockActivated(World w, BlockPos pos, IBlockState s, EntityPlayer p, EnumHand hand, EnumFacing f, float hx, float hy, float hz) {
            TileEntity te = w.getTileEntity(pos);
            ItemStack held = p.getHeldItem(hand);
            if (!(te instanceof Socket) || held.isEmpty()) return false;
            return net.minecraftforge.fluids.FluidUtil.interactWithFluidHandler(p, hand, ((Socket) te).tank);
        }

        @Override
        public List<String> getGoggleInfo(World w, BlockPos pos, IBlockState s) {
            TileEntity te = w.getTileEntity(pos);
            if (!(te instanceof Socket)) return Collections.emptyList();
            FluidTank t = ((Socket) te).tank;
            return Arrays.asList(TextFormatting.GOLD + "Fluid Container Info:", TextFormatting.GRAY + (t.getFluid() == null ? " Empty" : " " + t.getFluid().getLocalizedName()),
                    " " + TextFormatting.GOLD + t.getFluidAmount() + "mB" + TextFormatting.GRAY + " / " + t.getCapacity() + "mB");
        }

        @Override
        public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) {
            tip.add(TextFormatting.GRAY + (this.connector ? "Pipe inlet for a boiler body" : "Water injector: put it on a boiler, feed it water"));
            tip.add(TextFormatting.DARK_GRAY + "Holds " + BODY_WATER + " mB. Pipes, hoses, buckets, pumps (>= 32 rpm industrial pump)");
        }
    }

    public static class Socket extends TileEntity {
        public final FluidTank tank = new FluidTank(BODY_WATER) {
            @Override protected void onContentsChanged() { Socket.this.markDirty(); }
        };
        @Override public boolean hasCapability(Capability<?> c, @Nullable EnumFacing f) { return c == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY || super.hasCapability(c, f); }
        @Nullable @Override public <T> T getCapability(Capability<T> c, @Nullable EnumFacing f) { return c == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY ? CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY.cast(this.tank) : super.getCapability(c, f); }
        @Override public NBTTagCompound writeToNBT(NBTTagCompound t) { super.writeToNBT(t); this.tank.writeToNBT(t); return t; }
        @Override public void readFromNBT(NBTTagCompound t) { super.readFromNBT(t); this.tank.readFromNBT(t); }
    }
}
