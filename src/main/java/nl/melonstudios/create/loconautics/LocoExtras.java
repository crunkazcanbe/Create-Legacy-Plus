package nl.melonstudios.create.loconautics;

import net.minecraft.block.Block;
import net.minecraft.block.BlockButton;
import net.minecraft.block.BlockLever;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.*;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.*;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.*;
import nl.melonstudios.create.block.actor.BlockMechanicalPump;
import nl.melonstudios.create.block.deco.BlockCopycat;
import nl.melonstudios.create.block.fluid.BlockEncasedFluidPipe;
import nl.melonstudios.create.block.fluid.BlockFluidValve;
import nl.melonstudios.create.block.fluid.BlockGlassFluidPipe;
import nl.melonstudios.create.block.fluid.BlockSmartFluidPipe;
import nl.melonstudios.create.init.BlockInit;
import nl.melonstudios.create.init.ItemInit;
import nl.melonstudios.create.tileentity.TileEntityGearshift;
import nl.melonstudios.create.tileentity.TileEntityKinetic;
import nl.melonstudios.create.tileentity.TileEntityKineticGeneratorBase;
import nl.melonstudios.create.tileentity.actor.TileEntityMechanicalPump;
import nl.melonstudios.create.util.interfaces.IGoggleInfo;

import javax.annotation.Nullable;
import java.util.*;

/**
 * The rest of Loconautics (MIT, Lycoris) for 1.12: bolted encased shaft / cogwheel / large cogwheel / fluid pipe
 * (17 casings each), the industrial fluid set, headlights (4 sizes x 16 lenses), small combustion engines (16) +
 * cerisene, hoses (connector / nozzle / winch), gauge panel parts, transmission, turntable bearing + plate, copycat
 * headstock, the ball, and the crafting parts. Art / lang: tools/gen_loconautics4.py (ours).
 */
public final class LocoExtras {
    private LocoExtras() { }

    static final List<Block> BLOCKS = new ArrayList<>();
    static final List<Item> ITEMS = new ArrayList<>();
    static final List<String> CASINGS = new ArrayList<>();
    static {
        for (EnumDyeColor c : EnumDyeColor.values()) CASINGS.add(c.getName());
        CASINGS.add("industrial");
    }

    // ---- crafting parts
    public static final Item TRAIN_WHEEL = item("train_wheel"), BOILER_TUBES = item("boiler_tubes"), INDUSTRIAL_IRON_ROD = item("industrial_iron_rod"),
            VALVE_GEAR = item("valve_gear"), LOCOMOTIVE_VALVE = item("locomotive_valve"), TANK_INSERT = item("tank_insert"), POWER_COUPLING = item("power_coupling"),
            CRANKSHAFT = item("crankshaft"), PISTON_ASSEMBLY = item("piston_assembly"), COMPRESSION_CHAMBER = item("compression_chamber"),
            FUEL_INJECTOR = item("fuel_injector"), STEEL_CABLE = item("steel_cable"), RAW_CERISENE = item("raw_cerisene");
    public static final Item HOSE = new HoseItem();

    // ---- cerisene (fuel fluid)
    public static final Fluid CERISENE = cerisene();
    public static final Block CERISENE_FLUID = named(new BlockFluidClassic(CERISENE, Material.WATER) {{ this.setQuantaPerBlock(6); }}, "cerisene_fluid", null, false);
    public static final Block CERISENE_BLOCK = named(new Block(Material.ROCK, MapColor.PINK) {{ this.setSoundType(SoundType.GLASS); this.setHardness(1.5F); this.setLightLevel(0.4F); }}, "cerisene_block", ItemInit.TAB_CREATE, true);

    // ---- boilerworks
    public static final Map<String, Boilers.Body[]> BODIES = new LinkedHashMap<>();
    public static final Map<String, Boilers.Firebox[]> FIREBOXES = new LinkedHashMap<>();
    public static final Block STEAM_TAKEOFF = named(new Boilers.TakeoffBlock(), "steam_takeoff", ItemInit.TAB_CREATE, true);
    public static final Block SAFETY_VALVE = named(new Boilers.ValveBlock(), "smart_safety_valve", ItemInit.TAB_CREATE, true);
    public static final Block FIREBOX_STOCKER = named(new Boilers.StockerBlock(), "firebox_stocker", ItemInit.TAB_CREATE, true);
    public static final Block BARREL_PIPE_CONNECTOR = named(new Boilers.SocketBlock("industrial", true), "barrel_pipe_connector", ItemInit.TAB_CREATE, true);
    public static final Block[] NOZZLE_SOCKETS = new Block[17];

    // ---- bolted encased kinetics / pipes (16 dyes + industrial)
    public static final Map<String, Block> BOLTED_SHAFTS = new LinkedHashMap<>(), BOLTED_COGS = new LinkedHashMap<>(), BOLTED_LARGE_COGS = new LinkedHashMap<>(), BOLTED_PIPES = new LinkedHashMap<>();

    // ---- industrial fluid set
    public static final Block INDUSTRIAL_PIPE = named(new BlockFluidPipe() { }, "industrial_pipe", ItemInit.TAB_CREATE, true);
    public static final Block INDUSTRIAL_GLASS_PIPE = named(new BlockGlassFluidPipe() { }, "industrial_glass_pipe", ItemInit.TAB_CREATE, true);
    public static final Block INDUSTRIAL_SMART_PIPE = named(new BlockSmartFluidPipe() { }, "industrial_smart_pipe", ItemInit.TAB_CREATE, true);
    public static final Block INDUSTRIAL_VALVE = named(new BlockFluidValve() { }, "industrial_valve", ItemInit.TAB_CREATE, true);
    public static final Block INDUSTRIAL_FLUID_TANK = named(new BlockFluidTank() { }, "industrial_fluid_tank", ItemInit.TAB_CREATE, true);
    public static final Block INDUSTRIAL_PUMP = named(new IndustrialPump(), "industrial_pump", ItemInit.TAB_CREATE, true);

