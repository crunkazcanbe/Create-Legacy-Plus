package nl.melonstudios.create.bitsnbobs;

import com.melonstudios.melonlib.blockdict.BlockDictionary;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.registry.EntityEntry;
import net.minecraftforge.fml.common.registry.EntityEntryBuilder;
import net.minecraftforge.fml.common.registry.GameRegistry;
import net.minecraftforge.oredict.OreDictionary;
import nl.melonstudios.create.block.BlockKineticHorizontalBase;
import nl.melonstudios.create.block.deco.BlockBracket;
import nl.melonstudios.create.init.BlockInit;
import nl.melonstudios.create.init.ItemInit;
import nl.melonstudios.create.tileentity.TileEntityCogwheel;
import nl.melonstudios.create.tileentity.actor.TileEntityBeltBase;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Create: Bits 'n' Bobs group - "Based on Create: Bits 'n' Bobs by Industrialists of Create (MIT)"; the code logic is
 * ported, every texture / model / lang line is our own. Registers itself like the Legacy+ and equipment groups so the
 * shared BlockInit / ItemInit stay untouched.
 */
@Mod.EventBusSubscriber(modid = "create")
public final class BnbInit {
    private BnbInit() { }

    private static final CreativeTabs KINETIC = ItemInit.TAB_CREATE, DECO = ItemInit.TAB_CREATE_DECORATIONS;

    // ---- kinetics
    public static final BlockFlangedCog SMALL_FLANGED_COGWHEEL = new BlockFlangedCog(false);
    public static final BlockFlangedCog LARGE_FLANGED_COGWHEEL = new BlockFlangedCog(true);
    public static final EncasedFlangedCog ANDESITE_ENCASED_FLANGED = new EncasedFlangedCog(false, false);
    public static final EncasedFlangedCog ANDESITE_ENCASED_LARGE_FLANGED = new EncasedFlangedCog(false, true);
    public static final EncasedFlangedCog BRASS_ENCASED_FLANGED = new EncasedFlangedCog(true, false);
    public static final EncasedFlangedCog BRASS_ENCASED_LARGE_FLANGED = new EncasedFlangedCog(true, true);
    public static final Block CHAIN_PULLEY = named(new ChainPulley.PulleyBlock(), "chain_pulley", KINETIC);
    public static final Block CHAIN_ROPE = named(new ChainPulley.Rope(false), "chain_rope", null);
    public static final Block CHAIN_PULLEY_MAGNET = named(new ChainPulley.Rope(true), "chain_pulley_magnet", null);
    public static final Block CARRIAGE = named(new Carriage.CarriageBlock(), "cogwheel_chain_carriage", KINETIC);
    public static final Block GIGANTIC_COGWHEEL = named(new Gigantic.CogBlock(), "gigantic_cogwheel", KINETIC);
    public static final Block GIGANTIC_SATELLITE = named(new Gigantic.Satellite(), "gigantic_cogwheel_satellite", null);
    public static final Block FLYWHEEL_BEARING = named(new FlywheelBearing(), "flywheel_bearing", KINETIC);
    public static final Block THROTTLE_LEVER = named(new Throttle.LeverBlock(), "throttle_lever", KINETIC);

    // ---- lights / displays / furniture
    public static final Block LIGHTBULB = named(new Lights.Lightbulb(), "lightbulb", DECO);
    public static final Block BRASS_LAMP = named(new Lights.LightBlock(new net.minecraft.util.math.AxisAlignedBB(4 / 16D, 0, 4 / 16D, 12 / 16D, 12 / 16D, 12 / 16D), true), "brass_lamp", DECO);
    public static final Block HEADLAMP = named(new Lights.Headlamp(), "headlamp", DECO);
    public static final Block NIXIE_BOARD = named(new Nixie.NixieBlock(false), "nixie_board", DECO);
    public static final Block LARGE_NIXIE_TUBE = named(new Nixie.NixieBlock(true), "large_nixie_tube", DECO);
    public static final Chairs[] CHAIRS = new Chairs[16];

