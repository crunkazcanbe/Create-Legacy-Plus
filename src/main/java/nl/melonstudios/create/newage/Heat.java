package nl.melonstudios.create.newage;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.PotionEffect;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.ItemStackHandler;
import nl.melonstudios.create.block.BlockBlazeBurner;
import nl.melonstudios.create.init.ItemInit;
import nl.melonstudios.create.legacyplus.LPTileBase;
import nl.melonstudios.create.util.interfaces.IHeatProvider;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Create: New Age heat: HeatBlockEntity (heat averages with every connected neighbour once a second, overheating
 * turns a block into lava), heat pipes (+ passive heat from fire / lava / blaze burners below), heat pump, boiler
 * heater, solar heating plates, and the nuclear reactor (rods, fuel acceptor, heat vent, radiation).
 * Based on Create: New Age by Antarctic Gardens (BSD-3-Clause).
 */
public final class Heat {
    private Heat() { }

    /** CNA HeatBlockEntity; "from" is the direction from the other block into this one */
    public interface HeatTE {
        float getHeat();

        void setHeat(float heat);

        default void addHeat(float amount) { this.setHeat(this.getHeat() + amount); }

        default boolean canConnect(EnumFacing from) { return true; }

        default boolean canAdd(EnumFacing from) { return this.canConnect(from); }

        default float maxHeat() { return 10_000; }

        /** heat levels shown in goggles (heater / stirling), null = none */
        @Nullable
        default float[] tiers() { return null; }

        default float tierHeat() { return this.getHeat(); }

        default float perSecond() { return 0; }

        default String perSecondKey() { return "create.newage.generating"; }
    }

    static String f1(float v) { return String.format(Locale.ROOT, "%.1f", v); }

    public static List<String> goggles(@Nullable TileEntity te) {
        if (!(te instanceof HeatTE)) return Collections.emptyList();
        HeatTE h = (HeatTE) te;
        List<String> l = new ArrayList<>();
        float max = (float) (h.maxHeat() * NAConfig.overheatingMultiplier);
        TextFormatting c = max < 0 ? TextFormatting.AQUA : h.getHeat() >= max ? TextFormatting.DARK_RED : h.getHeat() >= max * 0.9 ? TextFormatting.RED
                : h.getHeat() >= max * 0.75 ? TextFormatting.GOLD : h.getHeat() >= max * 0.65 ? TextFormatting.YELLOW : TextFormatting.AQUA;
        l.add(" " + c + NAInit.tr("create.newage.temperature", f1(h.getHeat())) + TextFormatting.DARK_GRAY + " / "
                + NAInit.tr("create.newage.temperature", max > 0 ? f1(max) : "∞"));
        float[] tiers = h.tiers();
        if (tiers != null) {
            float th = h.tierHeat();
            for (int i = 0; i < tiers.length; i++) {
                float next = i + 1 < tiers.length ? tiers[i + 1] : Float.MAX_VALUE;
                boolean at = tiers[i] <= th && next > th;
                l.add((at ? TextFormatting.GRAY + "> " : TextFormatting.DARK_GRAY + "   ") + NAInit.tr("create.newage.temperature", f1(tiers[i])));
            }
        }
        if (Math.abs(h.perSecond()) > 0.05F) {
            l.add(" " + TextFormatting.GRAY + NAInit.tr(h.perSecondKey()));
            l.add("  " + TextFormatting.AQUA + NAInit.tr("create.newage.temperature.ps", f1(h.perSecond())));
        }
        return l;
    }

    static <T extends TileEntity & HeatTE> boolean overheat(T self) {
        double m = NAConfig.overheatingMultiplier;
        return m > 0 && self.getHeat() > self.maxHeat() * m;
    }

    /** CNA HeatBlockEntity#handleOverheat: melt into lava */
    static <T extends TileEntity & HeatTE> void meltIfHot(T self) {
        if (overheat(self)) self.getWorld().setBlockState(self.getPos(), Blocks.LAVA.getDefaultState(), 3);
    }

