package nl.melonstudios.create.clockwork;

import com.melonstudios.melonlib.network.TrackedByteBuf;
import io.netty.buffer.ByteBuf;
import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Items;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.PacketBuffer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ITickable;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraft.world.storage.WorldSavedData;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.common.network.internal.FMLProxyPacket;
import net.minecraftforge.fml.common.registry.GameRegistry;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.aeronautics.AeroBlocks;
import nl.melonstudios.create.aeronautics.AeroContent;
import nl.melonstudios.create.aeronautics.AeroForces;
import nl.melonstudios.create.block.BlockKineticDirectionalBase;
import nl.melonstudios.create.legacyplus.LPTileBase;
import nl.melonstudios.create.network.CPacketBase;
import nl.melonstudios.create.network.CreateLegacyPacketManager;
import nl.melonstudios.create.network.SPacketBase;
import nl.melonstudios.create.tileentity.TileEntityFluidTank;
import nl.melonstudios.create.tileentity.TileEntityKinetic;
import nl.melonstudios.create.util.ShipSpace;
import nl.melonstudios.create.util.interfaces.IBoilerAttachment;
import nl.melonstudios.create.util.interfaces.IRotate;
import org.joml.Vector3d;
import org.valkyrienskies.mod.common.ships.ship_world.PhysicsObject;
import org.valkyrienskies.mod.common.util.ValkyrienUtils;
import valkyrienwarfare.api.TransformType;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Clockwork parity pass, machines: Radiator, Heat Exchanger, Steam Extractor (on our Kelvin gas port), Universal
 * Shaft + Compressible Shaft, Rope Knot, Lubricant, Clampotron, and the Thinkable family (Thinkable, Thinkable Relay,
 * Combobulator). Ported from Clockwork 0.6 (Apache-2.0): RadiatorBlock, HeatExchangerBlock, SteamGeneratorBlockEntity,
 * UniversalShaftBlock(+Entity, Item), RopeKnotItem, LubricantItem, ClampotronBlockEntity, ThinkableItem,
 * ThinkableRelayBlock, CombobulatorBlock(+Runtime). Simplifications are named where they happen.
 */
public final class CwParityMachines {
    private CwParityMachines() { }

    public static final PropertyDirection FACING = BlockKineticDirectionalBase.FACING;

    public static final Radiator RADIATOR = named(new Radiator(), "radiator");
    public static final HeatExchanger HEAT_EXCHANGER = named(new HeatExchanger(), "heat_exchanger");
    public static final SteamExtractor STEAM_GENERATOR = named(new SteamExtractor(), "steam_generator");
    public static final UniversalShaft UNIVERSAL_SHAFT = named(new UniversalShaft(), "universal_shaft");
    public static final Clampotron CLAMPOTRON = named(new Clampotron(), "clampotron");
    public static final Combobulator COMBOBULATOR = named(new Combobulator(), "combobulator");
    public static final Relay THINKABLE_RELAY = named(new Relay(), "thinkable_relay");
    public static final Item UNIVERSAL_SHAFT_ITEM = item(new CompressibleShaft(), "universal_shaft_item");
    public static final Item ROPE_KNOT = item(new RopeKnot(), "rope_knot");
    public static final Item LUBRICANT = item(new Lubricant(), "lubricant");
    public static final Item THINKABLE = item(new Thinkable(), "thinkable");
    static final Block[] BLOCKS = {RADIATOR, HEAT_EXCHANGER, STEAM_GENERATOR, UNIVERSAL_SHAFT, CLAMPOTRON, COMBOBULATOR, THINKABLE_RELAY};
    static final Item[] ITEMS = {UNIVERSAL_SHAFT_ITEM, ROPE_KNOT, LUBRICANT, THINKABLE};

    private static <T extends Block> T named(T b, String name) {
        b.setRegistryName("create", name);
        b.setUnlocalizedName("create." + name);
        b.setCreativeTab(CwParity.TAB);
        return b;
    }

    private static Item item(Item i, String name) { return i.setRegistryName("create", name).setUnlocalizedName("create." + name).setCreativeTab(CwParity.TAB); }

    static void registerBlocks(RegistryEvent.Register<Block> event) {
        event.getRegistry().registerAll(BLOCKS);
        te(ExchangerTE.class, "cw_heat_exchanger");
        te(ExtractorTE.class, "cw_steam_generator");
        te(UniversalTE.class, "cw_universal_shaft");
        te(ClampotronTE.class, "cw_clampotron");
        te(CombobulatorTE.class, "cw_combobulator");
        te(RelayTE.class, "cw_thinkable_relay");
    }

    private static void te(Class<? extends TileEntity> c, String n) { GameRegistry.registerTileEntity(c, new net.minecraft.util.ResourceLocation("create", n)); }

    static void registerItems(RegistryEvent.Register<Item> event) {
        for (Block b : BLOCKS) event.getRegistry().register(new ItemBlock(b).setRegistryName(b.getRegistryName()));
        event.getRegistry().registerAll(ITEMS);
        for (Block b : new Block[]{UNIVERSAL_SHAFT, CLAMPOTRON, COMBOBULATOR, THINKABLE_RELAY, STEAM_GENERATOR, HEAT_EXCHANGER, RADIATOR})
            com.melonstudios.melonlib.blockdict.BlockDictionary.registerOre("create:wrenchPickup", b, true);
    }

    static void stress(nl.melonstudios.create.event.RegisterStressValuesEvent e) {
        e.registerStress(CLAMPOTRON, 8.0F);
    }