    // ---- girders, struts, deco
    public static final Weathered.Girder WEATHERED_GIRDER = new Weathered.Girder();
    public static final Weathered.EncasedShaft WEATHERED_GIRDER_ENCASED_SHAFT = new Weathered.EncasedShaft();
    public static final Weathered.Bracket WEATHERED_BRACKET = new Weathered.Bracket();
    public static final Block GIRDER_STRUT = named(new Struts.StrutBlock(Struts.Kind.GIRDER), "girder_strut", DECO);
    public static final Block WEATHERED_GIRDER_STRUT = named(new Struts.StrutBlock(Struts.Kind.WEATHERED), "weathered_girder_strut", DECO);
    public static final Block CABLE_STRUT = named(new Struts.StrutBlock(Struts.Kind.CABLE), "cable_girder_strut", DECO);
    public static final Block TILES = named(new Deco.Tiles(), "tiles", DECO);
    public static final Block[] TILE_STAIRS = new Block[Deco.Stone.values().length];
    public static final Block[] TILE_SLABS = new Block[Deco.Stone.values().length];
    public static final Block[] TILE_WALLS = new Block[Deco.Stone.values().length];
    /** Create 6 copper roofing: {copper_shingles, copper_shingle_stairs, copper_shingle_slab, copper_tiles, copper_tile_stairs, copper_tile_slab} */
    public static final Block[] COPPER_ROOF = new Block[6];
    public static final Block GRATING = named(new Deco.Grating(), "industrial_grating", DECO);
    public static final Block GRATING_PANEL = named(new Deco.GratingPanel(), "industrial_grating_panel", DECO);
    public static final Block TRUSS = named(new Deco.Truss(), "industrial_truss", DECO);
    public static final Block TRUSS_SHAFT = named(new Deco.TrussShaft(), "industrial_truss_shaft", null);
    public static final Block TRUSS_PIPE = named(new Deco.TrussPipe(), "industrial_truss_pipe", null);
    public static final Block[] DYED_PIPES = new Block[16];
    public static final Block[] DYED_TANKS = new Block[16];

    // ---- render-only
    public static final BnbRender RENDER = named(new BnbRender(), "bitsnbobs_render", null);
    public static final CogMaterial COG_MATERIAL = named(new CogMaterial(), "cogwheel_material_render", null);
    public static final Nixie.NixieModel NIXIE_MODELS = named(new Nixie.NixieModel(), "nixie_render", null);