    /** CNA transferAround: average with every neighbour both sides agree on */
    static <T extends TileEntity & HeatTE> void transferAround(T self) {
        float total = self.getHeat();
        int n = 1;
        HeatTE[] set = new HeatTE[6];
        for (EnumFacing d : EnumFacing.VALUES) {
            TileEntity te = self.getWorld().getTileEntity(self.getPos().offset(d));
            if (te instanceof HeatTE && te != self && ((HeatTE) te).canAdd(d) && self.canAdd(d.getOpposite())) {
                set[d.getIndex()] = (HeatTE) te;
                total += ((HeatTE) te).getHeat();
                n++;
            }
        }
        average(self, total, n, set);
    }

    static void average(HeatTE self, float total, int n, HeatTE[] set) {
        float each = total / n;
        self.setHeat(each);
        for (HeatTE h : set) if (h != null) h.setHeat(each);
    }

    /** CNA trySync: heat values reach goggles every 8 s (staggered per block) */
    static void trySync(LPTileBase te) {
        if (Math.floorMod(te.getWorld().getTotalWorldTime() + te.getPos().hashCode(), 160) == 0) te.sync();
    }

    static boolean isSecond(TileEntity te) { return (te.getWorld().getTotalWorldTime() + (te.getPos().hashCode() & 15)) % 20 == 0; }

    /** Create's BoilerHeater#findHeat on the block below: -1 none, 0 passive, 1 kindled, 2 seething */
    static int passiveHeat(World w, BlockPos p) {
        IBlockState s = w.getBlockState(p);
        Block b = s.getBlock();
        if (b instanceof BlockBlazeBurner) {
            BlockBlazeBurner.Variant v = s.getValue(BlockBlazeBurner.VARIANT);
            return v == BlockBlazeBurner.Variant.EMPTY ? -1 : v == BlockBlazeBurner.Variant.SUPERHEATED ? 2 : v == BlockBlazeBurner.Variant.HEATED ? 1 : 0;
        }
        if (b instanceof NABlocks.Heater) return s.getValue(NABlocks.Heater.BLAZE).ordinal() - 1;
        if (b instanceof IHeatProvider) return ((IHeatProvider) b).getHeat(w, p, s);
        return b == Blocks.FIRE || b == Blocks.LAVA || b == Blocks.FLOWING_LAVA || b == Blocks.MAGMA ? 0 : -1;
    }

    static void swap(World w, BlockPos pos, IBlockState to) {
        TileEntity te = w.getTileEntity(pos);
        float heat = te instanceof HeatTE ? ((HeatTE) te).getHeat() : 0;
        w.setBlockState(pos, to, 3);
        TileEntity n = w.getTileEntity(pos);
        if (n instanceof HeatTE) ((HeatTE) n).setHeat(heat);
    }

    static void heatAround(World w, BlockPos pos, float amount) {
        for (EnumFacing d : EnumFacing.VALUES) {
            TileEntity te = w.getTileEntity(pos.offset(d));
            if (te instanceof HeatTE) {
                ((HeatTE) te).addHeat(amount);
                if (te instanceof LPTileBase) ((LPTileBase) te).sync();
            }
        }
    }

    // ------------------------------------------------------------------------------------------------ base
    public abstract static class Base extends LPTileBase implements ITickable, HeatTE {
        public float heat, rate;

        @Override
        public float getHeat() { return this.heat; }

        @Override
        public void setHeat(float heat) {
            this.heat = heat;
            this.markDirty();
        }

        @Override
        public float perSecond() { return this.rate; }

        @Override
        protected void save(NBTTagCompound tag) {
            tag.setFloat("Heat", this.heat);
            tag.setFloat("Rate", this.rate);
        }

        @Override
        protected void load(NBTTagCompound tag) {
            this.heat = tag.getFloat("Heat");
            this.rate = tag.getFloat("Rate");
        }

