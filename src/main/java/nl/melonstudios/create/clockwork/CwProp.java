package nl.melonstudios.create.clockwork;

import com.melonstudios.melonlib.blockdict.BlockDictionary;
import com.melonstudios.melonlib.network.TrackedByteBuf;
import io.netty.buffer.ByteBuf;
import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.NonNullList;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.registries.IForgeRegistryEntry;
import nl.melonstudios.create.aerodyne.ShipLink;
import nl.melonstudios.create.aeronautics.AeroBlocks;
import nl.melonstudios.create.aeronautics.AeroContent;
import nl.melonstudios.create.aeronautics.AeroForces;
import nl.melonstudios.create.block.BlockKineticDirectionalBase;
import nl.melonstudios.create.block.actor.BlockBearingBase;
import nl.melonstudios.create.kinetics.contraption.Contraption;
import nl.melonstudios.create.tileentity.actor.TileEntityBearingBase;
import nl.melonstudios.create.tileentity.marker.ITileEntityWithSubInteractions;
import nl.melonstudios.create.util.SubInteractionBox;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.valkyrienskies.mod.common.block.IBlockForceProvider;
import org.valkyrienskies.mod.common.ships.ship_world.PhysicsObject;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Clockwork's Brass Propeller Bearing + Blade Controller + Propeller Blades (PropellerBearingBlockEntity,
 * BladeControllerBlockEntity, PropellerAerodynamics - Apache-2.0). The bearing spins what is on its face like a
 * mechanical bearing; with a Blade Controller there, the controller's blades (up to 8, each 1-8 blocks long, normal or
 * wide) are aerofoils: each one is cut into sections and every section gets the blade polar at its own airspeed
 * (spin + the ship's own motion), so thrust follows RPM, blade pitch, airspeed and air density like Clockwork's.
 * Pitch: wrench-scroll on the controller's side (-90..90 deg), or redstone into the bearing's sides tilts it 2 deg a
 * tick (Clockwork: the two perpendicular side pairs, + minus -). Without a controller the bearing pushes by its sails.
 * Our addition: on a ship with a pilot, the thrust follows the helm / Flight Controller throttle.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public final class CwProp {
    private CwProp() { }

    // ================================================================== Brass Propeller Bearing
    public static class PropBearing extends BlockBearingBase implements IBlockForceProvider {
        public PropBearing() {
            this.setHardness(2.5F);
            this.setSoundType(SoundType.METAL);
        }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new PropTE(); }

        /** brass: sails without a Blade Controller + redstone blade pitch (the Juryrigged one has neither, like Clockwork) */
        public boolean brass() { return true; }

        /** the render-only spinning top */
        public Block topPart() { return CwContent.PROP_BEARING_TOP; }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (hand == EnumHand.MAIN_HAND && player.isSneaking() && player.getHeldItem(hand).isEmpty()) {
                TileEntity te = world.getTileEntity(pos);
                if (!world.isRemote && te instanceof PropTE) {
                    PropTE p = (PropTE) te;
                    AeroBlocks.say(player, "create.clockwork.prop_status", p.blades.length, Math.round(p.pitch), Math.round(p.getSpeed()),
                            Math.round(p.lastThrust / 100) / 10.0, Math.round(p.throttle * 100));
                }
                return true;
            }
            return super.onBlockActivated(world, pos, state, player, hand, side, hx, hy, hz);
        }

        @Nullable
        @Override
        public Vector3dc getBlockForceInWorldSpace(World world, BlockPos pos, IBlockState state, PhysicsObject ship) {
            TileEntity te = world.getTileEntity(pos);
            return te instanceof PropTE ? ((PropTE) te).aero(ship) : null;
        }

        @Nullable
        @Override
        public Vector3dc getCustomBlockForcePosition(World world, BlockPos pos, IBlockState state, PhysicsObject ship) {
            TileEntity te = world.getTileEntity(pos);
            return te instanceof PropTE ? ((PropTE) te).hub() : null;
        }

        @Nullable
        @Override
        public Vector3dc getBlockForceInShipSpace(World world, BlockPos pos, IBlockState state, PhysicsObject ship) { return null; }

        @Override
        public boolean shouldLocalForceBeRotated(World world, BlockPos pos, IBlockState state) { return false; }
    }

    public static class PropTE extends TileEntityBearingBase {
        /** {length, wide 0/1} per blade (physics thread reads) */
        volatile double[][] blades = new double[0][];
        volatile int sails;
        /** degrees, Clockwork BladeAngle */
        volatile float pitch;
        volatile double throttle = 1;
        volatile double lastThrust;
        @Nullable
        private Contraption cachedFor;
        private float sentPitch = Float.NaN;

        @Override
        public void onSpeedChanged(float lastSpeed) {
            super.onSpeedChanged(lastSpeed);
            if (this.world == null || this.world.isRemote) return;
            if (lastSpeed == 0 && this.getSpeed() != 0 && !this.isAssembled()) this.mightAssemble = true;
            else if (lastSpeed != 0 && this.getSpeed() == 0 && this.isAssembled()) this.mightDisassemble = true;
        }

        @Override
        public void tick() {
            super.tick();
            if (this.world == null || this.isVirtual()) return;
            this.refresh();
            BladeTE ctl = this.controller();
            if (this.world.isRemote) {
                if (ctl != null) ctl.angle = this.pitch;
                return;
            }
            // redstone tilts the blades (Clockwork applyPowerEffect: (p1 + p2) / 30, 2 deg a tick)
            EnumFacing.Axis ax = this.getFacing().getAxis();
            int p = 0;
            for (EnumFacing.Axis o : EnumFacing.Axis.values()) {
                if (o == ax) continue;
                EnumFacing pos = EnumFacing.getFacingFromAxis(EnumFacing.AxisDirection.POSITIVE, o);
                p += this.world.getRedstonePower(this.pos.offset(pos), pos) - this.world.getRedstonePower(this.pos.offset(pos.getOpposite()), pos.getOpposite());
            }
            if (ctl != null) {
                if (p != 0 && this.redstonePitch()) ctl.angle = MathHelper.clamp(ctl.angle + 2F * MathHelper.clamp(p / 30F, -1F, 1F), -90F, 90F);
                this.pitch = ctl.angle;
            }
            PhysicsObject ship = AeroContent.ship(this.world, this.pos);
            this.throttle = ship == null ? 1 : throttle(ship, this.world.getTotalWorldTime());
            if (Float.isNaN(this.sentPitch) || Math.abs(this.sentPitch - this.pitch) > 0.5F) { this.sentPitch = this.pitch; this.sync(); }
        }

        @Nullable
        BladeTE controller() {
            if (this.attachedContraptionEntity == null || this.attachedContraptionEntity.contraption == null || !this.isAssembled()) return null;
            TileEntity te = this.attachedContraptionEntity.contraption.tileEntities.get(BlockPos.ORIGIN);
            return te instanceof BladeTE ? (BladeTE) te : null;
        }

        private void refresh() {
            Contraption c = this.attachedContraptionEntity == null || !this.isAssembled() ? null : this.attachedContraptionEntity.contraption;
            if (c == this.cachedFor && (c == null || this.blades.length == bladeCount(this.controller()))) return;
            this.cachedFor = c;
            BladeTE ctl = this.controller();
            List<double[]> out = new ArrayList<>();
            int n = 0;
            if (ctl != null) {
                for (ItemStack s : ctl.blades) if (!s.isEmpty()) out.add(new double[]{BladeItem.length(s), ((BladeItem) s.getItem()).wide ? 1 : 0});
                if (!this.world.isRemote) this.pitch = ctl.angle;
            } else if (c != null && this.brass()) {
                for (IBlockState b : c.blocks.values()) if (BlockDictionary.isBlockTagged(b, "create:sail")) n++;
            }
            this.blades = out.toArray(new double[0][]);
            this.sails = n;
        }

        boolean brass() {
            Block b = this.getBlockType();
            return !(b instanceof PropBearing) || ((PropBearing) b).brass();
        }

        /** redstone into the sides tilts the blades (the Copter Bearing tilts its rotor instead) */
        boolean redstonePitch() { return this.brass(); }

        static int bladeCount(@Nullable BladeTE t) {
            if (t == null) return 0;
            int n = 0;
            for (ItemStack s : t.blades) if (!s.isEmpty()) n++;
            return n;
        }

        Vector3d hub() {
            EnumFacing f = this.getFacing();
            return new Vector3d(this.pos.getX() + 0.5 + f.getFrontOffsetX(), this.pos.getY() + 0.5 + f.getFrontOffsetY(), this.pos.getZ() + 0.5 + f.getFrontOffsetZ());
        }

        /** physics thread: the rotor's force (world space) at the hub */
        @Nullable
        Vector3d aero(PhysicsObject ship) {
            if (!this.isAssembled() || this.overstressed) return null;
            float rpm = this.getSpeed();
            if (rpm == 0) return null;
            CwAero.Air air = CwAero.Air.of(ship);
            if (air == null) return null;
            EnumFacing f = this.getFacing();
            Vector3d axis = CwAero.unit(f.getAxis());                         // the contraption turns about +axis
            double omega = Math.toRadians(rpm * 0.3) * 20.0;                // rad/s, same sense as the angle
            Vector3d hub = this.hub();
            double[][] bl = this.blades;
            Vector3d force = new Vector3d();
            if (bl.length > 0) {
                Vector3d initial = f.getAxis() == EnumFacing.Axis.Y ? new Vector3d(0, 0, -1) : new Vector3d(0, -1, 0);
                if (f.getAxis() == EnumFacing.Axis.X) initial.set(0, -1, 0);
                double turnNow = Math.toRadians(this.angle);
                // like Clockwork's push / pull setting, but automatic: a positive pitch always PULLS toward the bearing's
                // face whichever way the shaft turns (negative pitch pushes); spinning the other way just flips the blades
                double pitchRad = Math.toRadians(this.pitch) * (f.getAxisDirection() == EnumFacing.AxisDirection.POSITIVE ? 1 : -1) * Math.signum(rpm);
                double rho = CwAero.density(air.pos(hub).y);
                for (int i = 0; i < bl.length; i++) {
                    double len = bl[i][0];
                    double chordLen = bl[i][1] > 0 ? 0.375 : 0.25;
                    Vector3d span = CwAero.turn(initial, axis, 2 * Math.PI * i / bl.length + turnNow);
                    Vector3d tangent = new Vector3d(axis).cross(span);
                    Vector3d chord = new Vector3d(tangent).mul(Math.cos(pitchRad)).add(new Vector3d(axis).mul(Math.sin(pitchRad)));
                    int segs = Math.max(2, (int) Math.ceil(len * 2));
                    double segLen = len / segs;
                    for (int s = 0; s < segs; s++) {
                        double r = (s + 0.5) * segLen;
                        Vector3d at = new Vector3d(span).mul(r).add(hub);
                        // velocity through the air: the ship's own motion at that point + the blade's spin
                        Vector3d v = air.velocity(at).add(air.dir(new Vector3d(tangent).mul(omega * r)));
                        force.add(section(v, air.dir(new Vector3d(span).mul(segLen)), air.dir(new Vector3d(chord).mul(chordLen)), rho));
                    }
                }
                force.mul(CwContent.Cfg.bladeForceMultiplier);
            } else if (this.sails > 0) {
                double t = this.sails * Math.abs(rpm) * CwContent.Cfg.sailThrustPerRpm * Math.signum(rpm);
                force.set(air.dir(new Vector3d(axis).mul(-t)));
            } else return null;
            force.mul(this.throttle);
            double cap = CwContent.Cfg.propellerMaxForce;
            if (cap > 0 && force.length() > cap) force.normalize(cap);
            this.lastThrust = force.length();
            return force.isFinite() ? force : null;
        }
    }

    /** Clockwork PropellerAerodynamics.sectionForce: v = section velocity through the air, span / chord with lengths */
    static Vector3d section(Vector3dc v, Vector3dc span, Vector3dc chord, double rho) {
        Vector3d normal = new Vector3d(span).cross(chord);
        double area = normal.length();
        if (area < 1e-12) return new Vector3d();
        normal.div(area);
        Vector3d su = new Vector3d(span).normalize();
        Vector3d cu = new Vector3d(normal).cross(su);
        double spanSpeed = v.dot(su);
        Vector3d vs = new Vector3d(v).sub(new Vector3d(su).mul(spanSpeed));
        double sp2 = vs.lengthSquared();
        Vector3d f = new Vector3d();
        if (sp2 > 1e-12) {
            double alpha = Math.atan2(-vs.dot(normal), vs.dot(cu));
            double[] c = CwAero.coefficients(alpha);
            double q = 0.5 * rho * Math.sqrt(sp2) * area;
            f.add(new Vector3d(su).cross(vs).mul(c[0] * q)).sub(new Vector3d(vs).mul(c[1] * q));
        }
        f.sub(new Vector3d(su).mul(0.5 * rho * area * 0.01 * Math.abs(spanSpeed) * spanSpeed));
        return f.isFinite() ? f : new Vector3d();
    }

    /** 0..1.5: a pilot's / computer's Flight Controller throttle, else the Aeronautics rule (helm W/S, lever, full) */
    static double throttle(PhysicsObject ship, long tick) {
        long[] cmd = CwContent.commandPilot(ship.getUuid(), tick);
        if (cmd != null) return cmd[2] / 1000.0;
        ShipLink.Command c = ShipLink.command(ship, tick);
        if (c != null && "controller".equals(c.source)) return Math.max(0, c.throttle) * (c.afterburner ? 1.25 : 1);
        return Math.max(0, AeroForces.throttle(ship));
    }

    // ================================================================== Blade Controller
    public static class BladeController extends Block implements ITileEntityProvider {
        public BladeController() {
            super(Material.IRON, MapColor.IRON);
            this.setHardness(2.0F);
            this.setSoundType(SoundType.METAL);
            this.setDefaultState(this.blockState.getBaseState().withProperty(BlockKineticDirectionalBase.FACING, EnumFacing.UP));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, BlockKineticDirectionalBase.FACING); }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(BlockKineticDirectionalBase.FACING).getIndex(); }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(BlockKineticDirectionalBase.FACING, EnumFacing.VALUES[(meta & 7) % 6]); }

        @Override
        public IBlockState getStateForPlacement(World w, BlockPos p, EnumFacing side, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(BlockKineticDirectionalBase.FACING, side);
        }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState withRotation(IBlockState s, Rotation r) {
            return s.withProperty(BlockKineticDirectionalBase.FACING, r.rotate(s.getValue(BlockKineticDirectionalBase.FACING)));
        }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) {
            BladeTE t = new BladeTE();
            t.facing = EnumFacing.VALUES[(meta & 7) % 6];
            return t;
        }

        @Override
        @SuppressWarnings("deprecation")
        public boolean isOpaqueCube(IBlockState s) { return false; }

        @Override
        @SuppressWarnings("deprecation")
        public boolean isFullCube(IBlockState s) { return false; }

        @Override
        @SideOnly(Side.CLIENT)
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND) return false;
            TileEntity te = world.getTileEntity(pos);
            if (!(te instanceof BladeTE)) return false;
            BladeTE b = (BladeTE) te;
            ItemStack held = player.getHeldItem(hand);
            if (held.getItem() instanceof BladeItem) {
                if (!world.isRemote && b.insert(held.copy())) {
                    if (!player.capabilities.isCreativeMode) held.shrink(1);
                    AeroBlocks.say(player, "create.clockwork.blades", PropTE.bladeCount(b), Math.round(b.angle));
                }
                return true;
            }
            if (held.isEmpty() && player.isSneaking()) {
                if (!world.isRemote) {
                    ItemStack out = b.takeLast();
                    if (!out.isEmpty() && !player.inventory.addItemStackToInventory(out)) player.dropItem(out, false);
                    AeroBlocks.say(player, "create.clockwork.blades", PropTE.bladeCount(b), Math.round(b.angle));
                }
                return true;
            }
            if (held.isEmpty()) {
                if (!world.isRemote) AeroBlocks.say(player, "create.clockwork.blades", PropTE.bladeCount(b), Math.round(b.angle));
                return true;
            }
            return false;
        }

        @Override
        public void breakBlock(World world, BlockPos pos, IBlockState state) {
            TileEntity te = world.getTileEntity(pos);
            if (te instanceof BladeTE) for (ItemStack s : ((BladeTE) te).blades)
                if (!s.isEmpty()) world.spawnEntity(new EntityItem(world, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, s));
            super.breakBlock(world, pos, state);
        }
    }

    public static class BladeTE extends TileEntity implements ITileEntityWithSubInteractions {
        public final ItemStack[] blades = new ItemStack[8];
        /** pitch, degrees (Clockwork BladeAngle) */
        public float angle = 10;
        /** the hub axis (the face it was put on); kept in NBT so the copy on a contraption knows it too */
        public EnumFacing facing = EnumFacing.UP;
        private final List<SubInteractionBox> boxes = new ArrayList<>();

        public BladeTE() {
            java.util.Arrays.fill(this.blades, ItemStack.EMPTY);
            for (EnumFacing f : EnumFacing.HORIZONTALS)                           // wrench-scroll the pitch on any side
                this.boxes.add(SubInteractionBox.Helper.createCenteredSide(f, 0.3F, (SubInteractionBox.ScrollInteraction) (pl, sneak, held, dir) -> {
                    if (!SubInteractionBox.Helper.basicScrollRequirements(held, sneak)) return false;
                    this.angle = MathHelper.clamp(this.angle + (dir > 0 ? 5 : -5), -90, 90);
                    this.sync();
                    if (pl != null) AeroBlocks.say(pl, "create.clockwork.blades", PropTE.bladeCount(this), Math.round(this.angle));
                    return true;
                }));
        }

        @Override
        public Collection<SubInteractionBox> getSubInteractionBoxes() { return this.boxes; }

        boolean insert(ItemStack s) {
            for (int i = 0; i < 8; i++) if (this.blades[i].isEmpty()) { s.setCount(1); this.blades[i] = s; this.sync(); return true; }
            return false;
        }

        ItemStack takeLast() {
            for (int i = 7; i >= 0; i--) if (!this.blades[i].isEmpty()) { ItemStack s = this.blades[i]; this.blades[i] = ItemStack.EMPTY; this.sync(); return s; }
            return ItemStack.EMPTY;
        }

        void sync() {
            this.markDirty();
            if (this.world != null && !this.world.isRemote) {
                IBlockState s = this.world.getBlockState(this.pos);
                this.world.notifyBlockUpdate(this.pos, s, s, 3);
            }
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            NBTTagList l = new NBTTagList();
            for (ItemStack s : this.blades) l.appendTag(s.writeToNBT(new NBTTagCompound()));
            tag.setTag("Blades", l);
            tag.setFloat("BladeAngle", this.angle);
            tag.setByte("Facing", (byte) this.facing.getIndex());
            return tag;
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            NBTTagList l = tag.getTagList("Blades", 10);
            for (int i = 0; i < 8; i++) this.blades[i] = i < l.tagCount() ? new ItemStack(l.getCompoundTagAt(i)) : ItemStack.EMPTY;
            if (tag.hasKey("BladeAngle")) this.angle = tag.getFloat("BladeAngle");
            if (tag.hasKey("Facing")) this.facing = EnumFacing.VALUES[tag.getByte("Facing") % 6];
        }

        @Override
        public NBTTagCompound getUpdateTag() { return this.writeToNBT(new NBTTagCompound()); }

        @Nullable
        @Override
        public net.minecraft.network.play.server.SPacketUpdateTileEntity getUpdatePacket() {
            return new net.minecraft.network.play.server.SPacketUpdateTileEntity(this.pos, 0, this.getUpdateTag());
        }

        @Override
        public void onDataPacket(net.minecraft.network.NetworkManager net, net.minecraft.network.play.server.SPacketUpdateTileEntity pkt) {
            this.readFromNBT(pkt.getNbtCompound());
        }

        @Override
        @SideOnly(Side.CLIENT)
        public net.minecraft.util.math.AxisAlignedBB getRenderBoundingBox() { return INFINITE_EXTENT_AABB; }
    }

    // ================================================================== blades
    public static class BladeItem extends Item {
        public final boolean wide;

        public BladeItem(boolean wide) {
            this.wide = wide;
            this.setMaxStackSize(16);
        }

        static double length(ItemStack s) {
            NBTTagCompound t = s.getTagCompound();
            double l = t == null ? 0 : t.getDouble("BladeLength");
            return l <= 0 ? 1 : l;
        }

        @Override
        @SideOnly(Side.CLIENT)
        public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
            tooltip.add(net.minecraft.client.resources.I18n.format("create.clockwork.blade_length", length(stack)));
            tooltip.add(net.minecraft.client.resources.I18n.format("create.clockwork.blade_tip"));
        }
    }

    /** Clockwork CraftingTableBladeRecipe: 2+ blades of one kind -> one blade as long as all of them (max 8) */
    public static class BladeJoinRecipe extends IForgeRegistryEntry.Impl<IRecipe> implements IRecipe {
        @Override
        public boolean matches(InventoryCrafting inv, World world) { return this.result(inv) != null; }

        @Nullable
        private ItemStack result(InventoryCrafting inv) {
            Item kind = null;
            int n = 0;
            double len = 0;
            for (int i = 0; i < inv.getSizeInventory(); i++) {
                ItemStack s = inv.getStackInSlot(i);
                if (s.isEmpty()) continue;
                if (!(s.getItem() instanceof BladeItem) || (kind != null && kind != s.getItem())) return null;
                kind = s.getItem();
                len += BladeItem.length(s);
                n++;
            }
            if (n < 2 || len > CwContent.Cfg.maxBladeLength) return null;
            ItemStack out = new ItemStack(kind);
            NBTTagCompound t = new NBTTagCompound();
            t.setDouble("BladeLength", len);
            out.setTagCompound(t);
            return out;
        }

        @Override
        public ItemStack getCraftingResult(InventoryCrafting inv) {
            ItemStack r = this.result(inv);
            return r == null ? ItemStack.EMPTY : r;
        }

        @Override
        public boolean canFit(int w, int h) { return w * h >= 2; }

        @Override
        public ItemStack getRecipeOutput() { return ItemStack.EMPTY; }

        @Override
        public boolean isDynamic() { return true; }

        @Override
        public NonNullList<ItemStack> getRemainingItems(InventoryCrafting inv) { return NonNullList.withSize(inv.getSizeInventory(), ItemStack.EMPTY); }
    }
}
