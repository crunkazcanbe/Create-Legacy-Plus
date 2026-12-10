package nl.melonstudios.create.aeronautics;

import com.melonstudios.melonlib.network.TrackedByteBuf;
import io.netty.buffer.ByteBuf;
import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import nl.melonstudios.create.block.BlockKineticDirectionalBase;
import nl.melonstudios.create.tileentity.TileEntityKinetic;
import nl.melonstudios.create.tileentity.TileEntityKineticGeneratorBase;
import nl.melonstudios.create.tileentity.marker.ITileEntityWithSubInteractions;
import nl.melonstudios.create.util.SubInteractionBox;
import nl.melonstudios.create.util.interfaces.IRotate;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.valkyrienskies.mod.common.block.IBlockTorqueProvider;
import org.valkyrienskies.mod.common.physics.PhysicsCalculations;
import org.valkyrienskies.mod.common.ships.ship_world.PhysicsObject;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Port of "Create Aeronautics: Transmission & Linkage" by enxv233 (github userenxv/aeronautics-utility-objects),
 * CC BY-NC 4.0: code ideas and art used with credit, NOT FOR SALE (see META-INF/transmission_linkage/NOTICE.txt).
 * Upstream joins Sable sub-levels with real constraints; here every link is a pair of spring-damper forces on our
 * Valkyrien Skies ships (AeroJoints.link), run by the hub of the ship each head sits on. A head in the world is a
 * fixed anchor.
 * <ul>
 * <li>Pneumatic Connection Head + Pneumatic Rod (and the stiff Creative Pneumatic Rod): a rod that holds the two heads
 * at its expected length (wrench-scroll the head), with a return force (click) and stretch resistance (sneak-wrench).
 * Its ends are ball joints, so it can push a flap on a Swivel Bearing round, lower landing gear, open a cargo ramp.</li>
 * <li>Pneumatic Regulator behind a head (facing into it): with its shaft turning, redstone sets the rod's length
 * between the expected length and expected + stroke (wrench-scroll the regulator); the shaft speed sets how fast.</li>
 * <li>Universal Joint Head + Brass / Andesite Universal Joint Rod: rotation into one head's back comes out of the
 * other's back, across two ships that move against each other. Brass = elastic short link; andesite = holds the
 * linked length and breaks past 2.5 blocks of strain.</li>
 * </ul>
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public final class AeroLinkage {
    private AeroLinkage() { }

    public static final int ROD_PNEUMATIC = 1, ROD_CREATIVE = 2, ROD_BRASS = 3, ROD_ANDESITE = 4;
    static final double[] FORCE_HZ = {0, 0.5, 0.9, 1.4, 2.2, 3.2};
    static final double[] RESIST_ZETA = {0, 0.25, 0.45, 0.7, 1.0, 1.4};

    /** head id -> loaded head, [0] server [1] client */
    @SuppressWarnings("unchecked")
    static final Map<UUID, Linked>[] HEADS = new Map[]{new ConcurrentHashMap<>(), new ConcurrentHashMap<>()};
    /** a player's first picked head */
    static final Map<UUID, UUID> PICKED = new ConcurrentHashMap<>();

    /** what both head tiles share (they pair with each other only by kind) */
    public interface Linked {
        UUID self();
        @Nullable UUID partner();
        void setPartner(@Nullable UUID p, int rod, double length);
        int rod();
        Vector3d attach();
        World world();
        BlockPos pos();
        boolean invalid();
        boolean jointHead();
    }

    @Nullable
    static Linked live(World w, @Nullable UUID id) {
        if (id == null) return null;
        Linked l = HEADS[w.isRemote ? 1 : 0].get(id);
        return l == null || l.invalid() || l.world() != w ? null : l;
    }

    static Vector3d worldAttach(Linked l) {
        Vector3d v = AeroJoints.worldPos(l.world(), l.pos(), l.attach());
        return v == null ? l.attach() : v;
    }

    /** rod item on a head: first click picks it, the second click on another head of the same kind links them */
    static void useRod(EntityPlayer player, Linked here, int rod, ItemStack stack) {
        boolean joint = rod == ROD_BRASS || rod == ROD_ANDESITE;
        if (joint != here.jointHead()) { AeroBlocks.say(player, "create.linkage.same_type"); return; }
        UUID first = PICKED.remove(player.getUniqueID());
        Linked o = live(here.world(), first);
        if (o == null || o == here) {
            PICKED.put(player.getUniqueID(), here.self());
            AeroBlocks.say(player, "create.linkage.picked");
            return;
        }
        if (o.jointHead() != here.jointHead()) { AeroBlocks.say(player, "create.linkage.same_type"); return; }
        PhysicsObject a = AeroContent.ship(here.world(), here.pos()), b = AeroContent.ship(o.world(), o.pos());
        if (a != null && a == b) { AeroBlocks.say(player, "create.linkage.same_structure"); return; }
        double len = worldAttach(here).distance(worldAttach(o));
        if (len > (rod == ROD_BRASS ? 8 : 24)) { AeroBlocks.say(player, "create.linkage.too_far"); return; }
        unlink(here);
        unlink(o);
        here.setPartner(o.self(), rod, len);
        o.setPartner(here.self(), rod, len);
        if (!player.capabilities.isCreativeMode) stack.shrink(1);
        here.world().playSound(null, here.pos(), SoundEvents.BLOCK_PISTON_EXTEND, SoundCategory.BLOCKS, 0.5F, 1.4F);
        AeroBlocks.say(player, "create.linkage.linked", String.format("%.1f", len));
    }

    static void unlink(Linked l) {
        Linked o = live(l.world(), l.partner());
        if (o != null) o.setPartner(null, 0, 0);
        l.setPartner(null, 0, 0);
    }

    /** the rods (items) */
    public static class Rod extends Item {
        public final int kind;

        public Rod(int kind) {
            this.kind = kind;
            this.setMaxStackSize(16);
        }

        @Override
        public EnumActionResult onItemUse(EntityPlayer player, World world, BlockPos pos, EnumHand hand, EnumFacing facing, float hx, float hy, float hz) {
            TileEntity te = world.getTileEntity(pos);
            if (!(te instanceof Linked)) return EnumActionResult.PASS;
            if (!world.isRemote) useRod(player, (Linked) te, this.kind, player.getHeldItem(hand));
            return EnumActionResult.SUCCESS;
        }

        @Override
        public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, net.minecraft.client.util.ITooltipFlag flag) {
            tooltip.add(net.minecraft.client.resources.I18n.format("create.linkage.rod_tip." + this.kind));
        }
    }

    // ================================================================== Pneumatic Connection Head
    public static class PneumaticHead extends AeroJoints.DirHubBlock {
        private static final AxisAlignedBB[] BOX = {
                new AxisAlignedBB(2 / 16.0, 0, 2 / 16.0, 14 / 16.0, 1, 14 / 16.0), new AxisAlignedBB(2 / 16.0, 0, 2 / 16.0, 14 / 16.0, 1, 14 / 16.0),
                new AxisAlignedBB(2 / 16.0, 2 / 16.0, 0, 14 / 16.0, 14 / 16.0, 1), new AxisAlignedBB(2 / 16.0, 2 / 16.0, 0, 14 / 16.0, 14 / 16.0, 1),
                new AxisAlignedBB(0, 2 / 16.0, 2 / 16.0, 1, 14 / 16.0, 14 / 16.0), new AxisAlignedBB(0, 2 / 16.0, 2 / 16.0, 1, 14 / 16.0, 14 / 16.0)};

        public PneumaticHead() {
            super(Material.IRON, MapColor.GOLD);
            this.setHardness(2.0F);
            this.setSoundType(SoundType.METAL);
        }

        @Override
        @SuppressWarnings("deprecation")
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return BOX[s.getValue(BlockKineticDirectionalBase.FACING).getIndex()]; }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new HeadTE(); }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND || !player.getHeldItem(hand).isEmpty()) return false;
            TileEntity te = world.getTileEntity(pos);
            if (world.isRemote || !(te instanceof HeadTE)) return true;
            HeadTE h = (HeadTE) te;
            if (player.isSneaking()) {
                if (h.partner != null) { unlink(h); AeroBlocks.say(player, "create.linkage.unlinked"); }
                return true;
            }
            if (h.partner != null && h.rod == ROD_PNEUMATIC) { h.force = h.force % 5 + 1; h.share(); }
            AeroBlocks.say(player, "create.linkage.pneumatic_status", String.format("%.1f", h.current), String.format("%.1f", h.expected),
                    h.force, h.resist, h.regulated ? "regulator" : "-");
            return true;
        }

        @Override
        public void breakBlock(World world, BlockPos pos, IBlockState state) {
            TileEntity te = world.getTileEntity(pos);
            if (te instanceof HeadTE && !world.isRemote && AeroContent.ship(world, pos) == null) unlink((HeadTE) te);
            super.breakBlock(world, pos, state);
        }
    }

    public static class HeadTE extends AeroJoints.HubTE implements Linked, ITileEntityWithSubInteractions {
        UUID self = UUID.randomUUID();
        @Nullable
        UUID partner;
        int rod;
        /** length at linking, the user's expected length, and the rod's present target (regulated) */
        double linked = 2, expected = 2, current = 2;
        int force = 3, resist = 3;
        boolean regulated;
        private final List<SubInteractionBox> boxes = new ArrayList<>();

        public HeadTE() {
            SubInteractionBox.ScrollInteraction scroll = (player, sneaking, held, direction) -> {
                if (held.isEmpty() || held.getItem() != nl.melonstudios.create.init.ItemInit.WRENCH) return false;
                if (this.world.isRemote) return true;
                if (sneaking) this.resist = MathHelper.clamp(this.resist + (direction > 0 ? 1 : -1), 1, 5);
                else this.expected = MathHelper.clamp(Math.round((this.expected + (direction > 0 ? 0.25 : -0.25)) * 4) / 4.0, 0.5, 32);
                if (!this.regulated) this.current = this.expected;
                this.share();
                if (player != null) AeroBlocks.say(player, "create.linkage.pneumatic_status", String.format("%.1f", this.current),
                        String.format("%.1f", this.expected), this.force, this.resist, this.regulated ? "regulator" : "-");
                return true;
            };
            for (EnumFacing f : EnumFacing.VALUES) this.boxes.add(SubInteractionBox.Helper.createCenteredSide(f, 0.3F, scroll));
        }

        @Override
        public List<SubInteractionBox> getSubInteractionBoxes() {
            List<SubInteractionBox> out = new ArrayList<>();
            EnumFacing f = this.facing();
            for (EnumFacing s : EnumFacing.VALUES) if (s.getAxis() != f.getAxis()) out.add(this.boxes.get(s.getIndex()));
            return out;
        }

        @Override public UUID self() { return this.self; }
        @Nullable @Override public UUID partner() { return this.partner; }
        @Override public int rod() { return this.rod; }
        @Override public Vector3d attach() { return AeroJoints.face(this.pos, this.facing()); }
        @Override public World world() { return this.world; }
        @Override public BlockPos pos() { return this.pos; }
        @Override public boolean invalid() { return this.isInvalid(); }
        @Override public boolean jointHead() { return false; }

        @Override
        public void setPartner(@Nullable UUID p, int rod, double length) {
            this.partner = p;
            this.rod = rod;
            if (p != null) { this.linked = this.expected = this.current = Math.max(0.5, length); }
            this.sync();
        }

        /** both ends share the settings (either end may be clicked) */
        void share() {
            HeadTE o = this.other();
            if (o != null) { o.expected = this.expected; o.force = this.force; o.resist = this.resist; if (!o.regulated) o.current = this.current; o.sync(); }
            this.sync();
        }

        @Nullable
        HeadTE other() {
            Linked o = live(this.world, this.partner);
            return o instanceof HeadTE ? (HeadTE) o : null;
        }

        @Override
        void clientTick() { HEADS[1].put(this.self, this); }

        @Override
        void serverTick() {
            HEADS[0].put(this.self, this);
            EnumFacing f = this.facing();
            TileEntity behind = this.world.getTileEntity(this.pos.offset(f.getOpposite()));
            RegulatorTE reg = behind instanceof RegulatorTE && ((RegulatorTE) behind).facing() == f ? (RegulatorTE) behind : null;
            boolean was = this.regulated;
            this.regulated = reg != null;
            double want = this.expected;
            if (reg != null) {
                float rpm = Math.abs(reg.getSpeed());
                if (rpm == 0) return;                                           // no rotation: it stops commanding
                want = this.expected + reg.stroke * this.world.isBlockIndirectlyGettingPowered(reg.getPos()) / 15.0;
                double step = rpm / 256.0 * 4.0 / 20.0;                         // 256 RPM = 4 blocks a second
                double d = MathHelper.clamp(want - this.current, -step, step);
                if (Math.abs(d) > 1e-6) { this.current += d; this.markDirty(); }
            } else if (was || this.current != this.expected) {
                this.current = this.expected;
                this.markDirty();
            }
            if ((this.world.getTotalWorldTime() & 7) == 0 && this.partner != null) this.sync();
        }

        @Override
        public void physics(AeroForces.Phys p) {
            Linked o = live(this.world, this.partner);
            if (o == null) return;
            PhysicsObject other = AeroContent.ship(o.world(), o.pos());
            // both heads command the length: use the longer-regulated one so the ends agree
            double rest = this.current;
            HeadTE oh = o instanceof HeadTE ? (HeadTE) o : null;
            if (oh != null && oh.regulated && !this.regulated) rest = oh.current;
            if (this.rod == ROD_CREATIVE) AeroJoints.link(p, this.attach(), other, o.attach(), rest, 5.0, 1.0, false);
            else AeroJoints.link(p, this.attach(), other, o.attach(), rest, FORCE_HZ[MathHelper.clamp(this.force, 1, 5)], RESIST_ZETA[MathHelper.clamp(this.resist, 1, 5)], false);
        }

        @Override
        public AxisAlignedBB getRenderBoundingBox() { return INFINITE_EXTENT_AABB; }

        @Override
        protected void save(NBTTagCompound tag) {
            tag.setUniqueId("Self", this.self);
            if (this.partner != null) tag.setUniqueId("Partner", this.partner);
            tag.setInteger("Rod", this.rod);
            tag.setDouble("Linked", this.linked);
            tag.setDouble("Expected", this.expected);
            tag.setDouble("Current", this.current);
            tag.setInteger("Force", this.force);
            tag.setInteger("Resist", this.resist);
            tag.setBoolean("Regulated", this.regulated);
        }

        @Override
        protected void load(NBTTagCompound tag) {
            if (tag.hasUniqueId("Self")) this.self = tag.getUniqueId("Self");
            this.partner = tag.hasUniqueId("Partner") ? tag.getUniqueId("Partner") : null;
            this.rod = tag.getInteger("Rod");
            this.linked = tag.hasKey("Linked") ? tag.getDouble("Linked") : 2;
            this.expected = tag.hasKey("Expected") ? tag.getDouble("Expected") : this.linked;
            this.current = tag.hasKey("Current") ? tag.getDouble("Current") : this.expected;
            this.force = tag.hasKey("Force") ? tag.getInteger("Force") : 3;
            this.resist = tag.hasKey("Resist") ? tag.getInteger("Resist") : 3;
            this.regulated = tag.getBoolean("Regulated");
        }
    }

    // ================================================================== Pneumatic Regulator
    /** Create's DirectionalAxisKineticBlock shape: faces the head, the shaft runs across it (ALONG picks which way) */
    public static class Regulator extends BlockKineticDirectionalBase implements ITileEntityProvider {
        public static final PropertyBool ALONG = PropertyBool.create("axis_along_first");
        public static final PropertyBool POWERED = PropertyBool.create("powered");

        public Regulator() {
            super(Material.IRON, MapColor.GOLD);
            this.setHardness(2.0F);
            this.setSoundType(SoundType.METAL);
            this.setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.UP).withProperty(ALONG, false).withProperty(POWERED, false));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING, ALONG, POWERED); }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(FACING).getIndex() | (s.getValue(ALONG) ? 8 : 0); }

        @Override
        public IBlockState getStateFromMeta(int meta) {
            return this.getDefaultState().withProperty(FACING, EnumFacing.VALUES[(meta & 7) % 6]).withProperty(ALONG, (meta & 8) != 0);
        }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getActualState(IBlockState s, IBlockAccess w, BlockPos p) {
            return s.withProperty(POWERED, w instanceof World && ((World) w).isBlockIndirectlyGettingPowered(p) > 0);
        }

        @Override
        public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing facing, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            EnumFacing f = placer.isSneaking() ? facing : facing.getOpposite();      // face into the block you clicked (the head)
            EnumFacing look = placer.getHorizontalFacing();
            boolean along = f.getAxis() == EnumFacing.Axis.Y ? look.getAxis() == EnumFacing.Axis.X : f.getAxis() == EnumFacing.Axis.Z;
            return this.getDefaultState().withProperty(FACING, f).withProperty(ALONG, along);
        }

        @Override
        public EnumFacing.Axis getRotationAxis(IBlockState s) {
            EnumFacing.Axis a = s.getValue(FACING).getAxis();
            boolean along = s.getValue(ALONG);
            if (a == EnumFacing.Axis.X) return along ? EnumFacing.Axis.Y : EnumFacing.Axis.Z;
            if (a == EnumFacing.Axis.Y) return along ? EnumFacing.Axis.X : EnumFacing.Axis.Z;
            return along ? EnumFacing.Axis.X : EnumFacing.Axis.Y;
        }

        @Override
        public boolean hasShaftTowards(World world, BlockPos pos, IBlockState state, EnumFacing side) { return side.getAxis() == this.getRotationAxis(state); }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new RegulatorTE(); }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND || !player.getHeldItem(hand).isEmpty()) return false;
            TileEntity te = world.getTileEntity(pos);
            if (!world.isRemote && te instanceof RegulatorTE) {
                RegulatorTE r = (RegulatorTE) te;
                AeroBlocks.say(player, "create.linkage.regulator_status", String.format("%+.1f", r.stroke), Math.round(r.getSpeed()), world.isBlockIndirectlyGettingPowered(pos));
            }
            return true;
        }

        @Override
        public void neighborChanged(IBlockState state, World world, BlockPos pos, net.minecraft.block.Block block, BlockPos from) {
            world.markBlockRangeForRenderUpdate(pos, pos);
        }
    }

    public static class RegulatorTE extends TileEntityKinetic implements ITileEntityWithSubInteractions {
        /** blocks the rod grows (negative = shrinks) at redstone 15 */
        public double stroke = 2;
        private final List<SubInteractionBox> boxes = new ArrayList<>();

        public RegulatorTE() {
            SubInteractionBox.ScrollInteraction scroll = (player, sneaking, held, direction) -> {
                if (!SubInteractionBox.Helper.basicScrollRequirements(held, sneaking)) return false;
                if (this.world.isRemote) return true;
                this.stroke = MathHelper.clamp(this.stroke + (direction > 0 ? 0.5 : -0.5), -16, 16);
                this.sync();
                if (player != null) AeroBlocks.say(player, "create.linkage.regulator_status", String.format("%+.1f", this.stroke), Math.round(this.getSpeed()),
                        this.world.isBlockIndirectlyGettingPowered(this.pos));
                return true;
            };
            for (EnumFacing f : EnumFacing.VALUES) this.boxes.add(SubInteractionBox.Helper.createCenteredSide(f, 0.3F, scroll));
        }

        EnumFacing facing() {
            IBlockState s = this.getState();
            return s.getBlock() instanceof Regulator ? s.getValue(BlockKineticDirectionalBase.FACING) : EnumFacing.UP;
        }

        @Override
        public List<SubInteractionBox> getSubInteractionBoxes() {
            List<SubInteractionBox> out = new ArrayList<>();
            IBlockState s = this.getState();
            EnumFacing.Axis shaft = s.getBlock() instanceof Regulator ? ((Regulator) s.getBlock()).getRotationAxis(s) : EnumFacing.Axis.Y;
            for (EnumFacing f : EnumFacing.VALUES) if (f.getAxis() != shaft && f.getAxis() != this.facing().getAxis()) out.add(this.boxes.get(f.getIndex()));
            return out;
        }

        @Override
        public void tickLazy() { }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
            super.writeToNBT(nbt);
            nbt.setDouble("Stroke", this.stroke);
            return nbt;
        }

        @Override
        public void readFromNBT(NBTTagCompound nbt) {
            super.readFromNBT(nbt);
            this.stroke = nbt.hasKey("Stroke") ? nbt.getDouble("Stroke") : 2;
        }

        @Override
        public void writePacket(TrackedByteBuf buf) throws IOException {
            super.writePacket(buf);
            buf.writeDouble(this.stroke);
        }

        @Override
        public void readPacket(ByteBuf buf) throws IOException {
            super.readPacket(buf);
            this.stroke = buf.readDouble();
        }
    }

    // ================================================================== Universal Joint Head
    /**
     * Shaft in at its back, rod out of its front. Two linked heads pass rotation: whichever head is turned from behind
     * drives, the other head turns its own back shaft (the same way round, seen along each rod). The rod also holds
     * the two structures together (brass: springy; andesite: holds the length, breaks past 2.5 blocks of strain).
     */
    public static class JointHead extends BlockKineticDirectionalBase implements ITileEntityProvider, IBlockTorqueProvider {
        public JointHead() {
            super(Material.IRON, MapColor.GOLD);
            this.setHardness(2.0F);
            this.setSoundType(SoundType.METAL);
        }

        @Override
        public boolean hasShaftTowards(World world, BlockPos pos, IBlockState state, EnumFacing side) { return side == state.getValue(FACING).getOpposite(); }

        @Override
        public EnumFacing.Axis getRotationAxis(IBlockState state) { return state.getValue(FACING).getAxis(); }

        @Override
        public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing facing, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(FACING, placer.isSneaking() ? facing.getOpposite() : facing);
        }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new JointTE(); }

        @Nullable
        @Override
        public Vector3dc getTorqueInGlobal(PhysicsCalculations calc, BlockPos pos) {
            AeroForces.physics(calc, pos);
            return null;
        }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND || !player.getHeldItem(hand).isEmpty()) return false;
            TileEntity te = world.getTileEntity(pos);
            if (world.isRemote || !(te instanceof JointTE)) return true;
            JointTE j = (JointTE) te;
            if (player.isSneaking() && j.partner != null) { unlink(j); AeroBlocks.say(player, "create.linkage.unlinked"); return true; }
            AeroBlocks.say(player, "create.linkage.joint_status", j.partner == null ? "-" : j.rod == ROD_BRASS ? "brass" : "andesite",
                    Math.round(j.getSpeed()), j.generated != 0 ? "driven" : "driving");
            return true;
        }

        @Override
        public void breakBlock(World world, BlockPos pos, IBlockState state) {
            TileEntity te = world.getTileEntity(pos);
            if (te instanceof JointTE && !world.isRemote && AeroContent.ship(world, pos) == null) unlink((JointTE) te);
            super.breakBlock(world, pos, state);
        }
    }

    public static class JointTE extends TileEntityKineticGeneratorBase implements Linked, AeroForces.Source {
        UUID self = UUID.randomUUID();
        @Nullable
        UUID partner;
        int rod;
        double rest = 2;
        float generated;
        /** this head's input, seen along its rod (+ = clockwise looking out of the head) */
        volatile float drive;
        @Nullable
        volatile PhysicsObject ship;

        EnumFacing facing() {
            IBlockState s = this.getState();
            return s.getBlock() instanceof JointHead ? s.getValue(BlockKineticDirectionalBase.FACING) : EnumFacing.UP;
        }

        @Override public UUID self() { return this.self; }
        @Nullable @Override public UUID partner() { return this.partner; }
        @Override public int rod() { return this.rod; }
        @Override public Vector3d attach() { return AeroJoints.face(this.pos, this.facing()); }
        @Override public World world() { return this.world; }
        @Override public BlockPos pos() { return this.pos; }
        @Override public boolean invalid() { return this.isInvalid(); }
        @Override public boolean jointHead() { return true; }

        @Override
        public void setPartner(@Nullable UUID p, int rod, double length) {
            this.partner = p;
            this.rod = rod;
            this.rest = Math.max(0.5, length);
            this.markDirty();
            this.sync();
        }

        @Override
        public float getGeneratedSpeed() { return this.generated; }

        /** the shaft behind, unless we are the one turning it */
        float input() {
            if (this.generated != 0) return 0;
            EnumFacing f = this.facing();
            BlockPos back = this.pos.offset(f.getOpposite());
            TileEntity te = this.world.getTileEntity(back);
            if (!(te instanceof TileEntityKinetic)) return 0;
            IBlockState s = this.world.getBlockState(back);
            IRotate r = IRotate.is(s);
            if (r == null || !r.hasShaftTowards(this.world, back, s, f)) return 0;
            return ((TileEntityKinetic) te).getSpeed();
        }

        @Override
        public void tick() {
            super.tick();
            if (this.world.isRemote) { HEADS[1].put(this.self, this); return; }
            HEADS[0].put(this.self, this);
            PhysicsObject s = AeroContent.ship(this.world, this.pos);
            this.ship = s;
            if (s != null) AeroForces.serverTick(this.world, this.pos, s);
            EnumFacing f = this.facing();
            this.drive = TileEntityKinetic.convertToDirection(this.input(), f);
            Linked l = live(this.world, this.partner);
            JointTE o = l instanceof JointTE ? (JointTE) l : null;
            float want = 0;
            if (o != null && o.drive != 0 && this.drive == 0) want = TileEntityKinetic.convertToDirection(o.drive, f);
            if (want != this.generated) { this.generated = want; this.updateGeneratedRotation(); }
            if (o != null && this.rod == ROD_ANDESITE && (this.world.getTotalWorldTime() & 3) == 0
                    && Math.abs(worldAttach(this).distance(worldAttach(o)) - this.rest) > 2.5) {
                this.world.playSound(null, this.pos, SoundEvents.ENTITY_ITEM_BREAK, SoundCategory.BLOCKS, 1F, 0.8F);
                unlink(this);
            }
        }

        @Override
        public void tickLazy() { }

        @Override
        public void physics(AeroForces.Phys p) {
            Linked o = live(this.world, this.partner);
            if (o == null) return;
            PhysicsObject other = AeroContent.ship(o.world(), o.pos());
            if (this.rod == ROD_BRASS) AeroJoints.link(p, this.attach(), other, o.attach(), this.rest, 1.2, 0.5, false);
            else AeroJoints.link(p, this.attach(), other, o.attach(), this.rest, 3.0, 0.8, false);
        }

        @Override
        public AxisAlignedBB getRenderBoundingBox() { return INFINITE_EXTENT_AABB; }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
            super.writeToNBT(nbt);
            nbt.setUniqueId("Self", this.self);
            if (this.partner != null) nbt.setUniqueId("Partner", this.partner);
            nbt.setInteger("Rod", this.rod);
            nbt.setDouble("Rest", this.rest);
            nbt.setFloat("JointGenerated", this.generated);
            return nbt;
        }

        @Override
        public void readFromNBT(NBTTagCompound nbt) {
            super.readFromNBT(nbt);
            if (nbt.hasUniqueId("Self")) this.self = nbt.getUniqueId("Self");
            this.partner = nbt.hasUniqueId("Partner") ? nbt.getUniqueId("Partner") : null;
            this.rod = nbt.getInteger("Rod");
            this.rest = nbt.hasKey("Rest") ? nbt.getDouble("Rest") : 2;
            this.generated = nbt.getFloat("JointGenerated");
        }

        @Override
        public void writePacket(TrackedByteBuf buf) throws IOException {
            super.writePacket(buf);
            buf.writeLong(this.self.getMostSignificantBits());
            buf.writeLong(this.self.getLeastSignificantBits());
            buf.writeBoolean(this.partner != null);
            if (this.partner != null) { buf.writeLong(this.partner.getMostSignificantBits()); buf.writeLong(this.partner.getLeastSignificantBits()); }
            buf.writeByte(this.rod);
        }

        @Override
        public void readPacket(ByteBuf buf) throws IOException {
            super.readPacket(buf);
            this.self = new UUID(buf.readLong(), buf.readLong());
            this.partner = buf.readBoolean() ? new UUID(buf.readLong(), buf.readLong()) : null;
            this.rod = buf.readByte();
        }
    }

    // ================================================================== Kinetic Conversion Bearing
    /**
     * Upstream's Kinetic Conversion Bearing reads a physically turning structure into a shaft. Ours sits against the
     * back of a Swivel Bearing (its back to the bearing, its front = the output shaft) and turns its output at the
     * swivel rotor's real spin rate (degrees a tick / 0.3 = RPM, up to 256), so a windmill rotor, a swinging flap or a
     * wheel built on a swivel can drive Create machines. The rotor keeps its own swivel friction as the resistance.
     */
    public static class Converter extends BlockKineticDirectionalBase implements ITileEntityProvider {
        public Converter() {
            super(Material.IRON, MapColor.GOLD);
            this.setHardness(2.0F);
            this.setSoundType(SoundType.METAL);
        }

        @Override
        public boolean hasShaftTowards(World world, BlockPos pos, IBlockState state, EnumFacing side) { return side == state.getValue(FACING); }

        @Override
        public EnumFacing.Axis getRotationAxis(IBlockState state) { return state.getValue(FACING).getAxis(); }

        @Override
        public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing facing, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(FACING, placer.isSneaking() ? facing.getOpposite() : facing);   // back against the clicked swivel
        }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new ConverterTE(); }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND || !player.getHeldItem(hand).isEmpty()) return false;
            TileEntity te = world.getTileEntity(pos);
            if (!world.isRemote && te instanceof ConverterTE)
                AeroBlocks.say(player, "create.linkage.converter_status", ((ConverterTE) te).swivel() != null ? "yes" : "no", Math.round(((ConverterTE) te).generated));
            return true;
        }
    }

    public static class ConverterTE extends TileEntityKineticGeneratorBase {
        float generated;
        private double lastAngle = Double.NaN, rate;

        EnumFacing facing() {
            IBlockState s = this.getState();
            return s.getBlock() instanceof Converter ? s.getValue(BlockKineticDirectionalBase.FACING) : EnumFacing.UP;
        }

        @Nullable
        AeroJoints.SwivelTE swivel() {
            EnumFacing f = this.facing();
            TileEntity te = this.world.getTileEntity(this.pos.offset(f.getOpposite()));
            return te instanceof AeroJoints.SwivelTE && ((AeroJoints.SwivelTE) te).facing() == f.getOpposite() ? (AeroJoints.SwivelTE) te : null;   // the swivel faces away from us
        }

        @Override
        public float getGeneratedSpeed() { return this.generated; }

        @Override
        public void tick() {
            super.tick();
            if (this.world.isRemote) return;
            AeroJoints.SwivelTE s = this.swivel();
            double a = s == null || s.rotorShip == null ? Double.NaN : Math.toDegrees(s.currentAngle());
            double d = 0;
            if (!Double.isNaN(a) && !Double.isNaN(this.lastAngle)) {
                d = a - this.lastAngle;
                if (d > 180) d -= 360;
                if (d < -180) d += 360;
            }
            this.lastAngle = a;
            this.rate += (d - this.rate) * 0.25;                                   // smooth the physics jitter
            float want = (float) MathHelper.clamp(Math.round(this.rate / 0.3), -256, 256);
            if (Math.abs(want) < 1) want = 0;
            if (want != this.generated && (Math.abs(want - this.generated) >= 2 || want == 0)) {
                this.generated = want;
                this.updateGeneratedRotation();
            }
        }

        @Override
        public void tickLazy() { }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
            super.writeToNBT(nbt);
            nbt.setFloat("ConverterGenerated", this.generated);
            return nbt;
        }

        @Override
        public void readFromNBT(NBTTagCompound nbt) {
            super.readFromNBT(nbt);
            this.generated = nbt.getFloat("ConverterGenerated");
        }
    }
}