        @Override
        public void update() {
            if (this.world.isRemote) return;
            if (isSecond(this)) this.second();
            // checked every tick: inside the once-a-second branch the two staggers almost never lined up, so goggles read 0
            if (!this.isInvalid() && this.world.getTileEntity(this.pos) == this) trySync(this);
        }

        protected abstract void second();
    }

    /** heat pipe / encased heat pipe (HeatPipeBlock ticker) */
    public static class PipeTE extends Base {
        @Override
        protected void second() {
            int h = passiveHeat(this.world, this.pos.down());
            double loss = NAConfig.passivePipeHeatLoss;
            this.heat = (float) Math.max(0, this.heat - loss);
            float gen = 0;
            if (h >= 0) {
                gen = (float) ((1 + h * 3) * 6 * NAConfig.passiveHeatSourceMultiplier);
                gen = (float) Math.max(Math.min(gen, (2 + Math.pow(2, h)) * 300 - this.heat), 0);
                this.heat += gen;
            }
            this.rate = gen - (float) loss;
            transferAround(this);
            meltIfHot(this);
        }
    }

    public static class PumpTE extends Base {
        @Override
        public boolean canAdd(EnumFacing from) { return from != this.facing().getOpposite(); }

        EnumFacing facing() {
            IBlockState s = this.world.getBlockState(this.pos);
            return s.getBlock() instanceof NABlocks.HeatPump ? s.getValue(NABlocks.FACING) : EnumFacing.NORTH;
        }

        @Override
        public String perSecondKey() { return "create.newage.pump"; }

        @Override
        protected void second() {
            this.rate = 0;
            EnumFacing f = this.facing();
            TileEntity te = this.world.getTileEntity(this.pos.offset(f));
            if (te instanceof HeatTE && ((HeatTE) te).canAdd(f)) {
                HeatTE h = (HeatTE) te;
                float ht = Math.min(this.heat, h.maxHeat() - h.getHeat());
                if (ht > 0) {
                    h.addHeat(ht);
                    this.rate = ht;
                    this.heat -= ht;
                }
                if (this.heat > 0) this.heat = Math.max(0, this.heat - 4);
            }
            meltIfHot(this);
        }
    }

    /** HeaterBlock ticker: spends heat on blaze levels 50 / 100 / 400 / 500 per second (x boilerRequiredHeatMultiplier) */
    public static class HeaterTE extends Base {
        @Override
        public boolean canConnect(EnumFacing from) { return from != EnumFacing.DOWN; }

        @Nullable
        @Override
        public float[] tiers() {
            float m = (float) NAConfig.boilerRequiredHeatMultiplier;
            return new float[]{50 * m, 100 * m, 400 * m, 500 * m};
        }

        @Override
        public float tierHeat() { return this.rate; }

        @Override
        public String perSecondKey() { return "create.newage.releasing"; }

        @Override
        protected void second() {
            transferAround(this);
            meltIfHot(this);
            if (this.isInvalid() || this.world.getTileEntity(this.pos) != this) return;
            double m = NAConfig.boilerRequiredHeatMultiplier;
            NABlocks.Heater.Level l;
            float spend;
            if (this.heat > 500 * m) { l = NABlocks.Heater.Level.SEETHING; spend = (float) (500 * m); }
            else if (this.heat > 400 * m) { l = NABlocks.Heater.Level.KINDLED; spend = (float) (400 * m); }
            else if (this.heat > 100 * m) { l = NABlocks.Heater.Level.FADING; spend = (float) (100 * m); }
            else if (this.heat > 50 * m) { l = NABlocks.Heater.Level.SMOULDERING; spend = (float) (50 * m); }
            else { l = NABlocks.Heater.Level.NONE; spend = 0; }
            this.heat -= spend;
            this.rate = spend;
            IBlockState s = this.world.getBlockState(this.pos);
            if (s.getBlock() instanceof NABlocks.Heater && s.getValue(NABlocks.Heater.BLAZE) != l)
                this.world.setBlockState(this.pos, s.withProperty(NABlocks.Heater.BLAZE, l), 3);
        }
    }