    // ================================================================ gas: radiator / heat exchanger / steam extractor
    /** an axis-ported gas block (ports on both ends of FACING's axis) */
    public abstract static class PortedGas extends CwGasBlocks.GasBlockBase {
        PortedGas() {
            super(CwGas.DUCT_VOLUME);
            this.setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.UP));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING); }

        @Override
        public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(FACING, EnumFacing.getFront(meta & 7)); }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(FACING).getIndex(); }

        @Override
        public IBlockState getStateForPlacement(World w, BlockPos pos, EnumFacing side, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(FACING, side);
        }

        @Override
        public boolean gasConnects(World world, BlockPos pos, IBlockState state, EnumFacing side) { return side.getAxis() == state.getValue(FACING).getAxis(); }
    }

    /** Clockwork's Radiator: a length of duct with fins - the gas in it gives its heat to the air much faster than a duct */
    public static class Radiator extends PortedGas {
        @Override
        public double gasAmbientConductance(IBlockState state) { return CwParity.Cfg.radiatorConductance; }
    }

    /**
     * Clockwork's Heat Exchanger: exchanges heat with parallel heat exchangers touching its sides, without mixing the
     * gases. Each touching pair trades exchangerConductance J per tick per kelvin of difference.
     */
    public static class HeatExchanger extends PortedGas {
        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new ExchangerTE(); }
    }

    public static class ExchangerTE extends CwGasBlocks.GasTE {
        @Override
        protected void serverTick(CwGas.Node n) {
            IBlockState s = this.world.getBlockState(this.pos);
            if (!(s.getBlock() instanceof HeatExchanger)) return;
            EnumFacing.Axis axis = s.getValue(FACING).getAxis();
            for (EnumFacing f : EnumFacing.VALUES) {
                if (f.getAxis() == axis || f.getAxisDirection() == EnumFacing.AxisDirection.NEGATIVE) continue;   // each pair once, from its negative end
                BlockPos o = this.pos.offset(f);
                IBlockState os = this.world.getBlockState(o);
                if (!(os.getBlock() instanceof HeatExchanger) || os.getValue(FACING).getAxis() != axis) continue;
                CwGas.Node m = CwGas.node(this.world, o);
                if (m == null || m == n) continue;
                double q = CwParity.Cfg.exchangerConductance * (n.temperature() - m.temperature()) * 0.5;
                n.heat(-q);
                m.heat(q);
            }
        }
    }

    /**
     * Clockwork's Steam Extractor (steam_generator): put it on a boiler (its back against the tank); it counts as an
     * engine for the boiler and pulls steam into its duct: up to 0.1 kg a tick x the boiler's engine efficiency, at
     * 80 x (heat x 100)^0.34 K, stopping at 17 MPa / 8 per heat level (SteamGeneratorBlockEntity).
     */
    public static class SteamExtractor extends PortedGas {
        @Override
        public boolean gasConnects(World world, BlockPos pos, IBlockState state, EnumFacing side) { return side == state.getValue(FACING); }

        @Override
        public IBlockState getStateForPlacement(World w, BlockPos pos, EnumFacing side, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(FACING, side);   // the clicked tank face: duct port points away from it
        }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new ExtractorTE(); }
    }

    public static class ExtractorTE extends CwGasBlocks.GasTE implements IBoilerAttachment {
        @Override
        public EnumFacing boilerSide() {
            IBlockState s = this.world.getBlockState(this.pos);
            return s.getBlock() instanceof SteamExtractor ? s.getValue(FACING).getOpposite() : EnumFacing.DOWN;
        }

        @Override
        protected void serverTick(CwGas.Node n) {
            TileEntity t = this.world.getTileEntity(this.pos.offset(this.boilerSide()));
            if (!(t instanceof TileEntityFluidTank)) return;
            TileEntityFluidTank tank = (TileEntityFluidTank) t;
            TileEntityFluidTank boiler = tank.controller(tank.boilerGroup());
            boiler.evaluateBoiler();
            float eff = MathHelper.clamp(boiler.engineEfficiency(), 0, 1);
            if (eff <= 0 || boiler.activeHeat == 0 && !boiler.passiveHeat) return;
            double heat = Math.max(0.25, boiler.activeHeat);
            if (n.pressure() > 17e6 / 8 * Math.max(1, boiler.activeHeat)) return;
            n.add(CwGas.STEAM, 0.1 * eff, 80 * Math.pow(heat * 100, 0.34));
        }
    }

    // ================================================================ Universal Shaft
    /**
     * Clockwork's Universal Shaft: a joint whose shaft side (FACING) takes rotation; a Compressible Shaft carried from one
     * joint to another (up to universalShaftRange blocks, any angle) joins them and turns the far one at the same speed.
     */
    public static class UniversalShaft extends BlockKineticDirectionalBase implements ITileEntityProvider {
        public UniversalShaft() {
            super(Material.ROCK, MapColor.STONE);
            this.setHardness(1.5F);
            this.setSoundType(SoundType.WOOD);
        }

        @Override
        public boolean hasShaftTowards(World world, BlockPos pos, IBlockState state, EnumFacing side) { return side == state.getValue(FACING); }

        @Override
        public EnumFacing.Axis getRotationAxis(IBlockState state) { return state.getValue(FACING).getAxis(); }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World w, int meta) { return new UniversalTE(); }

        @Override
        @SuppressWarnings("deprecation")
        public boolean isOpaqueCube(IBlockState s) { return false; }

        @Override
        @SuppressWarnings("deprecation")
        public boolean isFullCube(IBlockState s) { return false; }

        @Override
        public net.minecraft.util.BlockRenderLayer getBlockLayer() { return net.minecraft.util.BlockRenderLayer.CUTOUT; }

        @Override
        public void breakBlock(World w, BlockPos pos, IBlockState s) {
            TileEntity te = w.getTileEntity(pos);
            if (te instanceof UniversalTE && ((UniversalTE) te).partner != null) {
                ((UniversalTE) te).unlink(true);
                spawnAsEntity(w, pos, new ItemStack(UNIVERSAL_SHAFT_ITEM));
            }
            super.breakBlock(w, pos, s);
        }
    }

    public static class UniversalTE extends TileEntityKinetic {
        @Nullable
        public BlockPos partner;

        @Nullable
        public UniversalTE partnerTE() {
            if (this.partner == null || this.world == null || !this.world.isBlockLoaded(this.partner)) return null;
            TileEntity t = this.world.getTileEntity(this.partner);
            return t instanceof UniversalTE && this.pos.equals(((UniversalTE) t).partner) ? (UniversalTE) t : null;
        }

        EnumFacing facing() {
            IBlockState s = this.getState();
            return s.getBlock() instanceof UniversalShaft ? s.getValue(FACING) : EnumFacing.UP;
        }

        @Override
        public LinkedList<BlockPos> addPropagationLocations(IRotate block, IBlockState state, LinkedList<BlockPos> neighbours) {
            if (this.partner != null) neighbours.add(this.partner);
            return super.addPropagationLocations(block, state, neighbours);
        }

        /**
         * the far joint turns at the same speed about the rod; seen against each joint's own axis that is
         * -sign(facing A) x sign(facing B) (a straight run, west-facing joint to east-facing joint, gives +1)
         */
        @Override
        public float propagateRotationTo(TileEntityKinetic target, IBlockState from, IBlockState to, BlockPos diff, boolean axes, boolean cogs) {
            if (!(target instanceof UniversalTE) || this.partner == null || !this.partner.equals(target.getPos())) return 0;
            if (!this.pos.equals(((UniversalTE) target).partner)) return 0;
            int a = this.facing().getAxisDirection().getOffset(), b = ((UniversalTE) target).facing().getAxisDirection().getOffset();
            return -a * b;
        }

        void link(BlockPos other) {
            this.detachKinetics();
            this.partner = other;
            this.attachKinetics();
            this.sync();
        }

        void unlink(boolean both) {
            UniversalTE o = both ? this.partnerTE() : null;
            this.detachKinetics();
            this.partner = null;
            this.attachKinetics();
            this.sync();
            if (o != null) o.unlink(false);
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound t) {
            super.writeToNBT(t);
            if (this.partner != null) t.setLong("Partner", this.partner.toLong());
            return t;
        }

        @Override
        public void readFromNBT(NBTTagCompound t) {
            super.readFromNBT(t);
            this.partner = t.hasKey("Partner") ? BlockPos.fromLong(t.getLong("Partner")) : null;
        }

        @Override
        public void writePacket(TrackedByteBuf buf) throws java.io.IOException {
            super.writePacket(buf);
            buf.writeLong(this.partner == null ? Long.MIN_VALUE : this.partner.toLong());
        }

        @Override
        public void readPacket(ByteBuf buf) throws java.io.IOException {
            super.readPacket(buf);
            long l = buf.readLong();
            this.partner = l == Long.MIN_VALUE ? null : BlockPos.fromLong(l);
        }

        @Override
        public AxisAlignedBB getRenderBoundingBox() {
            return this.partner == null ? new AxisAlignedBB(this.pos) : new AxisAlignedBB(this.pos, this.partner).grow(1);
        }
    }

    /** Compressible Shaft: right-click one Universal Shaft joint, then another, to join them */
    public static class CompressibleShaft extends Item {
        @Override
        public EnumActionResult onItemUse(EntityPlayer pl, World w, BlockPos pos, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            TileEntity te = w.getTileEntity(pos);
            if (!(te instanceof UniversalTE)) return EnumActionResult.PASS;
            if (w.isRemote) return EnumActionResult.SUCCESS;
            ItemStack s = pl.getHeldItem(hand);
            NBTTagCompound tag = s.getTagCompound();
            if (tag == null || !tag.hasKey("First")) {
                if (((UniversalTE) te).partner != null) { AeroBlocks.say(pl, "create.clockwork.ushaft_taken"); return EnumActionResult.SUCCESS; }
                if (tag == null) s.setTagCompound(tag = new NBTTagCompound());
                tag.setLong("First", pos.toLong());
                AeroBlocks.say(pl, "create.clockwork.ushaft_started");
                return EnumActionResult.SUCCESS;
            }
            BlockPos first = BlockPos.fromLong(tag.getLong("First"));
            s.setTagCompound(null);
            TileEntity a = w.getTileEntity(first);
            if (first.equals(pos)) { AeroBlocks.say(pl, "create.clockwork.ushaft_self"); return EnumActionResult.SUCCESS; }
            if (!(a instanceof UniversalTE) || ((UniversalTE) te).partner != null || ((UniversalTE) a).partner != null) { AeroBlocks.say(pl, "create.clockwork.ushaft_failed"); return EnumActionResult.SUCCESS; }
            if (first.distanceSq(pos) > CwParity.Cfg.universalShaftRange * CwParity.Cfg.universalShaftRange) { AeroBlocks.say(pl, "create.clockwork.ushaft_far"); return EnumActionResult.SUCCESS; }
            ((UniversalTE) a).link(pos);
            ((UniversalTE) te).link(first);
            if (!pl.capabilities.isCreativeMode) s.shrink(1);
            w.playSound(null, pos, SoundEvents.BLOCK_WOOD_PLACE, SoundCategory.BLOCKS, 1, 0.8F);
            AeroBlocks.say(pl, "create.clockwork.ushaft_connected");
            return EnumActionResult.SUCCESS;
        }

        @Override
        @SideOnly(Side.CLIENT)
        public boolean hasEffect(ItemStack s) { return s.hasTagCompound() && s.getTagCompound().hasKey("First"); }
    }

    // ================================================================ Rope Knot
    /**
     * Clockwork's Rope Knot: tie two block faces together with a rope (one knot per rope). Same rope as the Wanderwand's
     * BIND (pull-only, stretches a little, rides like it: right-click the rope with an empty hand), but world-to-world
     * ropes are allowed (they just hang there). Sneak + use in the air drops an unfinished rope.
     */
    public static class RopeKnot extends Item {
        static final Map<UUID, Object[]> FIRST = new ConcurrentHashMap<>();

        @Override
        public EnumActionResult onItemUse(EntityPlayer pl, World w, BlockPos pos, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (w.isRemote) return EnumActionResult.SUCCESS;
            Object[] here = CwWand.anchor(w, pos, side, hx, hy, hz);
            Object[] first = FIRST.remove(pl.getUniqueID());
            if (first == null) {
                FIRST.put(pl.getUniqueID(), here);
                AeroBlocks.say(pl, "create.clockwork.wand_first.bind");
                w.playSound(null, pos, SoundEvents.ENTITY_LEASHKNOT_PLACE, SoundCategory.PLAYERS, 0.6F, 1.2F);
                return EnumActionResult.SUCCESS;
            }
            UUID sa = (UUID) first[0], sb = (UUID) here[0];
            if (sa != null && sa.equals(sb)) { AeroBlocks.say(pl, "create.clockwork.wand_same_ship"); return EnumActionResult.SUCCESS; }
            PhysicsObject a = nl.melonstudios.create.aeronautics.AeroShips.byId(w, sa), b = nl.melonstudios.create.aeronautics.AeroShips.byId(w, sb);
            if ((sa != null && a == null) || (sb != null && b == null)) { AeroBlocks.say(pl, "create.clockwork.wand_unloaded"); return EnumActionResult.SUCCESS; }
            CwWand.LinkEntity e = new CwWand.LinkEntity(w);
            e.rope = true;
            e.shipA = sa; e.shipB = sb;
            e.la = (Vector3d) first[1]; e.lb = (Vector3d) here[1];
            Vector3d wa = CwWand.worldOf(a, e.la), wb = CwWand.worldOf(b, e.lb);
            e.length = wa.distance(wb);
            if (e.length > CwContent.Cfg.wandRopeMax) { AeroBlocks.say(pl, "create.clockwork.wand_too_far", Math.round(e.length)); return EnumActionResult.SUCCESS; }
            Vector3d mid = new Vector3d(wa).add(wb).mul(0.5);
            e.setPosition(mid.x, mid.y, mid.z);
            e.syncData();
            w.spawnEntity(e);
            if (!pl.capabilities.isCreativeMode) pl.getHeldItem(hand).shrink(1);
            AeroBlocks.say(pl, "create.clockwork.wand_bound", Math.round(e.length * 10) / 10.0);
            w.playSound(null, pos, SoundEvents.ENTITY_LEASHKNOT_PLACE, SoundCategory.PLAYERS, 0.8F, 1.0F);
            return EnumActionResult.SUCCESS;
        }

        @Override
        public net.minecraft.util.ActionResult<ItemStack> onItemRightClick(World w, EntityPlayer pl, EnumHand hand) {
            if (!w.isRemote && pl.isSneaking() && FIRST.remove(pl.getUniqueID()) != null) AeroBlocks.say(pl, "create.clockwork.rope_cancelled");
            return new net.minecraft.util.ActionResult<>(EnumActionResult.SUCCESS, pl.getHeldItem(hand));
        }
    }

    // ================================================================ Lubricant
    /**
     * Clockwork's Lubricant: right-click two corners to coat the blocks between them (at most 4096 blocks, no side over 64);
     * left-click a coated block to scrape its area off. Things walking on a coated block slide like on ice (we take the
     * block's friction back out each tick: 1.12 has no per-position friction hook). Coatings are saved per world and
     * sent to every client so the player's own movement slides too. VS1 ships ignore it (no contact friction there).
     */
    public static class Lubricant extends Item {
        static final Map<UUID, BlockPos> FIRST = new ConcurrentHashMap<>();

        @Override
        public EnumActionResult onItemUse(EntityPlayer pl, World w, BlockPos pos, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (w.isRemote) return EnumActionResult.SUCCESS;
            BlockPos first = FIRST.remove(pl.getUniqueID());
            if (first == null) { FIRST.put(pl.getUniqueID(), pos); AeroBlocks.say(pl, "create.clockwork.lubricant_first"); return EnumActionResult.SUCCESS; }
            int[] box = {Math.min(first.getX(), pos.getX()), Math.min(first.getY(), pos.getY()), Math.min(first.getZ(), pos.getZ()),
                    Math.max(first.getX(), pos.getX()), Math.max(first.getY(), pos.getY()), Math.max(first.getZ(), pos.getZ())};
            int dx = box[3] - box[0] + 1, dy = box[4] - box[1] + 1, dz = box[5] - box[2] + 1;
            if (dx > 64 || dy > 64 || dz > 64 || (long) dx * dy * dz > 4096) { AeroBlocks.say(pl, "create.clockwork.lubricant_big"); return EnumActionResult.SUCCESS; }
            Coats.get(w).add(w, box);
            if (!pl.capabilities.isCreativeMode) pl.getHeldItem(hand).shrink(1);
            w.playSound(null, pos, SoundEvents.BLOCK_SLIME_PLACE, SoundCategory.PLAYERS, 1, 1.4F);
            AeroBlocks.say(pl, "create.clockwork.lubricant_coated", dx * dy * dz);
            return EnumActionResult.SUCCESS;
        }
    }

    /** the coated boxes of one world (saved) + the client's copy */
    public static class Coats extends WorldSavedData {
        static final String ID = "create_clockwork_lubricant";
        final List<int[]> boxes = new CopyOnWriteArrayList<>();
        /** client copy, per dimension */
        static final Map<Integer, List<int[]>> CLIENT = new ConcurrentHashMap<>();

        public Coats(String id) { super(id); }

        static Coats get(World w) {
            Coats c = (Coats) w.getPerWorldStorage().getOrLoadData(Coats.class, ID);
            if (c == null) { c = new Coats(ID); w.getPerWorldStorage().setData(ID, c); }
            return c;
        }

        void add(World w, int[] b) { this.boxes.add(b); this.markDirty(); sync(w, null); }

        boolean removeAt(World w, BlockPos p) {
            boolean any = this.boxes.removeIf(b -> in(b, p));
            if (any) { this.markDirty(); sync(w, null); }
            return any;
        }

        static boolean in(int[] b, BlockPos p) {
            return p.getX() >= b[0] && p.getY() >= b[1] && p.getZ() >= b[2] && p.getX() <= b[3] && p.getY() <= b[4] && p.getZ() <= b[5];
        }

        static boolean coated(World w, BlockPos p) {
            List<int[]> l = w.isRemote ? CLIENT.get(w.provider.getDimension()) : get(w).boxes;
            if (l == null) return false;
            for (int[] b : l) if (in(b, p)) return true;
            return false;
        }

        static void sync(World w, @Nullable EntityPlayerMP only) {
            FMLProxyPacket pkt = CoatPacket.INSTANCE.make(w.provider.getDimension(), get(w).boxes);
            if (only != null) CreateLegacyPacketManager.sendTo(pkt, only);
            else CreateLegacyPacketManager.sendToDimension(pkt, w.provider.getDimension());
        }

        @Override
        public void readFromNBT(NBTTagCompound t) {
            this.boxes.clear();
            NBTTagList l = t.getTagList("Boxes", 11);
            for (int i = 0; i < l.tagCount(); i++) this.boxes.add(l.getIntArrayAt(i));
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound t) {
            NBTTagList l = new NBTTagList();
            for (int[] b : this.boxes) l.appendTag(new net.minecraft.nbt.NBTTagIntArray(b));
            t.setTag("Boxes", l);
            return t;
        }
    }

    /** server -> client: every coated box of one dimension */
    public static final class CoatPacket extends CPacketBase {
        public static final CoatPacket INSTANCE = new CoatPacket();

        FMLProxyPacket make(int dim, List<int[]> boxes) {
            PacketBuffer b = this.buf();
            b.writeInt(dim);
            b.writeVarInt(boxes.size());
            for (int[] x : boxes) for (int v : x) b.writeInt(v);
            return new FMLProxyPacket(b, CreateLegacyPacketManager.CHANNEL);
        }

        @Nullable
        @Override
        @SideOnly(Side.CLIENT)
        public FMLProxyPacket handle(PacketBuffer data) {
            int dim = data.readInt(), n = Math.min(4096, data.readVarInt());
            List<int[]> l = new CopyOnWriteArrayList<>();
            for (int i = 0; i < n; i++) { int[] x = new int[6]; for (int k = 0; k < 6; k++) x[k] = data.readInt(); l.add(x); }
            Coats.CLIENT.put(dim, l);
            return null;
        }
    }

    // ================================================================ Thinkables
    /** something a Thinkable can read a precise number from */
    public interface ThinkSource {
        double thinkValue();
    }

    /** something with Thinkable inputs (slot from the clicked face) */
    public interface ThinkInput {
        /** which input the clicked side is, or -1 */
        int thinkSlot(EnumFacing side);

        void bindThink(int slot, @Nullable BlockPos source);
    }

    static final double THINK_RANGE = 24;

    /** the precise value at `src`: a ThinkSource, a Clockwork sensor's reading, else the redstone power there */
    static double read(World w, @Nullable BlockPos src) {
        if (src == null || !w.isBlockLoaded(src)) return Double.NaN;
        TileEntity te = w.getTileEntity(src);
        if (te instanceof ThinkSource) return ((ThinkSource) te).thinkValue();
        if (te instanceof CwSensors.SensorTE) return ((CwSensors.SensorTE) te).value;
        return w.isBlockIndirectlyGettingPowered(src);
    }

    /**
     * Clockwork's Thinkable: click a device (a sensor, a combobulator, a relay, or any block - its redstone level), then
     * an input face of a Combobulator / Relay / Clampotron within 24 blocks: that input now reads the device's exact
     * value instead of 0-15 redstone. Click an input face with an empty Thinkable to clear it.
     */
    public static class Thinkable extends Item {
        Thinkable() { this.setMaxStackSize(1); }

        @Override
        public EnumActionResult onItemUse(EntityPlayer pl, World w, BlockPos pos, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (w.isRemote) return EnumActionResult.SUCCESS;
            ItemStack s = pl.getHeldItem(hand);
            TileEntity te = w.getTileEntity(pos);
            NBTTagCompound tag = s.getTagCompound();
            BlockPos src = tag != null && tag.hasKey("Source") ? BlockPos.fromLong(tag.getLong("Source")) : null;
            if (te instanceof ThinkInput && (src != null || pl.isSneaking())) {
                int slot = ((ThinkInput) te).thinkSlot(side);
                if (slot < 0) { AeroBlocks.say(pl, "create.clockwork.thinkable_no_input"); return EnumActionResult.SUCCESS; }
                if (src != null && src.distanceSq(pos) > THINK_RANGE * THINK_RANGE) { AeroBlocks.say(pl, "create.clockwork.thinkable_far"); return EnumActionResult.SUCCESS; }
                ((ThinkInput) te).bindThink(slot, src);
                AeroBlocks.say(pl, src == null ? "create.clockwork.thinkable_disconnected" : "create.clockwork.thinkable_connected");
                w.playSound(null, pos, SoundEvents.BLOCK_NOTE_PLING, SoundCategory.PLAYERS, 0.6F, src == null ? 0.7F : 1.6F);
                return EnumActionResult.SUCCESS;
            }
            if (tag == null) s.setTagCompound(tag = new NBTTagCompound());
            tag.setLong("Source", pos.toLong());
            AeroBlocks.say(pl, "create.clockwork.thinkable_selected");
            w.playSound(null, pos, SoundEvents.BLOCK_NOTE_HAT, SoundCategory.PLAYERS, 0.6F, 1.4F);
            return EnumActionResult.SUCCESS;
        }

        @Override
        @SideOnly(Side.CLIENT)
        public void addInformation(ItemStack s, @Nullable World w, List<String> tip, ITooltipFlag flag) {
            tip.add(net.minecraft.client.resources.I18n.format("create.clockwork.thinkable_tip"));
            if (s.hasTagCompound() && s.getTagCompound().hasKey("Source")) {
                BlockPos p = BlockPos.fromLong(s.getTagCompound().getLong("Source"));
                tip.add(net.minecraft.client.resources.I18n.format("create.clockwork.thinkable_from", p.getX(), p.getY(), p.getZ()));
            }
        }

        @Override
        @SideOnly(Side.CLIENT)
        public boolean hasEffect(ItemStack s) { return s.hasTagCompound() && s.getTagCompound().hasKey("Source"); }
    }

    /** a facing block with thinkable inputs that also outputs redstone */
    public abstract static class ThinkBlock extends Block implements ITileEntityProvider {
        ThinkBlock() {
            super(Material.IRON, MapColor.ADOBE);
            this.setHardness(2.0F);
            this.setSoundType(SoundType.METAL);
            this.setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING); }

        @Override
        public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(FACING, EnumFacing.getFront(meta & 7)); }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(FACING).getIndex(); }

        @Override
        public IBlockState getStateForPlacement(World w, BlockPos pos, EnumFacing side, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(FACING, placer.getHorizontalFacing().getOpposite());
        }

        @Override
        @SuppressWarnings("deprecation")
        public boolean canProvidePower(IBlockState s) { return true; }

        @Override
        @SuppressWarnings("deprecation")
        public int getWeakPower(IBlockState s, IBlockAccess w, BlockPos p, EnumFacing side) {
            TileEntity te = w.getTileEntity(p);
            return te instanceof ThinkTE ? ((ThinkTE) te).power(s, side) : 0;
        }

        @Override
        @SuppressWarnings("deprecation")
        public boolean isOpaqueCube(IBlockState s) { return false; }

        @Override
        @SuppressWarnings("deprecation")
        public boolean isFullCube(IBlockState s) { return false; }

        @Override
        @SuppressWarnings("deprecation")
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return new AxisAlignedBB(0, 0, 0, 1, 6 / 16D, 1); }
    }

    /** shared: bound sources per input, a precise output, redstone out */
    public abstract static class ThinkTE extends LPTileBase implements ITickable, ThinkInput, ThinkSource {
        final BlockPos[] sources;
        double out = 0;
        int lastPower = -1;

        ThinkTE(int inputs) { this.sources = new BlockPos[inputs]; }

        @Override
        public double thinkValue() { return this.out; }

        @Override
        public void bindThink(int slot, @Nullable BlockPos source) { this.sources[slot] = source; this.sync(); }

        abstract int power(IBlockState s, EnumFacing side);

        EnumFacing facing() {
            IBlockState s = this.world.getBlockState(this.pos);
            return s.getBlock() instanceof ThinkBlock ? s.getValue(FACING) : EnumFacing.NORTH;
        }

        /** input `slot`: its thinkable source, else the redstone level coming in from `side` */
        double input(int slot, EnumFacing side) {
            if (this.sources[slot] != null) return read(this.world, this.sources[slot]);
            return this.world.getRedstonePower(this.pos.offset(side), side);
        }

        void outputChanged(int power) {
            if (power == this.lastPower) return;
            this.lastPower = power;
            this.world.notifyNeighborsOfStateChange(this.pos, this.getBlockType(), false);
            this.sync();
        }

        @Override
        protected void save(NBTTagCompound t) {
            for (int i = 0; i < this.sources.length; i++) if (this.sources[i] != null) t.setLong("Src" + i, this.sources[i].toLong());
            t.setDouble("Out", this.out);
        }

        @Override
        protected void load(NBTTagCompound t) {
            for (int i = 0; i < this.sources.length; i++) this.sources[i] = t.hasKey("Src" + i) ? BlockPos.fromLong(t.getLong("Src" + i)) : null;
            this.out = t.getDouble("Out");
        }
    }

    // ---------------------------------------------------------------- Combobulator
    public enum Op {
        ADD, SUBTRACT, MULTIPLY, DIVIDE, MIN, MAX, GREATER, LESS, EQUAL, ABS, NEGATE, CONSTANT, SCALE;

        double apply(double a, double b, double c) {
            switch (this) {
                case ADD: return a + b;
                case SUBTRACT: return a - b;
                case MULTIPLY: return a * b;
                case DIVIDE: return b == 0 ? 0 : a / b;
                case MIN: return Math.min(a, b);
                case MAX: return Math.max(a, b);
                case GREATER: return a > b ? c : 0;
                case LESS: return a < b ? c : 0;
                case EQUAL: return Math.abs(a - b) <= 0.5 ? c : 0;
                case ABS: return Math.abs(a);
                case NEGATE: return -a;
                case CONSTANT: return c;
                default: return a * c;
            }
        }
    }

    /**
     * Clockwork's Combobulator: a programmable number block. Inputs A (its left side) and B (its right side) read redstone,
     * or exact values through Thinkables; a function (screen: right-click) combines them; the front gives the result as
     * redstone (|x| clamped 0-15) and, through a Thinkable, exactly. C is the screen's constant (the "true" output of
     * comparisons, the scale factor of SCALE). Clockwork's node routines / plan files are its Plotting Table's job.
     */
    public static class Combobulator extends ThinkBlock {
        @Nullable
        @Override
        public TileEntity createNewTileEntity(World w, int meta) { return new CombobulatorTE(); }

        @Override
        public boolean onBlockActivated(World w, BlockPos pos, IBlockState s, EntityPlayer pl, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (pl.isSneaking() || pl.getHeldItem(hand).getItem() == THINKABLE) return false;
            if (w.isRemote) nl.melonstudios.create.CreateLegacy.proxy.openCombobulator(pos);
            return true;
        }
    }

    public static class CombobulatorTE extends ThinkTE {
        public Op op = Op.ADD;
        public double constant = 15;
        public double a, b;

        public CombobulatorTE() { super(2); }

        @Override
        public int thinkSlot(EnumFacing side) {
            EnumFacing f = this.facing();
            return side == f.rotateY() ? 1 : side == f.rotateYCCW() ? 0 : -1;
        }

        @Override
        public void update() {
            if (this.world.isRemote || this.world.getTotalWorldTime() % 2 != 0) return;
            EnumFacing f = this.facing();
            this.a = this.input(0, f.rotateYCCW());
            this.b = this.input(1, f.rotateY());
            double r = this.op.apply(Double.isFinite(this.a) ? this.a : 0, Double.isFinite(this.b) ? this.b : 0, this.constant);
            this.out = Double.isFinite(r) ? r : 0;
            this.outputChanged(MathHelper.clamp((int) Math.round(Math.abs(this.out)), 0, 15));
        }

        @Override
        int power(IBlockState s, EnumFacing side) { return side == s.getValue(FACING).getOpposite() ? Math.max(0, this.lastPower) : 0; }

        @Override
        protected void save(NBTTagCompound t) {
            super.save(t);
            t.setByte("Op", (byte) this.op.ordinal());
            t.setDouble("C", this.constant);
            t.setDouble("A", this.a);
            t.setDouble("B", this.b);
        }

        @Override
        protected void load(NBTTagCompound t) {
            super.load(t);
            this.op = Op.values()[Math.floorMod(t.getByte("Op"), Op.values().length)];
            this.constant = t.hasKey("C") ? t.getDouble("C") : 15;
            this.a = t.getDouble("A");
            this.b = t.getDouble("B");
        }
    }

    // ---------------------------------------------------------------- Thinkable Relay
    /** Clockwork's Thinkable Relay: one thinkable input (any side); passes the exact value on and gives it as redstone on every side */
    public static class Relay extends ThinkBlock {
        @Nullable
        @Override
        public TileEntity createNewTileEntity(World w, int meta) { return new RelayTE(); }
    }

    public static class RelayTE extends ThinkTE {
        public RelayTE() { super(1); }

        @Override
        public int thinkSlot(EnumFacing side) { return 0; }

        @Override
        public void update() {
            if (this.world.isRemote || this.world.getTotalWorldTime() % 2 != 0) return;
            double v = this.sources[0] != null ? read(this.world, this.sources[0]) : 0;
            this.out = Double.isFinite(v) ? v : 0;
            this.outputChanged(MathHelper.clamp((int) Math.round(Math.abs(this.out)), 0, 15));
        }

        @Override
        int power(IBlockState s, EnumFacing side) { return Math.max(0, this.lastPower); }
    }

    /** client -> server: combobulator settings */
    public static final class Packet extends SPacketBase {
        public static final Packet INSTANCE = new Packet();

        public FMLProxyPacket combobulator(BlockPos pos, int op, double constant) {
            PacketBuffer b = this.buf();
            b.writeBlockPos(pos);
            b.writeByte(op);
            b.writeDouble(constant);
            return new FMLProxyPacket(b, CreateLegacyPacketManager.CHANNEL);
        }

        @Nullable
        @Override
        public FMLProxyPacket handle(PacketBuffer data, EntityPlayerMP player) {
            BlockPos pos = data.readBlockPos();
            int op = data.readByte();
            double c = data.readDouble();
            player.getServerWorld().addScheduledTask(() -> {
                if (!player.world.isBlockLoaded(pos) || ShipSpace.distSq(player, pos) > 24 * 24 || !Double.isFinite(c)) return;
                TileEntity te = player.world.getTileEntity(pos);
                if (!(te instanceof CombobulatorTE)) return;
                CombobulatorTE t = (CombobulatorTE) te;
                t.op = Op.values()[Math.floorMod(op, Op.values().length)];
                t.constant = MathHelper.clamp(c, -1e9, 1e9);
                t.sync();
            });
            return null;
        }
    }

    // ================================================================ Clampotron
    /**
     * Clockwork's Clampotron: a rotation-powered tractor clamp. Powered by redstone (or a Thinkable on its back) and turning,
     * it grabs the first ship in front of it (within 32 blocks) and holds the grabbed point at its holding distance (1-32
     * blocks, right-click to change; or a Thinkable on a side) - a spring-damper like the Gravitron's. Needs the ship's
     * Physics Assembler (that block applies the force) and at most clampotronMaxTons.
     */
    public static class Clampotron extends BlockKineticDirectionalBase implements ITileEntityProvider {
        public Clampotron() {
            super(Material.IRON, MapColor.YELLOW_STAINED_HARDENED_CLAY);
            this.setHardness(2.5F);
            this.setSoundType(SoundType.METAL);
        }

        @Override
        public boolean hasShaftTowards(World world, BlockPos pos, IBlockState state, EnumFacing side) { return side == state.getValue(FACING).getOpposite(); }

        @Override
        public EnumFacing.Axis getRotationAxis(IBlockState state) { return state.getValue(FACING).getAxis(); }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World w, int meta) { return new ClampotronTE(); }

        @Override
        @SuppressWarnings("deprecation")
        public boolean isOpaqueCube(IBlockState s) { return false; }

        @Override
        @SuppressWarnings("deprecation")
        public boolean isFullCube(IBlockState s) { return false; }

        @Override
        public boolean onBlockActivated(World w, BlockPos pos, IBlockState s, EntityPlayer pl, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (!pl.getHeldItem(hand).isEmpty()) return false;
            TileEntity te = w.getTileEntity(pos);
            if (!(te instanceof ClampotronTE)) return false;
            if (!w.isRemote) {
                ClampotronTE c = (ClampotronTE) te;
                c.reach = pl.isSneaking() ? (c.reach <= 1 ? 32 : c.reach - 1) : (c.reach >= 32 ? 1 : c.reach + 1);
                c.sync();
                AeroBlocks.say(pl, "create.clockwork.clampotron_reach", c.reach);
            }
            return true;
        }
    }

    public static class ClampotronTE extends TileEntityKinetic implements ThinkInput, ThinkSource {
        int reach = 4;
        final BlockPos[] sources = new BlockPos[2];
        @Nullable
        Hold hold;
        int cooldown;

        @Override
        public int thinkSlot(EnumFacing side) {
            IBlockState s = this.getState();
            if (!(s.getBlock() instanceof Clampotron)) return -1;
            EnumFacing f = s.getValue(FACING);
            return side == f.getOpposite() ? 0 : side.getAxis() != f.getAxis() ? 1 : -1;
        }

        @Override
        public void bindThink(int slot, @Nullable BlockPos source) { this.sources[slot] = source; this.sync(); }

        @Override
        public double thinkValue() { return this.hold != null ? 15 : 0; }

        EnumFacing facing() {
            IBlockState s = this.getState();
            return s.getBlock() instanceof Clampotron ? s.getValue(FACING) : EnumFacing.NORTH;
        }

        @Override
        public void tick() {
            super.tick();
            if (this.world == null || this.world.isRemote) return;
            boolean wanted = this.sources[0] != null ? read(this.world, this.sources[0]) != 0 : this.world.isBlockPowered(this.pos);
            boolean on = wanted && Math.abs(this.getSpeed()) > 0 && !this.overstressed;
            if (!on) { this.release(); return; }
            double d = this.sources[1] != null ? read(this.world, this.sources[1]) : this.reach;
            if (!Double.isFinite(d)) { this.release(); return; }
            d = MathHelper.clamp(d, 1, 32);
            EnumFacing f = this.facing();
            PhysicsObject carrier = AeroContent.ship(this.world, this.pos);
            Vector3d tip = new Vector3d(this.pos.getX() + 0.5 + f.getFrontOffsetX() * (0.5 + d), this.pos.getY() + 0.5 + f.getFrontOffsetY() * (0.5 + d),
                    this.pos.getZ() + 0.5 + f.getFrontOffsetZ() * (0.5 + d));
            if (carrier != null) carrier.getShipTransformationManager().getCurrentTickTransform().transformPosition(tip, TransformType.SUBSPACE_TO_GLOBAL);
            if (this.hold != null) { this.hold.target = tip; return; }
            if (this.cooldown > 0) { this.cooldown--; return; }
            this.cooldown = 5;
            this.grab(f, carrier, tip);
        }

        /** the first ship block along the clamp's line (32 blocks), held at its current spot then pulled to the tip */
        void grab(EnumFacing f, @Nullable PhysicsObject carrier, Vector3d tip) {
            Vector3d o = new Vector3d(this.pos.getX() + 0.5 + f.getFrontOffsetX() * 0.55, this.pos.getY() + 0.5 + f.getFrontOffsetY() * 0.55, this.pos.getZ() + 0.5 + f.getFrontOffsetZ() * 0.55);
            Vector3d dir = new Vector3d(f.getFrontOffsetX(), f.getFrontOffsetY(), f.getFrontOffsetZ());
            if (carrier != null) {
                org.valkyrienskies.mod.common.ships.ship_transform.ShipTransform tr = carrier.getShipTransformationManager().getCurrentTickTransform();
                tr.transformPosition(o, TransformType.SUBSPACE_TO_GLOBAL);
                tr.transformDirection(dir, TransformType.SUBSPACE_TO_GLOBAL);
            }
            Iterable<PhysicsObject> ships = ValkyrienUtils.getPhysosLoadedInWorld(this.world);
            if (ships == null) return;
            PhysicsObject best = null;
            Vector3d bestLocal = null;
            double bestT = 32;
            for (PhysicsObject ship : ships) {
                if (ship == carrier) continue;
                org.valkyrienskies.mod.common.ships.ship_transform.ShipTransform tr = ship.getShipTransformationManager().getCurrentTickTransform();
                Vector3d so = new Vector3d(o), sd = new Vector3d(dir);
                tr.transformPosition(so, TransformType.GLOBAL_TO_SUBSPACE);
                tr.transformDirection(sd, TransformType.GLOBAL_TO_SUBSPACE);
                for (double t = 0; t < bestT; t += 0.25) {
                    BlockPos b = new BlockPos(so.x + sd.x * t, so.y + sd.y * t, so.z + sd.z * t);
                    if (!this.world.isAirBlock(b) && AeroContent.ship(this.world, b) == ship) {
                        bestT = t; best = ship; bestLocal = new Vector3d(so.x + sd.x * t, so.y + sd.y * t, so.z + sd.z * t);
                        break;
                    }
                }
            }
            if (best == null) return;
            double mass = best.getInertiaData() == null ? 0 : best.getInertiaData().getGameTickMass();
            if (mass > CwParity.Cfg.clampotronMaxTons * 1000) return;
            this.hold = new Hold(best.getUuid(), bestLocal, tip);
            List<AeroForces.Source> l = AeroForces.EXTRA.computeIfAbsent(best.getUuid(), k -> new CopyOnWriteArrayList<>());
            l.add(this.hold);
            this.world.playSound(null, this.pos, SoundEvents.BLOCK_PISTON_EXTEND, SoundCategory.BLOCKS, 0.7F, 1.6F);
            this.sync();
        }

        void release() {
            if (this.hold == null) return;
            List<AeroForces.Source> l = AeroForces.EXTRA.get(this.hold.ship);
            if (l != null) l.remove(this.hold);
            this.hold = null;
            this.world.playSound(null, this.pos, SoundEvents.BLOCK_PISTON_CONTRACT, SoundCategory.BLOCKS, 0.7F, 1.6F);
            this.sync();
        }

        @Override
        public void invalidate() {
            super.invalidate();
            if (this.world != null && !this.world.isRemote && this.hold != null) {
                List<AeroForces.Source> l = AeroForces.EXTRA.get(this.hold.ship);
                if (l != null) l.remove(this.hold);
                this.hold = null;
            }
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound t) {
            super.writeToNBT(t);
            t.setInteger("Reach", this.reach);
            for (int i = 0; i < 2; i++) if (this.sources[i] != null) t.setLong("Src" + i, this.sources[i].toLong());
            return t;
        }

        @Override
        public void readFromNBT(NBTTagCompound t) {
            super.readFromNBT(t);
            this.reach = t.hasKey("Reach") ? t.getInteger("Reach") : 4;
            for (int i = 0; i < 2; i++) this.sources[i] = t.hasKey("Src" + i) ? BlockPos.fromLong(t.getLong("Src" + i)) : null;
        }

        @Override
        public void writePacket(TrackedByteBuf buf) throws java.io.IOException {
            super.writePacket(buf);
            buf.writeBoolean(this.hold != null);
            buf.writeByte(this.reach);
        }

        @Override
        public void readPacket(ByteBuf buf) throws java.io.IOException {
            super.readPacket(buf);
            this.clientHolding = buf.readBoolean();
            this.reach = buf.readByte();
        }

        public boolean clientHolding;
    }

    /** the clamp's spring-damper (physics thread), Gravitron-style: pulls the grabbed point to the tip, levels a little */
    static final class Hold implements AeroForces.Source {
        final UUID ship;
        final Vector3d local;
        volatile Vector3d target;

        Hold(UUID ship, Vector3d local, Vector3d target) { this.ship = ship; this.local = local; this.target = target; }

        @Override
        public void physics(AeroForces.Phys p) {
            Vector3d t = this.target;
            if (t == null) return;
            double m = p.mass();
            Vector3d acc = new Vector3d(t).sub(p.worldPos(this.local)).mul(6).sub(p.velocityAt(this.local).mul(4));
            if (acc.length() > 30) acc.normalize(30);
            acc.y += 9.81;
            p.push(this.local, acc.mul(m));
            p.level(0.3);
        }
    }

    // ================================================================ events
    public static final class Events {
        private Events() { }

        /** lubricant: take the block's own friction back out (slide like ice, 0.98) */
        @SubscribeEvent
        public static void living(LivingEvent.LivingUpdateEvent e) {
            EntityLivingBase en = e.getEntityLiving();
            if (!en.onGround) return;
            BlockPos below = new BlockPos(en.posX, en.getEntityBoundingBox().minY - 0.5, en.posZ);
            if (!Coats.coated(en.world, below)) return;
            float slip = en.world.getBlockState(below).getBlock().getSlipperiness(en.world.getBlockState(below), en.world, below, en);
            if (slip >= 0.98F) return;
            double k = 0.98 / slip;
            en.motionX = MathHelper.clamp(en.motionX * k, -1.2, 1.2);
            en.motionZ = MathHelper.clamp(en.motionZ * k, -1.2, 1.2);
        }

        /** lubricant: left-click a coated block with lubricant to scrape the coat off */
        @SubscribeEvent
        public static void leftClick(PlayerInteractEvent.LeftClickBlock e) {
            if (e.getWorld().isRemote || e.getItemStack().getItem() != LUBRICANT) return;
            if (Coats.get(e.getWorld()).removeAt(e.getWorld(), e.getPos())) {
                AeroBlocks.say(e.getEntityPlayer(), "create.clockwork.lubricant_removed");
                e.setCanceled(true);
            }
        }

        @SubscribeEvent
        public static void login(PlayerEvent.PlayerLoggedInEvent e) {
            if (e.player instanceof EntityPlayerMP) Coats.sync(e.player.world, (EntityPlayerMP) e.player);
        }

        @SubscribeEvent
        public static void changedDim(PlayerEvent.PlayerChangedDimensionEvent e) {
            if (e.player instanceof EntityPlayerMP) Coats.sync(e.player.world, (EntityPlayerMP) e.player);
        }
    }

}