    // ---- headlights, engines, hoses, panel parts, drivetrain, deco
    public static final String[] LIGHT_SIZES = {"small", "medium", "big", "double"};
    public static final Map<String, Block[]> HEADLIGHTS = new LinkedHashMap<>();
    public static final Block[] ENGINES = new Block[16];
    public static final Block HOSE_CONNECTOR = named(new HoseEnd(0), "hose_connector", ItemInit.TAB_CREATE, true);
    public static final Block HOSE_NOZZLE = named(new HoseEnd(1), "hose_nozzle", ItemInit.TAB_CREATE, true);
    public static final Block HOSE_WINCH = named(new HoseEnd(2), "hose_winch", ItemInit.TAB_CREATE, true);
    public static final Block GAUGE_BUTTON = part(named(new GaugeButton(), "gauge_button", ItemInit.TAB_CREATE, false));
    public static final Block GAUGE_LEVER = part(named(new GaugeLever(true), "gauge_lever", ItemInit.TAB_CREATE, false));
    public static final Block GAUGE_SWITCH = part(named(new GaugeLever(false), "gauge_switch", ItemInit.TAB_CREATE, false));
    public static final Block TRANSMISSION = named(new Transmission(), "transmission", ItemInit.TAB_CREATE, true);
    public static final Block TURNTABLE_BEARING = named(new TurntableBearing(), "turntable_bearing", ItemInit.TAB_CREATE, true);
    public static final Block TURNTABLE_PLATE = named(new Block(Material.IRON, MapColor.IRON) {
        { this.setSoundType(SoundType.METAL); this.setHardness(2.0F); }
        @Override @SuppressWarnings("deprecation") public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return new AxisAlignedBB(0, 0, 0, 1, 0.75, 1); }
        @Override public boolean isOpaqueCube(IBlockState s) { return false; }
        @Override public boolean isFullCube(IBlockState s) { return false; }
    }, "turntable_plate", ItemInit.TAB_CREATE, true);
    public static final Block COPYCAT_HEADSTOCK = named(new Headstock(), null, ItemInit.TAB_CREATE_DECORATIONS, true);
    public static final Block BALL = named(new BallBlock(), "ball", ItemInit.TAB_CREATE, true);
    public static final Block GONDOLA_SWIVEL = named(new GondolaSwivel.SwivelBlock(), "gondola_swivel", ItemInit.TAB_CREATE, true);
    /** render-only parts for the TESRs (wheels, rods, firebox coal / flames / doors) */
    public static final Block STEAM_PART = named(new BoilerBogey.PartBlock(), "loco_steam_part", null, false);

    static {
        for (String st : Boilers.STYLES) {
            List<String> cols = Boilers.colors();
            Boilers.Body[] b = new Boilers.Body[cols.size()]; Boilers.Firebox[] f = new Boilers.Firebox[cols.size()];
            for (int i = 0; i < cols.size(); i++) {
                String c = cols.get(i);
                b[i] = named(new Boilers.Body(st, c), c + "_" + st + "_boiler_body", ItemInit.TAB_CREATE, true);
                f[i] = named(new Boilers.Firebox(st, c), c + "_" + st + "_firebox", ItemInit.TAB_CREATE, true);
            }
            BODIES.put(st, b); FIREBOXES.put(st, f);
        }
        for (int i = 0; i < 17; i++) {
            String c = CASINGS.get(i);
            NOZZLE_SOCKETS[i] = named(new Boilers.SocketBlock(c, false), c + "_nozzle_socket", ItemInit.TAB_CREATE, true);
        }
        for (String c : CASINGS) {
            BOLTED_SHAFTS.put(c, named(new BoltedShaft(c), null, ItemInit.TAB_CREATE, true));
            BOLTED_COGS.put(c, named(new BoltedCog(c, false), null, ItemInit.TAB_CREATE, true));
            BOLTED_LARGE_COGS.put(c, named(new BoltedCog(c, true), null, ItemInit.TAB_CREATE, true));
            BOLTED_PIPES.put(c, named(new BoltedPipe(c), c + "_bolted_encased_fluid_pipe", ItemInit.TAB_CREATE, true));
        }
        for (String sz : LIGHT_SIZES) {
            Block[] a = new Block[16];
            for (EnumDyeColor c : EnumDyeColor.values()) a[c.getMetadata()] = named(new Headlight(sz, c), c.getName() + "_" + sz + "_headlight", ItemInit.TAB_CREATE, true);
            HEADLIGHTS.put(sz, a);
        }
        for (EnumDyeColor c : EnumDyeColor.values()) ENGINES[c.getMetadata()] = named(new SmallEngine(c), c.getName() + "_small_combustion_engine", ItemInit.TAB_CREATE, true);
        ITEMS.add(HOSE);
        ITEMS.add(new BogeyItem());
        BogeyPieces.register(ITEMS);
    }

    private static Fluid cerisene() {
        Fluid f = FluidRegistry.getFluid("cerisene");
        if (f == null) {
            f = new Fluid("cerisene", new ResourceLocation("create:fluid/cerisene_still"), new ResourceLocation("create:fluid/cerisene_flowing"))
                    .setUnlocalizedName("create.cerisene").setLuminosity(8).setDensity(800).setViscosity(1500);
            FluidRegistry.registerFluid(f);
        }
        FluidRegistry.addBucketForFluid(f);
        return f;
    }

    private static Block part(Block b) { ITEMS.add(new Panels.PartItem(b)); return b; }

    static Item item(String name) {
        Item i = new Item().setRegistryName("create", name).setUnlocalizedName("create." + name).setCreativeTab(ItemInit.TAB_CREATE);
        ITEMS.add(i);
        return i;
    }

    /** name null = the block named itself already (bolted encased kinetics) */
    static <T extends Block> T named(T b, @Nullable String name, @Nullable net.minecraft.creativetab.CreativeTabs tab, boolean withItem) {
        if (name != null) { b.setRegistryName("create", name); b.setUnlocalizedName("create." + name); }
        b.setCreativeTab(tab);
        BLOCKS.add(b);
        if (withItem) ITEMS.add(new ItemBlock(b).setRegistryName(b.getRegistryName()));
        return b;
    }

    /** "any colour / any metal" ores for the dye, material and style recipes */
    public static void registerOres() {
        for (String st : Boilers.STYLES) {
            String S = Character.toUpperCase(st.charAt(0)) + st.substring(1);
            for (Block b : BODIES.get(st)) net.minecraftforge.oredict.OreDictionary.registerOre("createBoilerBody" + S, b);
            for (Block b : FIREBOXES.get(st)) net.minecraftforge.oredict.OreDictionary.registerOre("createFirebox" + S, b);
        }
        for (Block b : NOZZLE_SOCKETS) net.minecraftforge.oredict.OreDictionary.registerOre("createNozzleSocket", b);
        for (String sz : LIGHT_SIZES) for (Block b : HEADLIGHTS.get(sz))
            net.minecraftforge.oredict.OreDictionary.registerOre("createHeadlight" + Character.toUpperCase(sz.charAt(0)) + sz.substring(1), b);
        net.minecraftforge.oredict.OreDictionary.registerOre("rodIndustrialIron", INDUSTRIAL_IRON_ROD);
    }

    public static void registerTiles() {
        te(Boilers.FireboxTE.class, "loco_firebox"); te(Boilers.Takeoff.class, "loco_steam_takeoff"); te(Boilers.Valve.class, "loco_safety_valve");
        te(Boilers.Stocker.class, "loco_firebox_stocker"); te(Boilers.Socket.class, "loco_nozzle_socket"); te(IndustrialPumpTE.class, "loco_industrial_pump");
        te(LightTE.class, "loco_headlight"); te(EngineTE.class, "loco_combustion_engine"); te(HoseTE.class, "loco_hose"); te(TransmissionTE.class, "loco_transmission");
        te(BearingTE.class, "loco_turntable_bearing"); te(Panels.PartTE.class, "loco_panel_part"); te(GondolaSwivel.SwivelTE.class, "gondola_swivel");
        net.minecraftforge.fml.common.registry.EntityRegistry.registerModEntity(new ResourceLocation("create", "gondola"), GondolaSwivel.Gondola.class, "create.contraption", 241, "create", 256, 1, false);
        net.minecraftforge.fml.common.registry.EntityRegistry.registerModEntity(new ResourceLocation("create", "loco_ball"), BallEntity.class, "create.loco_ball", 240, "create", 64, 2, true);
    }

    private static void te(Class<? extends TileEntity> c, String n) { net.minecraftforge.fml.common.registry.GameRegistry.registerTileEntity(c, new ResourceLocation("create", n)); }

    // ------------------------------------------------------------------ bolted encased
    @Nullable
    static String casingColor(ItemStack held) {
        if (held.isEmpty() || !(held.getItem() instanceof ItemBlock)) return null;
        Block b = ((ItemBlock) held.getItem()).getBlock();
        if (b == LocoInit.BOLTED_CASING) return EnumDyeColor.byMetadata(held.getMetadata()).getName();
        if (b == LocoInit.INDUSTRIAL_BOLTED_CASING) return "industrial";
        return null;
    }

    @Nullable
    public static Block boltedPipeFor(ItemStack held) { String c = casingColor(held); return c == null ? null : BOLTED_PIPES.get(c); }

    /** BlockEncasedShaft#tryEncase hook: a shaft / cogwheel clicked with a bolted casing */
    @Nullable
    public static IBlockState boltedEncased(World w, BlockPos pos, IBlockState s, ItemStack held) {
        String c = casingColor(held);
        if (c == null) return null;
        if (s.getBlock() == BlockInit.SHAFT) return BOLTED_SHAFTS.get(c).getDefaultState().withProperty(com.melonstudios.melonlib.misc.BlockStateProperties.AXIS, s.getValue(com.melonstudios.melonlib.misc.BlockStateProperties.AXIS));
        if (s.getBlock() instanceof BlockCogwheel && !(s.getBlock() instanceof nl.melonstudios.create.bitsnbobs.IFlangedCog)) {
            IBlockState e = BlockEncasedCogwheel.getEncasedState(w, pos, s, false);
            Block to = (((BlockCogwheel) s.getBlock()).isLarge ? BOLTED_LARGE_COGS : BOLTED_COGS).get(c);
            IBlockState out = to.getDefaultState();
            for (IProperty<?> p : e.getPropertyKeys()) out = copy(out, e, p);
            return out;
        }
        return null;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static IBlockState copy(IBlockState to, IBlockState from, IProperty p) {
        return to.getPropertyKeys().contains(p) ? to.withProperty(p, from.getValue(p)) : to;
    }

    static ItemStack casingStack(String c) {
        return c.equals("industrial") ? new ItemStack(LocoInit.INDUSTRIAL_BOLTED_CASING) : new ItemStack(LocoInit.BOLTED_CASING, 1, EnumDyeColor.valueOf(c.toUpperCase(Locale.ROOT)).getMetadata());
    }

    public static class BoltedShaft extends BlockEncasedShaft implements Boilers.Painted {
        final String color;
        BoltedShaft(String c) { super(false, c + "_bolted_encased_shaft"); this.color = c; this.setSoundType(SoundType.METAL); }
        @Override public String color() { return this.color; }
        @Override public ItemStack getPickBlock(IBlockState s, net.minecraft.util.math.RayTraceResult t, World w, BlockPos p, EntityPlayer pl) {
            return t != null && t.sideHit != null && t.sideHit.getAxis() == s.getValue(AXIS) ? new ItemStack(BlockInit.SHAFT) : casingStack(this.color);
        }
    }

    public static class BoltedCog extends BlockEncasedCogwheel implements Boilers.Painted {
        final String color;
        BoltedCog(String c, boolean large) { super(false, large, c + "_bolted_encased_" + (large ? "large_" : "") + "cogwheel"); this.color = c; this.setSoundType(SoundType.METAL); }
        @Override public String color() { return this.color; }
    }

    public static class BoltedPipe extends BlockEncasedFluidPipe implements Boilers.Painted {
        final String color;
        BoltedPipe(String c) { this.color = c; }
        @Override public String color() { return this.color; }
    }

    // ------------------------------------------------------------------ industrial pump: Create's pump, needs > 32 rpm
    public static class IndustrialPump extends BlockMechanicalPump {
        IndustrialPump() { super(Material.IRON, MapColor.IRON); this.setSoundType(SoundType.METAL); this.setHardness(2.5F); }
        @Override public TileEntity createNewTileEntity(World w, int meta) { return new IndustrialPumpTE(); }
        @Override public void addInformation(ItemStack s, @Nullable World w, List<String> tip, ITooltipFlag f) { tip.add(TextFormatting.GRAY + "Pumps only above 32 rpm"); }
    }

    public static class IndustrialPumpTE extends TileEntityMechanicalPump {
        @Override protected float minSpeed() { return 32.01f; }
    }

    // ------------------------------------------------------------------ headlights
    public static class Headlight extends Block implements ITileEntityProvider, Boilers.Painted, Panels.Target {
        @Override public void panelSignal(World w, BlockPos pos, int power) {
            IBlockState s = w.getBlockState(pos);
            if (s.getValue(LIT) != power > 0) w.setBlockState(pos, s.withProperty(LIT, power > 0), 3);
        }
        public static final PropertyDirection FACING = PropertyDirection.create("facing");
        public static final PropertyBool LIT = PropertyBool.create("lit");
        public final String size; public final EnumDyeColor lens;

        Headlight(String size, EnumDyeColor lens) {
            super(Material.IRON, MapColor.IRON);
            this.size = size; this.lens = lens;
            this.setSoundType(SoundType.METAL); this.setHardness(1.5F);
            this.setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH).withProperty(LIT, false));
        }

        @Override public String color() { return this.lens.getName(); }
        @Override protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING, LIT); }
        @Override public int getMetaFromState(IBlockState s) { return s.getValue(FACING).getIndex() | (s.getValue(LIT) ? 8 : 0); }
        @Override @SuppressWarnings("deprecation") public IBlockState getStateFromMeta(int m) { return this.getDefaultState().withProperty(FACING, EnumFacing.getFront(m & 7)).withProperty(LIT, (m & 8) != 0); }
        @Override public IBlockState getStateForPlacement(World w, BlockPos pos, EnumFacing face, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(FACING, face).withProperty(LIT, w.isBlockPowered(pos));
        }
        @Override public int getLightValue(IBlockState s, IBlockAccess w, BlockPos p) { return s.getBlock() == this && s.getValue(LIT) ? 15 : 0; }
        @Override public TileEntity createNewTileEntity(World w, int meta) { return new LightTE(); }
        @Override public boolean isOpaqueCube(IBlockState s) { return false; }
        @Override public boolean isFullCube(IBlockState s) { return false; }
        @Override public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return BlockFaceShape.UNDEFINED; }
        @SideOnly(Side.CLIENT) @Override public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

        @Override @SuppressWarnings("deprecation")
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) {
            double r = this.size.equals("small") ? 0.25 : this.size.equals("medium") ? 0.3125 : 0.4375, d = this.size.equals("small") ? 0.375 : 0.5;
            EnumFacing f = s.getValue(FACING);
            double[] min = {0.5 - r, 0.5 - r, 0.5 - r}, max = {0.5 + r, 0.5 + r, 0.5 + r};
            if (this.size.equals("double")) { min = new double[]{0.0625, 0.25, 0.0625}; max = new double[]{0.9375, 0.75, 0.9375}; }
            int a = f.getAxis().ordinal();
            if (f.getAxisDirection() == EnumFacing.AxisDirection.POSITIVE) { min[a] = 0; max[a] = d; } else { min[a] = 1 - d; max[a] = 1; }
            return new AxisAlignedBB(min[0], min[1], min[2], max[0], max[1], max[2]);
        }

        @Override
        public boolean onBlockActivated(World w, BlockPos pos, IBlockState s, EntityPlayer p, EnumHand hand, EnumFacing f, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND || !p.getHeldItem(hand).isEmpty()) return false;
            if (!w.isRemote) {
                w.setBlockState(pos, s.cycleProperty(LIT), 3);
                w.playSound(null, pos, SoundEvents.BLOCK_LEVER_CLICK, SoundCategory.BLOCKS, 0.4f, s.getValue(LIT) ? 0.5f : 0.7f);
            }
            return true;
        }

        @Override
        public void neighborChanged(IBlockState s, World w, BlockPos pos, Block b, BlockPos from) {
            boolean pw = w.isBlockPowered(pos);
            TileEntity te = w.getTileEntity(pos);
            if (te instanceof LightTE && pw != ((LightTE) te).powered) {
                ((LightTE) te).powered = pw;
                if (s.getValue(LIT) != pw) w.setBlockState(pos, s.withProperty(LIT, pw), 3);
            }
        }

        @Override
        public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) {
            tip.add(TextFormatting.GRAY + "Lights the way: redstone or empty hand switches it");
            tip.add(TextFormatting.DARK_GRAY + "Throws a " + this.lens.getName().replace('_', ' ') + " beam");
        }
    }

    public static class LightTE extends TileEntity {
        boolean powered;
        @SideOnly(Side.CLIENT) @Override public AxisAlignedBB getRenderBoundingBox() { return INFINITE_EXTENT_AABB; }
        @Override public NBTTagCompound writeToNBT(NBTTagCompound t) { super.writeToNBT(t); t.setBoolean("Pw", this.powered); return t; }
        @Override public void readFromNBT(NBTTagCompound t) { super.readFromNBT(t); this.powered = t.getBoolean("Pw"); }
        @Override public boolean shouldRefresh(World w, BlockPos p, IBlockState o, IBlockState n) { return o.getBlock() != n.getBlock(); }
    }

    // ------------------------------------------------------------------ small combustion engine
    public static class SmallEngine extends BlockKineticDirectionalBase implements ITileEntityProvider, Boilers.Painted, Panels.Target {
        @Override public void panelSignal(World w, BlockPos pos, int power) { TileEntity te = w.getTileEntity(pos); if (te instanceof EngineTE) { ((EngineTE) te).panel = power; te.markDirty(); } }
        final EnumDyeColor color;
        SmallEngine(EnumDyeColor c) { super(Material.IRON, MapColor.IRON); this.color = c; this.setSoundType(SoundType.METAL); this.setHardness(3.0F); }
        @Override public String color() { return this.color.getName(); }
        @Override public boolean hasShaftTowards(World w, BlockPos pos, IBlockState s, EnumFacing side) { return side == s.getValue(FACING); }
        @Override public EnumFacing.Axis getRotationAxis(IBlockState s) { return s.getValue(FACING).getAxis(); }
        @Override public TileEntity createNewTileEntity(World w, int meta) { return new EngineTE(); }
        @Override public boolean isOpaqueCube(IBlockState s) { return false; }
        @Override public boolean isFullCube(IBlockState s) { return false; }

        @Override
        public boolean onBlockActivated(World w, BlockPos pos, IBlockState s, EntityPlayer p, EnumHand hand, EnumFacing f, float hx, float hy, float hz) {
            TileEntity te = w.getTileEntity(pos);
            return te instanceof EngineTE && !p.getHeldItem(hand).isEmpty() && FluidUtil.interactWithFluidHandler(p, hand, ((EngineTE) te).tank);
        }

        @Override
        public List<String> getGoggleInfo(World w, BlockPos pos, IBlockState s) {
            List<String> l = new ArrayList<>(super.getGoggleInfo(w, pos, s));
            TileEntity te = w.getTileEntity(pos);
            if (te instanceof EngineTE) {
                FluidStack fs = ((EngineTE) te).tank.getFluid();
                l.add(TextFormatting.GOLD + "Small Combustion Engine");
                l.add(TextFormatting.GRAY + " Fuel " + TextFormatting.WHITE + (fs == null ? "none" : fs.getLocalizedName() + " " + fs.amount + " mB"));
            }
            return l;
        }

        @Override
        public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) {
            tip.add(TextFormatting.GRAY + "Burns cerisene (or any fuel fluid) into rotation: 64 rpm, 128 su/rpm");
            tip.add(TextFormatting.DARK_GRAY + "Redstone stops it. Fill by pipe or bucket");
        }
    }

    static boolean isFuel(@Nullable FluidStack fs) {
        if (fs == null) return false;
        String n = fs.getFluid().getName();
        return fs.getFluid() == CERISENE || n.contains("diesel") || n.contains("gasoline") || n.contains("fuel") || n.contains("ethanol") || n.equals("oil") || n.contains("kerosene");
    }

    public static class EngineTE extends TileEntityKineticGeneratorBase {
        final FluidTank tank = new FluidTank(4000) {
            @Override public boolean canFillFluidType(FluidStack f) { return isFuel(f); }
            @Override protected void onContentsChanged() { EngineTE.this.markDirty(); }
        };
        boolean running; int burn;
        /** bound panel part: -1 none (redstone stops it), else runs while the part is on */
        int panel = -1;

        @Override
        public float getGeneratedSpeed() {
            IBlockState s = this.world == null ? null : this.world.getBlockState(this.pos);
            if (!this.running || s == null || !(s.getBlock() instanceof SmallEngine)) return 0;
            return convertToDirection(64, s.getValue(BlockKineticDirectionalBase.FACING));
        }

        @Override public float calculateCapacity() { return this.lastCapacityProvided = this.running ? 128 : 0; }

        @Override
        public void tick() {
            super.tick();
            if (this.world.isRemote) {
                if (this.getSpeed() != 0 && this.world.rand.nextInt(3) == 0)
                    this.world.spawnParticle(EnumParticleTypes.SMOKE_NORMAL, this.pos.getX() + 0.5, this.pos.getY() + 1, this.pos.getZ() + 0.5, 0, 0.05, 0);
                return;
            }
            boolean want = this.panel < 0 ? !this.world.isBlockPowered(this.pos) : this.panel > 0;
            if (want && --this.burn <= 0) {
                FluidStack d = this.tank.drainInternal(5, true);   // 5 mB = 20 ticks of running
                this.burn = d != null && d.amount > 0 ? 20 : 0;
            }
            boolean run = want && this.burn > 0;
            if (run != this.running) { this.running = run; this.updateGeneratedRotation(); }
            if (run && this.world.getTotalWorldTime() % 16 == 0) this.world.playSound(null, this.pos, SoundEvents.ENTITY_MINECART_RIDING, SoundCategory.BLOCKS, 0.15f, 0.6f);
        }

        @Override public boolean hasCapability(Capability<?> c, @Nullable EnumFacing f) { return c == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY || super.hasCapability(c, f); }
        @Nullable @Override public <T> T getCapability(Capability<T> c, @Nullable EnumFacing f) { return c == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY ? CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY.cast(this.tank) : super.getCapability(c, f); }
        @Override public NBTTagCompound writeToNBT(NBTTagCompound t) { super.writeToNBT(t); this.tank.writeToNBT(t); t.setBoolean("Run", this.running); t.setInteger("Burn", this.burn); return t; }
        @Override public void readFromNBT(NBTTagCompound t) { super.readFromNBT(t); this.tank.readFromNBT(t); this.running = t.getBoolean("Run"); this.burn = t.getInteger("Burn"); }
    }

    // ------------------------------------------------------------------ hoses
    /** kind 0 = hose connector (source end), 1 = hose nozzle (delivery end), 2 = hose winch (source end, pumps with rotation) */
    public static class HoseEnd extends Boilers.Attached implements IGoggleInfo {
        final int kind;
        HoseEnd(int kind) { super(kind == 2 ? 1.0 : 0.5, kind == 2 ? 1.0 : 0.5); this.kind = kind; }
        @Override public TileEntity createNewTileEntity(World w, int meta) { return new HoseTE(); }

        @Override
        public void breakBlock(World w, BlockPos pos, IBlockState s) {
            TileEntity te = w.getTileEntity(pos);
            if (te instanceof HoseTE && ((HoseTE) te).link != null && !w.isRemote) {
                TileEntity o = w.getTileEntity(((HoseTE) te).link);
                if (o instanceof HoseTE) { ((HoseTE) o).link = null; ((HoseTE) o).sync(); }
                if (((HoseTE) te).owner) net.minecraft.inventory.InventoryHelper.spawnItemStack(w, pos.getX(), pos.getY(), pos.getZ(), new ItemStack(HOSE));
            }
            super.breakBlock(w, pos, s);
        }

        @Override
        public List<String> getGoggleInfo(World w, BlockPos pos, IBlockState s) {
            TileEntity te = w.getTileEntity(pos);
            if (!(te instanceof HoseTE)) return Collections.emptyList();
            HoseTE h = (HoseTE) te;
            return Arrays.asList(TextFormatting.GOLD + (this.kind == 0 ? "Hose Connector" : this.kind == 1 ? "Hose Nozzle" : "Hose Winch"),
                    TextFormatting.GRAY + (h.link == null ? " No hose - use a Hose on two ends" : " Hosed to " + h.link.getX() + " " + h.link.getY() + " " + h.link.getZ()),
                    TextFormatting.GRAY + " Moved " + TextFormatting.WHITE + h.lastMoved + " mB/s");
        }

        @Override
        public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) {
            tip.add(TextFormatting.GRAY + (this.kind == 1 ? "Hose end that fills the tank / socket it sits on" : this.kind == 2 ? "Hose end on a shaft: pumps 4 mB per rpm per second out of the tank behind it" : "Hose end that draws from the tank it sits on"));
            tip.add(TextFormatting.DARK_GRAY + "Link two ends with a Hose (max 24 blocks). Refuel tenders, fill boilers");
        }
    }

    /** client: loaded hose ends (drawn in world space after the world, so a hose can hang between two moving cars) */
    public static final Set<HoseTE> CLIENT_HOSES = Collections.newSetFromMap(new WeakHashMap<>());

    public static class HoseTE extends TileEntity implements ITickable {
        @Nullable BlockPos link; boolean owner; int lastMoved, moved;

        int kind() { Block b = this.getBlockType(); return b instanceof HoseEnd ? ((HoseEnd) b).kind : 0; }
        EnumFacing facing() { return this.world.getBlockState(this.pos).getValue(Boilers.Attached.FACING); }

        @Nullable
        IFluidHandler behind() {
            EnumFacing f = this.facing();
            TileEntity te = this.world.getTileEntity(this.pos.offset(f.getOpposite()));
            return te == null ? null : te.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, f);
        }

        void sync() { this.markDirty(); IBlockState s = this.world.getBlockState(this.pos); this.world.notifyBlockUpdate(this.pos, s, s, 3); }

        @Override
        public void update() {
            if (this.world.isRemote || this.link == null || this.kind() == 1) return;
            if (this.world.getTotalWorldTime() % 20 == 0) { this.lastMoved = this.moved; this.moved = 0; }
            TileEntity o = this.world.getTileEntity(this.link);
            if (!(o instanceof HoseTE)) { this.link = null; this.sync(); return; }
            HoseTE other = (HoseTE) o;
            // ends on two physics cars: a hose pulled past its length tears off (and drops)
            if (this.world.getTotalWorldTime() % 10 == 0 && LocoPhysInit.worldPos(this.world, this.pos, false).squareDistanceTo(LocoPhysInit.worldPos(this.world, this.link, false)) > 32 * 32) {
                this.world.playSound(null, this.pos, SoundEvents.ENTITY_LEASHKNOT_BREAK, SoundCategory.BLOCKS, 1, 0.7f);
                net.minecraft.inventory.InventoryHelper.spawnItemStack(this.world, this.pos.getX(), this.pos.getY(), this.pos.getZ(), new ItemStack(HOSE));
                other.link = null; other.owner = false; other.sync(); this.link = null; this.owner = false; this.sync();
                return;
            }
            IFluidHandler from = this.behind(), to = other.behind();
            if (from == null || to == null) return;
            int rate = 100;
            if (this.kind() == 2) {
                TileEntity k = null;
                for (EnumFacing f : EnumFacing.VALUES) { TileEntity t = this.world.getTileEntity(this.pos.offset(f)); if (t instanceof TileEntityKinetic && ((TileEntityKinetic) t).getSpeed() != 0) { k = t; break; } }
                rate = k == null ? 0 : (int) (Math.abs(((TileEntityKinetic) k).getSpeed()) * 4 / 20f);
            }
            if (rate <= 0) return;
            if (other.kind() == 0 && this.kind() == 0 && this.pos.toLong() > this.link.toLong()) return;   // two connectors: balance from one side
            FluidStack can = from.drain(rate, false);
            if (can == null || can.amount <= 0) return;
            int fit = to.fill(can, false);
            if (fit <= 0) return;
            FluidStack got = from.drain(new FluidStack(can, fit), true);
            if (got != null) { to.fill(got, true); this.moved += got.amount; }
        }

        @Override public void onLoad() { if (this.world.isRemote) CLIENT_HOSES.add(this); }
        @Override public NBTTagCompound writeToNBT(NBTTagCompound t) { super.writeToNBT(t); if (this.link != null) t.setLong("Link", this.link.toLong()); t.setBoolean("Owner", this.owner); return t; }
        @Override public void readFromNBT(NBTTagCompound t) { super.readFromNBT(t); this.link = t.hasKey("Link") ? BlockPos.fromLong(t.getLong("Link")) : null; this.owner = t.getBoolean("Owner"); }
        @Override public NBTTagCompound getUpdateTag() { return this.writeToNBT(new NBTTagCompound()); }
        @Nullable @Override public SPacketUpdateTileEntity getUpdatePacket() { return new SPacketUpdateTileEntity(this.pos, 0, this.getUpdateTag()); }
        @Override public void onDataPacket(NetworkManager n, SPacketUpdateTileEntity p) { this.readFromNBT(p.getNbtCompound()); }
        @SideOnly(Side.CLIENT) @Override public AxisAlignedBB getRenderBoundingBox() { return INFINITE_EXTENT_AABB; }
    }

    public static class HoseItem extends Item {
        HoseItem() { this.setRegistryName("create", "hose"); this.setUnlocalizedName("create.hose"); this.setCreativeTab(ItemInit.TAB_CREATE); }

        @Override
        public EnumActionResult onItemUse(EntityPlayer p, World w, BlockPos pos, EnumHand hand, EnumFacing f, float hx, float hy, float hz) {
            TileEntity te = w.getTileEntity(pos);
            if (!(te instanceof HoseTE)) return EnumActionResult.PASS;
            if (w.isRemote) return EnumActionResult.SUCCESS;
            ItemStack st = p.getHeldItem(hand);
            NBTTagCompound tag = st.getTagCompound();
            if (tag == null || !tag.hasKey("From")) {
                tag = tag == null ? new NBTTagCompound() : tag; tag.setLong("From", pos.toLong()); st.setTagCompound(tag);
                p.sendStatusMessage(new TextComponentString("Hose end picked - now click the other end"), true);
                return EnumActionResult.SUCCESS;
            }
            BlockPos from = BlockPos.fromLong(tag.getLong("From"));
            st.setTagCompound(null);
            TileEntity a = w.getTileEntity(from);
            if (!(a instanceof HoseTE) || from.equals(pos)) { p.sendStatusMessage(new TextComponentString("That end is gone"), true); return EnumActionResult.SUCCESS; }
            if (LocoPhysInit.worldPos(w, from, false).squareDistanceTo(LocoPhysInit.worldPos(w, pos, false)) > 24 * 24) { p.sendStatusMessage(new TextComponentString(TextFormatting.RED + "Too far for one hose (24 blocks)"), true); return EnumActionResult.SUCCESS; }
            HoseTE x = (HoseTE) a, y = (HoseTE) te;
            for (HoseTE h : new HoseTE[]{x, y}) if (h.link != null) { TileEntity o = w.getTileEntity(h.link); if (o instanceof HoseTE) { ((HoseTE) o).link = null; ((HoseTE) o).owner = false; ((HoseTE) o).sync(); } }
            x.link = pos.toImmutable(); x.owner = true; y.link = from; y.owner = false;
            x.sync(); y.sync();
            if (!p.capabilities.isCreativeMode) st.shrink(1);
            w.playSound(null, pos, SoundEvents.ENTITY_LEASHKNOT_PLACE, SoundCategory.BLOCKS, 1, 0.8f);
            return EnumActionResult.SUCCESS;
        }

        @Override
        public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) {
            tip.add(TextFormatting.GRAY + "Click a hose connector / nozzle / winch, then another (max 24 blocks)");
        }
    }

    // ------------------------------------------------------------------ gauge panel parts (small dash controls)
    public static class GaugeButton extends BlockButton implements ITileEntityProvider {
        GaugeButton() { super(false); this.setSoundType(SoundType.METAL); this.setHardness(0.5F); }
        @Override public TileEntity createNewTileEntity(World w, int meta) { return new Panels.PartTE(); }
        @Override public boolean canPlaceBlockOnSide(World w, BlockPos pos, EnumFacing side) { return true; }   // dashboards are not solid
        @Override public boolean canPlaceBlockAt(World w, BlockPos pos) { return true; }
        @Override public void neighborChanged(IBlockState s, World w, BlockPos pos, Block b, BlockPos from) { }
        /** sits on the face that was clicked, solid or not (dashboards) */
        @Override public IBlockState getStateForPlacement(World w, BlockPos pos, EnumFacing face, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(FACING, face).withProperty(POWERED, false);
        }
        @Override public boolean onBlockActivated(World w, BlockPos pos, IBlockState s, EntityPlayer p, EnumHand hand, EnumFacing f, float hx, float hy, float hz) {
            boolean r = super.onBlockActivated(w, pos, s, p, hand, f, hx, hy, hz);
            Panels.changed(w, pos, w.getBlockState(pos).getValue(POWERED));
            return r;
        }
        @Override public void updateTick(World w, BlockPos pos, IBlockState s, java.util.Random r) {
            super.updateTick(w, pos, s, r);
            if (w.getBlockState(pos).getBlock() == this) Panels.changed(w, pos, w.getBlockState(pos).getValue(POWERED));
        }
        @Override protected void playClickSound(@Nullable EntityPlayer p, World w, BlockPos pos) { w.playSound(p, pos, SoundEvents.BLOCK_STONE_BUTTON_CLICK_ON, SoundCategory.BLOCKS, 0.3F, 0.9F); }
        @Override protected void playReleaseSound(World w, BlockPos pos) { w.playSound(null, pos, SoundEvents.BLOCK_STONE_BUTTON_CLICK_OFF, SoundCategory.BLOCKS, 0.3F, 0.8F); }
    }

    public static class GaugeLever extends BlockLever implements ITileEntityProvider {
        final boolean lever;
        GaugeLever(boolean lever) { this.lever = lever; this.setSoundType(SoundType.METAL); this.setHardness(0.5F); }
        @Override public TileEntity createNewTileEntity(World w, int meta) { return new Panels.PartTE(); }
        @Override public boolean canPlaceBlockOnSide(World w, BlockPos pos, EnumFacing side) { return true; }
        @Override public boolean canPlaceBlockAt(World w, BlockPos pos) { return true; }
        @Override public void neighborChanged(IBlockState s, World w, BlockPos pos, Block b, BlockPos from) { }
        @Override public IBlockState getStateForPlacement(World w, BlockPos pos, EnumFacing face, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(FACING, BlockLever.EnumOrientation.forFacings(face, placer.getHorizontalFacing())).withProperty(POWERED, false);
        }
        @Override public boolean onBlockActivated(World w, BlockPos pos, IBlockState s, EntityPlayer p, EnumHand hand, EnumFacing f, float hx, float hy, float hz) {
            boolean r = super.onBlockActivated(w, pos, s, p, hand, f, hx, hy, hz);
            Panels.changed(w, pos, w.getBlockState(pos).getValue(POWERED));
            return r;
        }
        @Override public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) {
            tip.add(TextFormatting.GRAY + (this.lever ? "Dash lever: a small panel lever" : "Dash switch: a small toggle switch"));
        }
    }

    // ------------------------------------------------------------------ transmission (gearbox with gears + reverse)
    static final float[] GEARS = {0f, 0.5f, 1f, 1.5f, 2f};

    public static class Transmission extends BlockGearshift implements Panels.Target {
        @Override public void panelSignal(World w, BlockPos pos, int power) {
            IBlockState s = w.getBlockState(pos);
            if (s.getValue(POWERED) == power > 0) return;
            this.detachKinetics(w, pos, true);
            w.setBlockState(pos, s.withProperty(POWERED, power > 0), 2);
        }
        Transmission() { super(MapColor.IRON, SoundType.METAL); this.setHardness(3.0F); }
        @Override public TileEntity createNewTileEntity(World w, int meta) { return new TransmissionTE(); }

        @Override
        public boolean onBlockActivated(World w, BlockPos pos, IBlockState s, EntityPlayer p, EnumHand hand, EnumFacing f, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND || !p.getHeldItem(hand).isEmpty()) return false;
            TileEntity te = w.getTileEntity(pos);
            if (!(te instanceof TransmissionTE)) return false;
            if (!w.isRemote) {
                TransmissionTE t = (TransmissionTE) te;
                this.detachKinetics(w, pos, true);
                t.gear = (t.gear + (p.isSneaking() ? GEARS.length - 1 : 1)) % GEARS.length;
                t.markDirty();
                w.playSound(null, pos, SoundEvents.BLOCK_PISTON_CONTRACT, SoundCategory.BLOCKS, 0.4f, 1.4f);
                p.sendStatusMessage(new TextComponentString(t.gear == 0 ? "Neutral" : "Gear " + t.gear + " (x" + GEARS[t.gear] + ")"), true);
            }
            return true;
        }

        @Override
        public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) {
            tip.add(TextFormatting.GRAY + "Gearbox: N / x0.5 / x1 / x1.5 / x2 (empty hand, sneak = down)");
            tip.add(TextFormatting.DARK_GRAY + "Redstone = reverse. Put it between the engine and the bogey drive");
        }
    }

    public static class TransmissionTE extends TileEntityGearshift {
        int gear = 2;
        @Override public float getRotationSpeedModifier(EnumFacing side) {
            if (!this.hasSource() || side == this.getSourceFacing()) return 1;
            return super.getRotationSpeedModifier(side) * GEARS[this.gear];
        }
        /** keep the gear when redstone flips POWERED (the block state changes, the tile must stay) */
        @Override public boolean shouldRefresh(World w, BlockPos p, IBlockState o, IBlockState n) { return o.getBlock() != n.getBlock(); }
        @Override public NBTTagCompound writeToNBT(NBTTagCompound t) { super.writeToNBT(t); t.setInteger("Gear", this.gear); return t; }
        @Override public void readFromNBT(NBTTagCompound t) { super.readFromNBT(t); this.gear = t.hasKey("Gear") ? t.getInteger("Gear") % GEARS.length : 2; }
    }

    // ------------------------------------------------------------------ turntable bearing (rotation-driven train turntable)
    public static class TurntableBearing extends BlockKineticDirectionalBase implements ITileEntityProvider {
        TurntableBearing() { super(Material.IRON, MapColor.IRON); this.setSoundType(SoundType.METAL); this.setHardness(3.0F); }
        @Override public boolean hasShaftTowards(World w, BlockPos pos, IBlockState s, EnumFacing side) { return side == EnumFacing.DOWN; }
        @Override public EnumFacing.Axis getRotationAxis(IBlockState s) { return EnumFacing.Axis.Y; }
        @Override public TileEntity createNewTileEntity(World w, int meta) { return new BearingTE(); }
        @Override public IBlockState getStateForPlacement(World w, BlockPos pos, EnumFacing face, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) { return this.getDefaultState().withProperty(FACING, EnumFacing.UP); }
        @Override public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) {
            tip.add(TextFormatting.GRAY + "Train turntable turned by a shaft from below: straight track on top + Turntable Plates");
            tip.add(TextFormatting.DARK_GRAY + "Every 2 s of rotation turns the deck 90 deg (direction = rotation)");
        }
    }

    public static class BearingTE extends TileEntityKinetic {
        int wait;
        @Override public void tick() {
            super.tick();
            if (this.world.isRemote || this.getSpeed() == 0 || Math.abs(this.getSpeed()) < 8) { this.wait = 0; return; }
            if (++this.wait >= 50) { this.wait = 0; PhysTurntable.start(this.world, this.pos, this.getSpeed() > 0 ? 1 : -1, null); }
        }
    }

    // ------------------------------------------------------------------ copycat headstock (buffer beam)
    public static class Headstock extends BlockCopycat {
        public static final PropertyDirection FACING = PropertyDirection.create("facing", EnumFacing.Plane.HORIZONTAL);
        Headstock() { super("copycat_headstock"); this.setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH)); }
        @Override protected IProperty<?>[] listed() { return new IProperty<?>[]{FACING}; }
        @Override public int getMetaFromState(IBlockState s) { return s.getValue(FACING).getHorizontalIndex(); }
        @Override @SuppressWarnings("deprecation") public IBlockState getStateFromMeta(int m) { return this.getDefaultState().withProperty(FACING, EnumFacing.getHorizontal(m)); }
        @Override public IBlockState getStateForPlacement(World w, BlockPos pos, EnumFacing face, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(FACING, placer.getHorizontalFacing());
        }
        /** a 6 px tall, 4 px deep beam along the car end it faces */
        @Override public AxisAlignedBB box(IBlockState s) {
            switch (s.getValue(FACING)) {
                case NORTH: return new AxisAlignedBB(0, 5 / 16D, 0, 1, 11 / 16D, 4 / 16D);
                case SOUTH: return new AxisAlignedBB(0, 5 / 16D, 12 / 16D, 1, 11 / 16D, 1);
                case WEST: return new AxisAlignedBB(0, 5 / 16D, 0, 4 / 16D, 11 / 16D, 1);
                default: return new AxisAlignedBB(12 / 16D, 5 / 16D, 0, 1, 11 / 16D, 1);
            }
        }
    }

    // ------------------------------------------------------------------ the ball
    public static class BallBlock extends Block {
        BallBlock() { super(Material.CLOTH, MapColor.RED); this.setSoundType(SoundType.CLOTH); this.setHardness(0.3F); }
        @Override @SuppressWarnings("deprecation") public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return new AxisAlignedBB(0.125, 0, 0.125, 0.875, 0.75, 0.875); }
        @Override public boolean isOpaqueCube(IBlockState s) { return false; }
        @Override public boolean isFullCube(IBlockState s) { return false; }

        @Override
        public void onBlockClicked(World w, BlockPos pos, EntityPlayer p) {
            if (w.isRemote || p.isSneaking()) return;
            w.setBlockToAir(pos);
            BallEntity b = new BallEntity(w);
            b.setPosition(pos.getX() + 0.5, pos.getY() + 0.05, pos.getZ() + 0.5);
            net.minecraft.util.math.Vec3d look = p.getLookVec();
            b.motionX = look.x * 0.8; b.motionY = 0.35; b.motionZ = look.z * 0.8;
            w.spawnEntity(b);
            w.playSound(null, pos, SoundEvents.ENTITY_SLIME_JUMP, SoundCategory.PLAYERS, 0.6f, 1.4f);
        }

        @Override
        public void onEntityCollidedWithBlock(World w, BlockPos pos, IBlockState s, net.minecraft.entity.Entity e) { }

        @Override
        public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) { tip.add(TextFormatting.GRAY + "Punch it! It rolls, bounces and settles back down"); }
    }

    /** a rolling, bouncing ball (Loconautics' physics ball, done as a plain entity) */
    public static class BallEntity extends net.minecraft.entity.Entity {
        public float spin, prevSpin; int still;
        public BallEntity(World w) { super(w); this.setSize(0.75f, 0.75f); }
        @Override protected void entityInit() { }
        @Override public boolean canBeCollidedWith() { return !this.isDead; }
        @Override public boolean canBePushed() { return true; }

        @Override
        public boolean attackEntityFrom(net.minecraft.util.DamageSource src, float amount) {
            if (this.world.isRemote || src.getTrueSource() == null) return false;
            net.minecraft.util.math.Vec3d look = src.getTrueSource().getLookVec();
            this.motionX += look.x * 0.7; this.motionY = 0.35; this.motionZ += look.z * 0.7;
            this.velocityChanged = true; this.still = 0;
            this.world.playSound(null, this.posX, this.posY, this.posZ, SoundEvents.ENTITY_SLIME_JUMP, SoundCategory.PLAYERS, 0.6f, 1.4f);
            return true;
        }

        @Override
        public void applyEntityCollision(net.minecraft.entity.Entity e) {
            double dx = this.posX - e.posX, dz = this.posZ - e.posZ, d = Math.max(0.01, Math.sqrt(dx * dx + dz * dz));
            this.motionX += dx / d * 0.15; this.motionZ += dz / d * 0.15; this.still = 0;
        }

        @Override
        public void onUpdate() {
            super.onUpdate();
            this.prevPosX = this.posX; this.prevPosY = this.posY; this.prevPosZ = this.posZ;
            this.prevSpin = this.spin;
            this.motionY -= 0.04;
            double vy = this.motionY, vx = this.motionX, vz = this.motionZ;
            this.move(net.minecraft.entity.MoverType.SELF, this.motionX, this.motionY, this.motionZ);
            if (this.collidedVertically && vy < -0.1) this.motionY = -vy * 0.6;     // bounce
            if (this.collidedHorizontally) { if (this.motionX == 0) this.motionX = -vx * 0.7; if (this.motionZ == 0) this.motionZ = -vz * 0.7; }
            float fr = this.onGround ? 0.92f : 0.99f;
            this.motionX *= fr; this.motionZ *= fr; this.motionY *= 0.98;
            this.spin += (float) Math.sqrt(this.motionX * this.motionX + this.motionZ * this.motionZ) * 120f;
            if (this.world.isRemote) return;
            for (net.minecraft.entity.Entity e : this.world.getEntitiesWithinAABBExcludingEntity(this, this.getEntityBoundingBox())) if (e.canBePushed()) this.applyEntityCollision(e);
            boolean slow = this.onGround && this.motionX * this.motionX + this.motionZ * this.motionZ < 1e-4;
            this.still = slow ? this.still + 1 : 0;
            if (this.still > 100) {   // settles: back to a block
                BlockPos p = new BlockPos(this);
                if (this.world.getBlockState(p).getBlock().isReplaceable(this.world, p)) this.world.setBlockState(p, BALL.getDefaultState());
                else net.minecraft.inventory.InventoryHelper.spawnItemStack(this.world, this.posX, this.posY, this.posZ, new ItemStack(BALL));
                this.setDead();
            }
        }

        @Override protected void readEntityFromNBT(NBTTagCompound t) { }
        @Override protected void writeEntityToNBT(NBTTagCompound t) { }
    }

    // ------------------------------------------------------------------ bogey item (casing picker): one item, pick the bogey kind
    public static class BogeyItem extends Item {
        public BogeyItem() { this.setRegistryName("create", "bogey"); this.setUnlocalizedName("create.bogey"); this.setCreativeTab(ItemInit.TAB_CREATE); }

        static Block[] kinds() { return LocoPhysInit.enabled() ? new Block[]{LocoPhys.PHYSICS_BOGEY, LocoPhys.MOTOR_BOGEY, LocoPhys.BOILER_BOGEY, LocoPhys.BEARING_AXLE} : new Block[]{BlockInit.SMALL_BOGEY}; }

        static int sel(ItemStack s) { return s.hasTagCompound() ? s.getTagCompound().getInteger("Kind") : 0; }

        @Override
        public ActionResult<ItemStack> onItemRightClick(World w, EntityPlayer p, EnumHand hand) {
            ItemStack st = p.getHeldItem(hand);
            if (!p.isSneaking()) return new ActionResult<>(EnumActionResult.PASS, st);
            int k = (sel(st) + 1) % kinds().length;
            if (!st.hasTagCompound()) st.setTagCompound(new NBTTagCompound());
            st.getTagCompound().setInteger("Kind", k);
            if (!w.isRemote) p.sendStatusMessage(new TextComponentString("Bogey: " + kinds()[k].getLocalizedName()), true);
            return new ActionResult<>(EnumActionResult.SUCCESS, st);
        }

        @Override
        public EnumActionResult onItemUse(EntityPlayer p, World w, BlockPos pos, EnumHand hand, EnumFacing f, float hx, float hy, float hz) {
            ItemStack st = p.getHeldItem(hand);
            Block[] k = kinds();
            Block b = k[Math.min(sel(st), k.length - 1)];
            ItemStack as = new ItemStack(b);
            p.setHeldItem(hand, as);
            EnumActionResult r = as.onItemUse(p, w, pos, hand, f, hx, hy, hz);
            p.setHeldItem(hand, st);
            if (r == EnumActionResult.SUCCESS && !p.capabilities.isCreativeMode) st.shrink(1);
            return r;
        }

        @Override
        public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) {
            Block[] k = kinds();
            tip.add(TextFormatting.GRAY + "Places: " + TextFormatting.WHITE + k[Math.min(sel(st), k.length - 1)].getLocalizedName());
            tip.add(TextFormatting.DARK_GRAY + "Sneak + right-click in the air: pick the bogey kind");
        }
    }
}