    public static class SolarTE extends Base {
        private int perSecondBase;

        public SolarTE() { this(20); }

        public SolarTE(int perSecond) { this.perSecondBase = perSecond; }

        @Override
        public boolean canConnect(EnumFacing from) { return from != EnumFacing.DOWN; }

        @Override
        protected void save(NBTTagCompound tag) {
            super.save(tag);
            tag.setInteger("Base", this.perSecondBase);
        }

        @Override
        protected void load(NBTTagCompound tag) {
            super.load(tag);
            if (tag.hasKey("Base")) this.perSecondBase = tag.getInteger("Base");
        }

        @Override
        protected void second() {
            double g = this.perSecondBase * NAConfig.solarPanelHeatMultiplier;
            int dark = this.world.getSkylightSubtracted() * 2;
            transferAround(this);
            meltIfHot(this);
            float light = this.world.getLightFor(EnumSkyBlock.SKY, this.pos.up()) - dark;
            this.rate = (float) Math.max((light / 15F) * g - Math.max(0, this.heat - 20 * g), 0);
            this.addHeat(this.rate);
        }
    }

    // ------------------------------------------------------------------------------------------------ reactor
    public static final int MAX_FUEL = 172800, FUEL_PER_ITEM = 28800;

    static boolean isFuel(ItemStack s) { return s.getItem() == NAInit.NUCLEAR_FUEL; }

    /** reactor rod: burns fuel, +reactorRodHeat per tick, averages heat with neighbour rods every 2 s, radiates */
    public static class RodTE extends LPTileBase implements ITickable, HeatTE {
        public float heat;
        public int fuel;
        public double last;
        private int twoSeconds;

        @Override
        public float getHeat() { return this.heat; }

        @Override
        public void setHeat(float heat) {
            this.heat = heat;
            this.markDirty();
        }

        @Override
        public float maxHeat() { return 26000; }

        @Override
        public float perSecond() { return (float) (this.last * 20); }

        @Override
        public void update() {
            if (this.world.isRemote) return;
            IBlockState s = this.world.getBlockState(this.pos);
            if (!(s.getBlock() instanceof NABlocks.ReactorRod)) return;
            double m = NAConfig.overheatingMultiplier;
            this.last = this.fuel > 0 ? NAConfig.reactorRodHeat : 0;
            if (m > 0 && this.heat > 16000 * m) {
                this.last -= NAConfig.reactorRodHeatLoss;
                if (overheat(this)) {
                    float r = (float) (NAConfig.radiationDamageExplosionScale * NAConfig.reactorOverheatExplosionMultiplier);
                    NABlocks.ReactorRod.explode(this.world, this.pos, r, NAConfig.radiationDamageExplosionFire && NAConfig.reactorOverheatExplosionMultiplier > 0);
                    return;
                }
            }
            boolean working = s.getValue(NABlocks.ReactorRod.LIT);
            if (++this.twoSeconds > 40) {
                this.twoSeconds = 0;
                float total = this.heat;
                int n = 1;
                HeatTE[] set = new HeatTE[6];
                for (EnumFacing d : EnumFacing.VALUES) {
                    TileEntity te = this.world.getTileEntity(this.pos.offset(d));
                    if (te instanceof RodTE) { set[d.getIndex()] = (RodTE) te; total += ((RodTE) te).heat; n++; }
                }
                average(this, total, n, set);
                if (working) radiate(8, this.world, this.pos);
                this.sync();
            }
            if (this.fuel > 0) {
                this.fuel--;
                if (!working) this.world.setBlockState(this.pos, s.withProperty(NABlocks.ReactorRod.LIT, true), 3);
                this.heat += (float) this.last;
                this.markDirty();
            } else if (working) {
                this.world.setBlockState(this.pos, s.withProperty(NABlocks.ReactorRod.LIT, false), 3);
            }
        }