    // ---- items
    /** vanilla 1.12 has no chain item; Bits 'n' Bobs' chain drives and chain pulley are paid in chains */
    public static final Item CHAIN = new Item() {
        @net.minecraftforge.fml.relauncher.SideOnly(net.minecraftforge.fml.relauncher.Side.CLIENT)
        @Override
        public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, net.minecraft.client.util.ITooltipFlag flag) {
            BlockFlangedCog.tip(tooltip, "create.bitsnbobs.chain.tooltip");
        }
    }.setRegistryName("create", "chain").setUnlocalizedName("create.chain").setCreativeTab(KINETIC);

    private static final List<Block> BLOCKS = new ArrayList<>();
    private static final List<Item> ITEMS = new ArrayList<>();

    static {
        SMALL_FLANGED_COGWHEEL.setCreativeTab(KINETIC);
        LARGE_FLANGED_COGWHEEL.setCreativeTab(KINETIC);
        for (EncasedFlangedCog e : new EncasedFlangedCog[]{ANDESITE_ENCASED_FLANGED, ANDESITE_ENCASED_LARGE_FLANGED, BRASS_ENCASED_FLANGED, BRASS_ENCASED_LARGE_FLANGED})
            e.setCreativeTab(null);
        for (EnumDyeColor c : EnumDyeColor.values()) {
            CHAIRS[c.getMetadata()] = named(new Chairs(c), c.getName() + "_chair", DECO);
            DYED_PIPES[c.getMetadata()] = named(new Dyeable.Pipe(c), c.getName() + "_fluid_pipe", null);
            DYED_TANKS[c.getMetadata()] = named(new Dyeable.Tank(c), c.getName() + "_fluid_tank", null);
        }
        for (Deco.Stone s : Deco.Stone.values()) {
            TILE_STAIRS[s.ordinal()] = named(new Deco.TileStairs(s), s.getName() + "_tile_stairs", DECO);
            TILE_SLABS[s.ordinal()] = named(new Deco.TileSlab(), s.getName() + "_tile_slab", DECO);
            TILE_WALLS[s.ordinal()] = named(new Deco.TileWall(), s.getName() + "_tile_wall", DECO);
        }
        for (int i = 0; i < 2; i++) {
            String n = i == 0 ? "copper_shingle" : "copper_tile";
            COPPER_ROOF[i * 3] = named(new Deco.Roof(), n + "s", DECO);
            COPPER_ROOF[i * 3 + 1] = named(new Deco.RoofStairs(COPPER_ROOF[i * 3]), n + "_stairs", DECO);
            COPPER_ROOF[i * 3 + 2] = named(new Deco.RoofSlab(), n + "_slab", DECO);
        }
        WEATHERED_GIRDER.setCreativeTab(DECO);
        WEATHERED_BRACKET.setCreativeTab(DECO);

        // registration order = creative tab order
        Block[] withItems = {SMALL_FLANGED_COGWHEEL, LARGE_FLANGED_COGWHEEL, CHAIN_PULLEY, CARRIAGE, GIGANTIC_COGWHEEL, FLYWHEEL_BEARING, THROTTLE_LEVER,
                LIGHTBULB, BRASS_LAMP, NIXIE_BOARD, LARGE_NIXIE_TUBE, WEATHERED_GIRDER, GIRDER_STRUT, WEATHERED_GIRDER_STRUT, CABLE_STRUT,
                GRATING, GRATING_PANEL, TRUSS};
        for (Block b : withItems) { BLOCKS.add(b); ITEMS.add(new ItemBlock(b).setRegistryName(b.getRegistryName())); }
        BLOCKS.add(HEADLAMP);
        ITEMS.add(new Lights.HeadlampItem(HEADLAMP).setRegistryName(HEADLAMP.getRegistryName()));
        BLOCKS.add(WEATHERED_BRACKET);
        ITEMS.add(new BlockBracket.ItemBracket(WEATHERED_BRACKET).setRegistryName(WEATHERED_BRACKET.getRegistryName()));
        for (Block b : CHAIRS) { BLOCKS.add(b); ITEMS.add(new ItemBlock(b).setRegistryName(b.getRegistryName())); }
        BLOCKS.add(TILES);
        ITEMS.add(new Deco.TileItem(TILES).setRegistryName(TILES.getRegistryName()));
        for (int i = 0; i < TILE_STAIRS.length; i++) {
            BLOCKS.add(TILE_STAIRS[i]); ITEMS.add(new ItemBlock(TILE_STAIRS[i]).setRegistryName(TILE_STAIRS[i].getRegistryName()));
            BLOCKS.add(TILE_SLABS[i]); ITEMS.add(new Deco.SlabItem(TILE_SLABS[i]).setRegistryName(TILE_SLABS[i].getRegistryName()));
            BLOCKS.add(TILE_WALLS[i]); ITEMS.add(new ItemBlock(TILE_WALLS[i]).setRegistryName(TILE_WALLS[i].getRegistryName()));
        }
        for (int i = 0; i < COPPER_ROOF.length; i++) {
            BLOCKS.add(COPPER_ROOF[i]);
            ITEMS.add((i % 3 == 2 ? new Deco.SlabItem(COPPER_ROOF[i]) : new ItemBlock(COPPER_ROOF[i])).setRegistryName(COPPER_ROOF[i].getRegistryName()));
        }
        for (Block b : DYED_TANKS) { BLOCKS.add(b); ITEMS.add(new ItemBlock(b).setRegistryName(b.getRegistryName())); }
        for (Block b : DYED_PIPES) BLOCKS.add(b);
        for (Block b : new Block[]{CHAIN_ROPE, CHAIN_PULLEY_MAGNET, GIGANTIC_SATELLITE, TRUSS_SHAFT, TRUSS_PIPE, WEATHERED_GIRDER_ENCASED_SHAFT,
                ANDESITE_ENCASED_FLANGED, ANDESITE_ENCASED_LARGE_FLANGED, BRASS_ENCASED_FLANGED, BRASS_ENCASED_LARGE_FLANGED, RENDER, COG_MATERIAL, NIXIE_MODELS})
            BLOCKS.add(b);
        for (Block b : IronEncased.ALL) BLOCKS.add(b);   // industrial / weathered iron encased kinetics + encased piston poles (no items: made by encasing)
        ITEMS.add(CHAIN);
    }

    private static <T extends Block> T named(T b, String name, @Nullable CreativeTabs tab) {
        b.setRegistryName("create", name);
        b.setUnlocalizedName("create." + name);
        b.setCreativeTab(tab);
        return b;
    }

    public static List<Item> items() { return ITEMS; }

    @SubscribeEvent
    public static void registerBlocks(RegistryEvent.Register<Block> event) {
        for (Block b : BLOCKS) event.getRegistry().register(b);
        te(BlockFlangedCog.TE.class, "flanged_cogwheel");
        te(EncasedFlangedCog.TE.class, "encased_flanged_cogwheel");
        te(ChainPulley.TE.class, "chain_pulley");
        te(Gigantic.TE.class, "gigantic_cogwheel");
        te(FlywheelBearing.TE.class, "flywheel_bearing");
        te(Throttle.TE.class, "throttle_lever");
        te(Lights.TE.class, "bitsnbobs_light");
        te(Nixie.TE.class, "bitsnbobs_nixie");
        te(Struts.TE.class, "girder_strut");
    }

    private static void te(Class<? extends TileEntity> c, String name) { GameRegistry.registerTileEntity(c, new ResourceLocation("create", name)); }

    @SubscribeEvent
    public static void registerItems(RegistryEvent.Register<Item> event) {
        for (Item i : ITEMS) event.getRegistry().register(i);
        OreDictionary.registerOre("chain", CHAIN);
        for (Deco.Stone s : Deco.Stone.values()) OreDictionary.registerOre("tiles" + Character.toUpperCase(s.getName().charAt(0)) + s.getName().substring(1), new ItemStack(TILES, 1, s.ordinal()));
    }

    @SubscribeEvent
    public static void registerEntities(RegistryEvent.Register<EntityEntry> event) {
        event.getRegistry().register(EntityEntryBuilder.create().entity(Carriage.EntityCarriage.class)
                .factory(Carriage.EntityCarriage::new).id("create:cogwheel_chain_carriage", 60).name("create.contraption")
                .tracker(256, 2, false).build());
    }

    @SubscribeEvent
    public static void registerRecipes(RegistryEvent.Register<net.minecraft.item.crafting.IRecipe> event) {
        for (Block b : new Block[]{SMALL_FLANGED_COGWHEEL, LARGE_FLANGED_COGWHEEL, CHAIN_PULLEY, CARRIAGE, THROTTLE_LEVER, LIGHTBULB, BRASS_LAMP,
                NIXIE_BOARD, LARGE_NIXIE_TUBE, GIRDER_STRUT, WEATHERED_GIRDER_STRUT, CABLE_STRUT, FLYWHEEL_BEARING})
            BlockDictionary.registerOre("create:wrenchPickup", b, true);
        for (Block b : CHAIRS) {
            BlockDictionary.registerOre("create:pouf", b, true);   // seats on contraptions
            BlockDictionary.registerOre("create:wrenchPickup", b, true);
        }
    }

    /** CogwheelChain-unrelated fan washing (splashing recipes): metal girder / strut / bracket weather */
    public static ItemStack washing(ItemStack in) {
        Item i = in.getItem();
        if (i == Item.getItemFromBlock(BlockInit.METAL_GIRDER)) return new ItemStack(WEATHERED_GIRDER, in.getCount());
        if (i == Item.getItemFromBlock(GIRDER_STRUT)) return new ItemStack(WEATHERED_GIRDER_STRUT, in.getCount());
        if (i == Item.getItemFromBlock(BlockInit.METAL_BRACKET)) return new ItemStack(WEATHERED_BRACKET, in.getCount());
        return ItemStack.EMPTY;
    }

    // ------------------------------------------------------------------ server-side interaction
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void rightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        World w = event.getWorld();
        if (w.isRemote) return;
        EntityPlayer p = event.getEntityPlayer();
        if (BnbPackets.Suppress.consume(p)) { cancel(event); return; }   // the client used this click for a chain drive
        ItemStack held = event.getItemStack();
        BlockPos pos = event.getPos();
        boolean wrench = held.getItem() == ItemInit.WRENCH;
        ChainLink link = ChainLink.at(w, pos);
        if (wrench && p.isSneaking() && link != null && link.isPart()) { cancel(event); return; }
        ChainType type = ChainType.forItem(held);
        if (type != null && ChainLink.candidate(w, pos) != null) { cancel(event); return; }
        IBlockState s = w.getBlockState(pos);

        // item application (Bits 'n' Bobs: rope pulley + chain -> chain pulley, chain kept)
        if (type == ChainType.CHAIN && s.getBlock() == BlockInit.ROPE_PULLEY && !p.isSneaking() && !isRunning(w, pos)) {
            w.setBlockState(pos, CHAIN_PULLEY.getDefaultState().withProperty(BlockKineticHorizontalBase.FACING, s.getValue(BlockKineticHorizontalBase.FACING)));
            w.playSound(null, pos, net.minecraft.init.SoundEvents.BLOCK_METAL_PLACE, SoundCategory.BLOCKS, 1F, 1F);
            cancel(event);
            return;
        }
        // sneak + wrench turns a chain pulley back into a rope pulley (like the original, the chain is not refunded)
        if (wrench && p.isSneaking() && s.getBlock() == CHAIN_PULLEY) {
            w.playEvent(2001, pos, Block.getStateId(s));
            w.setBlockState(pos, BlockInit.ROPE_PULLEY.getDefaultState().withProperty(BlockKineticHorizontalBase.FACING, s.getValue(BlockKineticHorizontalBase.FACING)));
            cancel(event);
            return;
        }
        // dyeable pipes / tanks (dye colours, a water bucket washes it off)
        EnumDyeColor dye = Lights.dyeOf(held);
        if ((dye != null || Dyeable.isWash(held)) && !p.isSneaking() && Dyeable.apply(w, pos, dye, p)) { cancel(event); return; }
        // glowing belts: glowstone dust on a belt, an ink sac takes it off
        TileEntity te = w.getTileEntity(pos);
        if (BnbConfig.glowingBelts && te instanceof TileEntityBeltBase && (held.getItem() == Items.GLOWSTONE_DUST || held.getItem() == Items.DYE && held.getMetadata() == 0)) {
            boolean glow = held.getItem() == Items.GLOWSTONE_DUST;
            if (glowBelt(w, pos, (TileEntityBeltBase) te, glow) && glow && !p.capabilities.isCreativeMode) held.shrink(1);
            cancel(event);
            return;
        }
        // cogwheel materials: planks on a cogwheel / flanged cogwheel
        if (BnbConfig.cogwheelMaterials && held.getItem() == Item.getItemFromBlock(Blocks.PLANKS) && te instanceof TileEntityCogwheel
                && !(te instanceof nl.melonstudios.create.tileentity.TileEntityEncasedCogwheel)) {
            TileEntityCogwheel cog = (TileEntityCogwheel) te;
            int m = held.getMetadata() & 7;
            boolean flanged = s.getBlock() instanceof IFlangedCog;
            int now = cog.material < 0 && flanged ? 1 : cog.material;   // flanged ones are spruce to start with
            if (m != now) {
                cog.material = m;
                cog.sync();
                ((WorldServer) w).spawnParticle(EnumParticleTypes.BLOCK_CRACK, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 20, 0.3, 0.3, 0.3, 0.05,
                        Block.getStateId(Blocks.PLANKS.getStateFromMeta(m)));
                w.playSound(null, pos, net.minecraft.init.SoundEvents.BLOCK_WOOD_PLACE, SoundCategory.BLOCKS, 1F, 1F);
            }
            cancel(event);
        }
    }

    /** the whole straight run of belt glows (or stops glowing) */
    private static boolean glowBelt(World w, BlockPos pos, TileEntityBeltBase start, boolean glow) {
        boolean changed = false;
        for (net.minecraft.util.EnumFacing f : net.minecraft.util.EnumFacing.VALUES) {
            for (int i = f == net.minecraft.util.EnumFacing.DOWN ? 0 : 1; i < 64; i++) {
                TileEntity t = w.getTileEntity(pos.offset(f, i));
                if (!(t instanceof TileEntityBeltBase)) break;
                if (((TileEntityBeltBase) t).glowing != glow) { ((TileEntityBeltBase) t).glowing = glow; ((TileEntityBeltBase) t).sync(); changed = true; }
            }
        }
        if (start.glowing != glow) { start.glowing = glow; start.sync(); changed = true; }
        return changed;
    }

    private static boolean isRunning(World w, BlockPos pos) {
        TileEntity t = w.getTileEntity(pos);
        return t instanceof nl.melonstudios.create.tileentity.actor.TileEntityRopePulley && ((nl.melonstudios.create.tileentity.actor.TileEntityRopePulley) t).running;
    }

    private static void cancel(PlayerInteractEvent.RightClickBlock event) {
        event.setCanceled(true);
        event.setCancellationResult(EnumActionResult.SUCCESS);
    }

    /** a player broke a chained cog: re-thread the rest if it still loops, else drop the chain (creative: no drops) */
    @SubscribeEvent
    public static void blockBroken(BlockEvent.BreakEvent event) {
        if (event.getWorld().isRemote) return;
        ChainLink l = ChainLink.at(event.getWorld(), event.getPos());
        if (l != null && l.isPart()) l.onBrokenByPlayer(event.getPlayer() != null && event.getPlayer().capabilities.isCreativeMode);
    }
}