        @Override
        protected void save(NBTTagCompound tag) {
            tag.setFloat("Heat", this.heat);
            tag.setInteger("Fuel", this.fuel);
            tag.setDouble("Last", this.last);
        }

        @Override
        protected void load(NBTTagCompound tag) {
            this.heat = tag.getFloat("Heat");
            this.fuel = tag.getInteger("Fuel");
            this.last = tag.getDouble("Last");
        }
    }

    /** RodFindingReactorBlockEntity#findRods: a straight line of rods out of this block */
    static void findRods(World w, BlockPos from, EnumFacing d, List<RodTE> out) {
        BlockPos p = from.offset(d);
        for (int c = 0; c < NAConfig.maxRodsInDirection; c++) {
            TileEntity te = w.getTileEntity(p);
            if (!(te instanceof RodTE)) return;
            out.add((RodTE) te);
            p = p.offset(d);
        }
    }

    public static class AcceptorTE extends LPTileBase implements ITickable {
        public final ItemStackHandler inv = new ItemStackHandler(1) {
            @Override
            public boolean isItemValid(int slot, ItemStack stack) { return isFuel(stack); }

            @Override
            public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) { return isFuel(stack) ? super.insertItem(slot, stack, simulate) : stack; }

            @Override
            protected void onContentsChanged(int slot) { AcceptorTE.this.markDirty(); }
        };
        private int ticks;

        @Override
        public void update() {
            if (this.world.isRemote || --this.ticks > 0) return;
            this.ticks = 20;
            List<RodTE> rods = new ArrayList<>();
            for (EnumFacing d : EnumFacing.VALUES) findRods(this.world, this.pos, d, rods);
            if (rods.isEmpty()) return;
            int had = 0;
            for (RodTE r : rods) had += r.fuel;
            int need = MAX_FUEL * rods.size() - had;
            ItemStack s = this.inv.getStackInSlot(0);
            int use = isFuel(s) ? Math.min(s.getCount(), need / FUEL_PER_ITEM) : 0;
            if (use <= 0) return;
            this.inv.extractItem(0, use, false);
            int each = (had + use * FUEL_PER_ITEM) / rods.size();
            for (RodTE r : rods) { r.fuel = each; r.markDirty(); }
        }

        @Override
        public boolean hasCapability(Capability<?> cap, @Nullable EnumFacing side) {
            return cap == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY || super.hasCapability(cap, side);
        }

        @Nullable
        @Override
        public <T> T getCapability(Capability<T> cap, @Nullable EnumFacing side) {
            return cap == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY ? CapabilityItemHandler.ITEM_HANDLER_CAPABILITY.cast(this.inv) : super.getCapability(cap, side);
        }

        @Override
        protected void save(NBTTagCompound tag) { tag.setTag("Inv", this.inv.serializeNBT()); }

        @Override
        protected void load(NBTTagCompound tag) { this.inv.deserializeNBT(tag.getCompoundTag("Inv")); }
    }

    /** heat vent: pulls rod heat (up to its own cap) and shares it with pipes / non-rod heat blocks */
    public static class VentTE extends Base {
        @Override
        public boolean canConnect(EnumFacing from) {
            IBlockState s = this.world.getBlockState(this.pos);
            return !(s.getBlock() instanceof NABlocks.ReactorPort) || from != s.getValue(NABlocks.FACING);
        }

        @Override
        public String perSecondKey() { return "create.newage.extracting"; }

        @Override
        protected void second() {
            meltIfHot(this);
            if (this.isInvalid() || this.world.getTileEntity(this.pos) != this) return;
            this.rate = 0;
            float total = this.heat;
            int n = 1;
            HeatTE[] set = new HeatTE[6];
            for (EnumFacing d : EnumFacing.VALUES) {
                TileEntity te = this.world.getTileEntity(this.pos.offset(d));
                if (te instanceof HeatTE && !(te instanceof RodTE) && ((HeatTE) te).canAdd(d)) { set[d.getIndex()] = (HeatTE) te; total += ((HeatTE) te).getHeat(); n++; }
            }
            average(this, total, n, set);
            List<RodTE> rods = new ArrayList<>();
            for (EnumFacing d : EnumFacing.VALUES) findRods(this.world, this.pos, d, rods);
            float cap = NAConfig.overheatingMultiplier > 0 ? (float) (this.maxHeat() * NAConfig.overheatingMultiplier) : Float.MAX_VALUE;
            for (RodTE r : rods) {
                float t = Math.min(r.heat, cap - this.heat);
                if (t <= 0) break;
                r.heat -= t;
                r.markDirty();
                this.rate += t;
                this.heat += t;
            }
        }
    }

    // ------------------------------------------------------------------------------------------------ radiation
    static boolean stopsRadiation(IBlockState s) {
        Block b = s.getBlock();
        return b == NAInit.REACTOR_CASING || b == NAInit.REACTOR_GLASS || b == NAInit.REACTOR_ROD || b == NAInit.REACTOR_FUEL_ACCEPTOR
                || b == NAInit.REACTOR_HEAT_VENT || b == NAInit.REACTOR_ENCASED_HEAT_PIPE;
    }

    /** hazmat = full leather armour, goggles allowed on the head (CNA's hazmat_suit tag) */
    static boolean resistant(EntityLivingBase e) {
        if (e instanceof EntityPlayer && (((EntityPlayer) e).isCreative() || ((EntityPlayer) e).isSpectator())) return true;
        for (EntityEquipmentSlot slot : new EntityEquipmentSlot[]{EntityEquipmentSlot.HEAD, EntityEquipmentSlot.CHEST, EntityEquipmentSlot.LEGS, EntityEquipmentSlot.FEET}) {
            ItemStack s = e.getItemStackFromSlot(slot);
            boolean ok = s.getItem() == Items.LEATHER_HELMET || s.getItem() == Items.LEATHER_CHESTPLATE || s.getItem() == Items.LEATHER_LEGGINGS
                    || s.getItem() == Items.LEATHER_BOOTS || s.getItem() == ItemInit.GOGGLES;
            if (!ok) return false;
        }
        return true;
    }

    /** NuclearUtil#createRadiation: rays from the six faces to each mob's eyes, blocked by reactor blocks */
    static void radiate(int length, World w, BlockPos pos) {
        if (w.isRemote) return;
        for (EntityLivingBase e : w.getEntitiesWithinAABB(EntityLivingBase.class, new AxisAlignedBB(pos).grow(length))) {
            if (resistant(e)) continue;
            Vec3d eye = e.getPositionEyes(1F);
            for (EnumFacing d : EnumFacing.VALUES) {
                if (stopsRadiation(w.getBlockState(pos.offset(d)))) continue;
                Vec3d start = new Vec3d(pos).addVector(0.5 + d.getFrontOffsetX() * 0.5, 0.5 + d.getFrontOffsetY() * 0.5, 0.5 + d.getFrontOffsetZ() * 0.5);
                double dist = eye.distanceTo(start);
                if (dist > length || blocked(w, start, eye, pos)) continue;
                e.addPotionEffect(new PotionEffect(NAInit.RADIATION, 400, 1));
                break;
            }
        }
    }

    private static boolean blocked(World w, Vec3d a, Vec3d b, BlockPos self) {
        double dist = a.distanceTo(b);
        int steps = MathHelper.ceil(dist * 4);
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int i = 1; i < steps; i++) {
            double t = i / (double) steps;
            m.setPos(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t, a.z + (b.z - a.z) * t);
            if (!m.equals(self) && stopsRadiation(w.getBlockState(m))) return true;
        }
        return false;
    }
}
