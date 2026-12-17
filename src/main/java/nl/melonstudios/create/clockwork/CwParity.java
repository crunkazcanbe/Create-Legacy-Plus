package nl.melonstudios.create.clockwork;

import com.google.common.collect.ImmutableList;
import com.melonstudios.melonlib.recipe.Ingredient;
import net.minecraft.block.Block;
import net.minecraft.block.BlockStairs;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.init.SoundEvents;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.Tuple;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.gen.IChunkGenerator;
import net.minecraftforge.common.config.Config;
import net.minecraftforge.common.util.EnumHelper;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.IWorldGenerator;
import net.minecraftforge.fml.common.registry.GameRegistry;
import net.minecraftforge.oredict.OreDictionary;
import nl.melonstudios.create.bitsnbobs.Deco;
import nl.melonstudios.create.block.BlockEncasedShaft;
import nl.melonstudios.create.init.BlockInit;
import nl.melonstudios.create.init.ItemInit;
import nl.melonstudios.create.recipe.sequence.SequenceResult;
import nl.melonstudios.create.recipe.sequence.SequenceStep;
import nl.melonstudios.create.recipe.sequence.SequencedRecipes;
import nl.melonstudios.create.recipe.server.MillingRecipes;
import nl.melonstudios.create.recipe.server.PressingRecipes;
import nl.melonstudios.create.recipe.SandingRecipes;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Clockwork parity pass (12-09): the rest of Clockwork 0.6's registry. Nyx + wanderlite stone sets, wanderlite ores /
 * crystal / cube / matrix, meteors (Debug Meteor Spawner + rare natural ones, End ore veins), Block of Goo, Slicker,
 * Balloon Casing + Balloon Encased Shaft, Lodefocus, the Aeronaut flight suit, Triode and the sequenced-assembly
 * intermediates; machines live in {@link CwParityMachines}. Clockwork's code is Apache-2.0 (META-INF/clockwork/NOTICE);
 * its art is All Rights Reserved, so every texture / model here is ours (tools/gen_parity_core.py).
 */
public final class CwParity {
    private CwParity() { }

    @Config(modid = "create", name = "create_clockwork_parity")
    public static final class Cfg {
        @Config.Comment("Natural nyx meteors: one in this many overworld chunks gets a meteor crater (0 = none)")
        public static int meteorChunkChance = 900;
        @Config.Comment("Wanderlite End ore: veins per End chunk")
        public static int endOreVeins = 3;
        @Config.Comment("Heat Exchanger: joules a tick per kelvin of difference between two touching exchangers")
        public static double exchangerConductance = 60.0;
        @Config.Comment("Radiator: W/K to the air (a duct: 0.6)")
        public static double radiatorConductance = 25.0;
        @Config.Comment("Universal Shaft: longest compressible shaft between two joints, blocks")
        public static int universalShaftRange = 16;
        @Config.Comment("Clampotron: heaviest ship it can hold, tonnes")
        public static double clampotronMaxTons = 60.0;
    }

    static final CreativeTabs TAB = ItemInit.TAB_CREATE;
    static final List<Block> BLOCKS = new ArrayList<>();
    static final List<Item> ITEMS = new ArrayList<>();

    // ---------------------------------------------------------------- stone sets
    public static final Block NYX = stone(new Plain(Material.ROCK, MapColor.BLACK, SoundType.STONE, 30F), "nyx");
    public static final Block COBBLED_NYX = stone(new Plain(Material.ROCK, MapColor.BLACK, SoundType.STONE, 25F), "cobbled_nyx");
    public static final Block CHARGED_NYX = stone(new Plain(Material.ROCK, MapColor.PURPLE, SoundType.STONE, 30F).setLightLevel(0.4F), "charged_nyx");
    public static final Block CHISELED_NYX = stone(new Plain(Material.ROCK, MapColor.BLACK, SoundType.STONE, 30F), "chiseled_nyx");
    public static final Block NYX_BRICKS = stone(new Plain(Material.ROCK, MapColor.BLACK, SoundType.STONE, 30F), "nyx_bricks");
    public static final Block SMOOTH_NYX = stone(new Plain(Material.ROCK, MapColor.BLACK, SoundType.STONE, 30F), "smooth_nyx");
    public static final Block WANDERLITE_BLOCK = stone(new Plain(Material.ROCK, MapColor.LIGHT_BLUE, SoundType.GLASS, 9F).setLightLevel(0.3F), "wanderlite_block");
    public static final Block WANDERLITE_BRICKS = stone(new Plain(Material.ROCK, MapColor.LIGHT_BLUE, SoundType.STONE, 9F), "wanderlite_bricks");
    public static final Block CHISELED_WANDERLITE = stone(new Plain(Material.ROCK, MapColor.LIGHT_BLUE, SoundType.STONE, 9F), "chiseled_wanderlite");
    public static final Block SMOOTH_WANDERLITE = stone(new Plain(Material.ROCK, MapColor.LIGHT_BLUE, SoundType.STONE, 9F), "smooth_wanderlite");
    public static final Block WANDERGLASS = stone(new Glass(), "wanderglass");
    public static final Ore WANDERLITE_END_ORE = stone(new Ore(MapColor.SAND), "wanderlite_end_ore");
    public static final Ore WANDERLITE_NYX_ORE = stone(new Ore(MapColor.BLACK), "wanderlite_nyx_ore");
    public static final Deco.TileSlab NYX_BRICKS_SLAB = slab("nyx_bricks_slab");
    public static final Deco.TileSlab SMOOTH_NYX_SLAB = slab("smooth_nyx_slab");
    public static final Deco.TileSlab SMOOTH_WANDERLITE_SLAB = slab("smooth_wanderlite_slab");
    public static final Block NYX_BRICKS_STAIRS = stone(new Stairs(NYX_BRICKS), "nyx_bricks_stairs");
    public static final Block SMOOTH_NYX_STAIRS = stone(new Stairs(SMOOTH_NYX), "smooth_nyx_stairs");
    public static final Block SMOOTH_WANDERLITE_STAIRS = stone(new Stairs(SMOOTH_WANDERLITE), "smooth_wanderlite_stairs");
    // ---------------------------------------------------------------- physicalities / logistics
    public static final Block GOO_BLOCK = stone(new Goo(false), "goo_block");
    public static final Block SLICKER = stone(new Goo(true), "slicker");
    public static final Block BALLOON_CASING = stone(new Plain(Material.CLOTH, MapColor.WHITE_STAINED_HARDENED_CLAY, SoundType.CLOTH, 1F), "balloon_casing");
    public static final BalloonShaft BALLOON_ENCASED_SHAFT = unlisted(new BalloonShaft());
    public static final Lodefocus LODEFOCUS = stone(new Lodefocus(), "lodefocus");
    public static final MeteorSpawner ASTEROID_BLOCK = stone(new MeteorSpawner(), "asteroid_block");

    // ---------------------------------------------------------------- items
    public static final Item WANDERLITE_CRYSTAL = item(new Item(), "wanderlite_crystal");
    public static final Item WANDERLITE_CUBE = item(new Item(), "wanderlite_cube");
    public static final Item WANDERLITE_MATRIX = item(new Item(), "wanderlite_matrix");
    public static final Item TRIODE = item(new Item(), "triode");
    public static final Item INCOMPLETE_HOSE_SPOOL = item(new Item().setMaxStackSize(1), "incomplete_hose_spool");
    public static final Item INCOMPLETE_TELESCOPING_MECHANISM = item(new Item().setMaxStackSize(1), "incomplete_telescoping_mechanism");
    public static final Item INCOMPLETE_WANDERWAND = item(new Item().setMaxStackSize(1), "incomplete_wanderwand");
    /** Clockwork's FLIGHT material: diamond-like armour that takes wanderlite crystals for repair */
    public static final ItemArmor.ArmorMaterial FLIGHT = EnumHelper.addArmorMaterial("CREATE_CLOCKWORK_FLIGHT", "create:aeronaut", 33,
            new int[]{3, 6, 8, 3}, 15, SoundEvents.ITEM_ARMOR_EQUIP_LEATHER, 2.0F);
    public static final Item AERONAUT_GOGGLES = item(new Aeronaut(EntityEquipmentSlot.HEAD), "aeronaut_goggles");
    public static final Item AERONAUT_JACKET = item(new Aeronaut(EntityEquipmentSlot.CHEST), "aeronaut_jacket");
    public static final Item AERONAUT_JUMPERS = item(new Aeronaut(EntityEquipmentSlot.LEGS), "aeronaut_jumpers");
    public static final Item AERONAUT_BOOTS = item(new Aeronaut(EntityEquipmentSlot.FEET), "aeronaut_boots");

    private static <T extends Block> T stone(T b, String name) {
        b.setRegistryName("create", name);
        b.setUnlocalizedName("create." + name);
        b.setCreativeTab(TAB);
        BLOCKS.add(b);
        return b;
    }

    private static <T extends Block> T unlisted(T b) { BLOCKS.add(b); return b; }

    private static Deco.TileSlab slab(String name) {
        Deco.TileSlab s = new Deco.TileSlab();
        return stone(s, name);
    }

    private static Item item(Item i, String name) {
        i.setRegistryName("create", name).setUnlocalizedName("create." + name).setCreativeTab(TAB);
        ITEMS.add(i);
        return i;
    }

    static void registerBlocks(RegistryEvent.Register<Block> event) {
        for (Block b : BLOCKS) event.getRegistry().register(b);
        CwParityMachines.registerBlocks(event);
        CwParityExtra.registerBlocks(event);
        GameRegistry.registerTileEntity(LodefocusTE.class, new net.minecraft.util.ResourceLocation("create", "cw_lodefocus"));
        GameRegistry.registerWorldGenerator(new Gen(), 20);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(CwParityMachines.Events.class);
    }

    static void registerItems(RegistryEvent.Register<Item> event) {
        for (Block b : BLOCKS) {
            if (b == BALLOON_ENCASED_SHAFT) continue;
            Item ib = b instanceof Deco.TileSlab ? new Deco.SlabItem(b) : new ItemBlock(b);
            event.getRegistry().register(ib.setRegistryName(b.getRegistryName()));
        }
        for (Item i : ITEMS) event.getRegistry().register(i);
        CwParityMachines.registerItems(event);
        CwParityExtra.registerItems(event);
        FLIGHT.setRepairItem(new ItemStack(WANDERLITE_CRYSTAL));
        OreDictionary.registerOre("gemWanderlite", WANDERLITE_CRYSTAL);
        OreDictionary.registerOre("oreWanderlite", WANDERLITE_END_ORE);
        OreDictionary.registerOre("oreWanderlite", WANDERLITE_NYX_ORE);
        OreDictionary.registerOre("blockWanderlite", WANDERLITE_BLOCK);
        recipes();
        GameRegistry.addSmelting(WANDERLITE_BLOCK, new ItemStack(SMOOTH_WANDERLITE), 0.1F);
        GameRegistry.addSmelting(NYX, new ItemStack(SMOOTH_NYX), 0.1F);
        GameRegistry.addSmelting(COBBLED_NYX, new ItemStack(NYX), 0.1F);
    }

    /** Clockwork's processing / sequenced recipes (crafting ones are JSON: assets/create/recipes/clockwork/parity_*) */
    static void recipes() {
        // crushing ores / charged nyx (Clockwork: crushing wheels, 350 ticks)
        MillingRecipes.instance.addRecipe("create:clockwork/wanderlite_end_ore", Ingredient.of(new ItemStack(WANDERLITE_END_ORE), false), 350,
                new Tuple<>(new ItemStack(WANDERLITE_CRYSTAL), 1F), new Tuple<>(new ItemStack(WANDERLITE_CRYSTAL), 0.75F), new Tuple<>(new ItemStack(Blocks.END_STONE), 0.125F));
        MillingRecipes.instance.addRecipe("create:clockwork/wanderlite_nyx_ore", Ingredient.of(new ItemStack(WANDERLITE_NYX_ORE), false), 350,
                new Tuple<>(new ItemStack(WANDERLITE_CRYSTAL), 1F), new Tuple<>(new ItemStack(WANDERLITE_CRYSTAL), 0.75F), new Tuple<>(new ItemStack(COBBLED_NYX), 0.125F));
        MillingRecipes.instance.addRecipe("create:clockwork/charged_nyx", Ingredient.of(new ItemStack(CHARGED_NYX), false), 350,
                new Tuple<>(new ItemStack(COBBLED_NYX), 1F), new Tuple<>(new ItemStack(WANDERLITE_CRYSTAL), 0.5F));
        // crystal -> (sandpaper) cube -> (press) matrix
        SandingRecipes.instance.addRecipe(new ItemStack(WANDERLITE_CRYSTAL), new ItemStack(WANDERLITE_CUBE));
        PressingRecipes.instance.addRecipe("create:clockwork/wanderlite_matrix", Ingredient.of(new ItemStack(WANDERLITE_CUBE), false), new ItemStack(WANDERLITE_MATRIX));
        ItemStack ironSheet = new ItemStack(ItemInit.INGREDIENT, 1, 24);   // iron sheet
        // Clockwork sequenced assemblies (their transitional items)
        SequencedRecipes.instance.addRecipe("create:clockwork/extendon_hose", Ingredient.of(new ItemStack(CwContent.DUCT), false), new ItemStack(INCOMPLETE_HOSE_SPOOL),
                ImmutableList.of(SequenceStep.deploying(new ItemStack(Items.DYE, 1, 2)), SequenceStep.deploying(new ItemStack(Items.DYE, 1, 2)),
                        SequenceStep.deploying(ironSheet), SequenceStep.pressing()), 5,
                new SequenceResult(new ItemStack(CwContent.EXTENDON_HOSE), 120F, new ItemStack(CwContent.DUCT), 8F, ironSheet.copy(), 5F));
        SequencedRecipes.instance.addRecipe("create:clockwork/universal_shaft_item", Ingredient.of(new ItemStack(BlockInit.SHAFT), false), new ItemStack(INCOMPLETE_TELESCOPING_MECHANISM),
                ImmutableList.of(SequenceStep.deploying(new ItemStack(Items.DYE, 1, 2)), SequenceStep.deploying(new ItemStack(Items.DYE, 1, 2)),
                        SequenceStep.deploying(ironSheet), SequenceStep.pressing()), 5,
                new SequenceResult(new ItemStack(CwParityMachines.UNIVERSAL_SHAFT_ITEM), 120F, new ItemStack(BlockInit.SHAFT), 8F, ironSheet.copy(), 5F));
        SequencedRecipes.instance.addRecipe("create:clockwork/wanderwand", Ingredient.of("ingotBrass"), new ItemStack(INCOMPLETE_WANDERWAND),
                ImmutableList.of(SequenceStep.deploying(Ingredient.of("nuggetIron")), SequenceStep.deploying(Ingredient.of("nuggetIron")), SequenceStep.pressing(),
                        SequenceStep.deploying(new ItemStack(WANDERLITE_MATRIX))), 1,
                new SequenceResult(new ItemStack(CwContent.WANDERWAND)));
    }

    // ================================================================ simple blocks
    public static class Plain extends Block {
        public Plain(Material m, MapColor c, SoundType st, float resistance) {
            super(m, c);
            this.setHardness(m == Material.CLOTH ? 0.8F : resistance >= 25 ? 4.0F : 1.5F).setResistance(resistance);
            this.setSoundType(st);
            if (m == Material.ROCK) this.setHarvestLevel("pickaxe", resistance >= 25 ? 2 : 0);
        }
    }

    public static class Glass extends Block {
        Glass() {
            super(Material.GLASS, MapColor.LIGHT_BLUE);
            this.setHardness(0.3F).setResistance(1.5F).setLightLevel(0.25F);
            this.setSoundType(SoundType.GLASS);
        }

        @Override
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.TRANSLUCENT; }

        @Override
        @SuppressWarnings("deprecation")
        public boolean isOpaqueCube(IBlockState s) { return false; }

        @Override
        @SuppressWarnings("deprecation")
        public boolean isFullCube(IBlockState s) { return false; }

        @Override
        @SuppressWarnings("deprecation")
        public boolean shouldSideBeRendered(IBlockState s, IBlockAccess w, BlockPos p, EnumFacing side) {
            return w.getBlockState(p.offset(side)).getBlock() != this && super.shouldSideBeRendered(s, w, p, side);
        }
    }

    /** Clockwork's WanderliteOreBlock: drops 1-2 crystals (fortune adds), a little xp */
    public static class Ore extends Block {
        Ore(MapColor c) {
            super(Material.ROCK, c);
            this.setHardness(4.0F).setResistance(9.0F);
            this.setSoundType(SoundType.STONE);
            this.setHarvestLevel("pickaxe", 2);
            this.setLightLevel(0.2F);
        }

        @Override
        public Item getItemDropped(IBlockState s, Random r, int fortune) { return WANDERLITE_CRYSTAL; }

        @Override
        public int quantityDropped(IBlockState s, int fortune, Random r) { return 1 + r.nextInt(2 + fortune); }

        @Override
        public int getExpDrop(IBlockState s, IBlockAccess w, BlockPos p, int fortune) { return 3 + new Random().nextInt(5); }
    }

    public static class Stairs extends BlockStairs {
        Stairs(Block base) {
            super(base.getDefaultState());
            this.useNeighborBrightness = true;
            this.setHarvestLevel("pickaxe", 0);
        }
    }

    /**
     * Block of Goo (honey-like: slows what walks in it, cuts jumps, slows falls along its sides) and the Slicker (the
     * other way round: almost no friction, like Clockwork's slicker coating on contraptions).
     */
    public static class Goo extends Block {
        final boolean slick;

        Goo(boolean slick) {
            super(slick ? Material.IRON : Material.CLAY, slick ? MapColor.CYAN : MapColor.LIGHT_BLUE);
            this.slick = slick;
            this.setHardness(slick ? 1.5F : 0.0F);
            this.setSoundType(SoundType.SLIME);
            if (slick) this.setDefaultSlipperiness(0.989F);
        }

        @Override
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.TRANSLUCENT; }

        @Override
        @SuppressWarnings("deprecation")
        public boolean isOpaqueCube(IBlockState s) { return false; }

        @Override
        @SuppressWarnings("deprecation")
        public boolean isFullCube(IBlockState s) { return this.slick; }

        @Nullable
        @Override
        @SuppressWarnings("deprecation")
        public AxisAlignedBB getCollisionBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) {
            return this.slick ? FULL_BLOCK_AABB : new AxisAlignedBB(1 / 16D, 0, 1 / 16D, 15 / 16D, 15 / 16D, 15 / 16D);
        }

        @Override
        public void onEntityCollidedWithBlock(World w, BlockPos p, IBlockState s, Entity e) {
            if (this.slick) return;
            e.motionX *= 0.4;
            e.motionZ *= 0.4;
            if (e.motionY < -0.08) { e.motionY = -0.05; e.fallDistance = 0; }      // honey: slides down the sides
            else if (e.motionY > 0) e.motionY *= 0.5;
        }

        @Override
        public void onFallenUpon(World w, BlockPos p, Entity e, float dist) {
            if (this.slick) super.onFallenUpon(w, p, e, dist);
            else e.fall(dist, 0.2F);
        }
    }

    /** Clockwork's balloon encased shaft: a shaft in a Balloon Casing (right-click a shaft with the casing) */
    public static class BalloonShaft extends BlockEncasedShaft {
        BalloonShaft() {
            super(false, "balloon_encased_shaft");
            this.setSoundType(SoundType.CLOTH);
        }

        @Override
        public ItemStack getPickBlock(IBlockState s, RayTraceResult t, World w, BlockPos p, EntityPlayer pl) {
            return t != null && t.sideHit != null && t.sideHit.getAxis() == s.getValue(AXIS) ? new ItemStack(BlockInit.SHAFT) : new ItemStack(BALLOON_CASING);
        }
    }

    /** BlockEncasedShaft.tryEncase hook (only called with Clockwork on) */
    @Nullable
    public static IBlockState balloonEncased(IBlockState s, ItemStack held) {
        if (s.getBlock() != BlockInit.SHAFT || held.isEmpty() || held.getItem() != Item.getItemFromBlock(BALLOON_CASING)) return null;
        return BALLOON_ENCASED_SHAFT.getDefaultState().withProperty(BlockEncasedShaft.AXIS, s.getValue(BlockEncasedShaft.AXIS));
    }

    // ================================================================ Lodefocus
    /**
     * Clockwork's Lodefocus: a wanderglass lens that holds a compass. 1.12 has no lodestones, so the compass points the way
     * a 1.12 compass does - to the world spawn. A Gyroscopic Sensor facing a Lodefocus with a compass in it reads the
     * heading (deg) between its facing and that point instead of a tilt (CwSensors hook), like Clockwork's rotation sensor.
     */
    public static class Lodefocus extends Glass implements net.minecraft.block.ITileEntityProvider {
        Lodefocus() { this.setLightLevel(1 / 15F); }

        @Nullable
        @Override
        public net.minecraft.tileentity.TileEntity createNewTileEntity(World w, int meta) { return new LodefocusTE(); }

        @Override
        public boolean onBlockActivated(World w, BlockPos pos, IBlockState s, EntityPlayer pl, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            net.minecraft.tileentity.TileEntity te0 = w.getTileEntity(pos);
            if (!(te0 instanceof LodefocusTE)) return false;
            LodefocusTE te = (LodefocusTE) te0;
            ItemStack held = pl.getHeldItem(hand);
            if (held.getItem() == Items.COMPASS && !te.compass) {
                if (!w.isRemote) { te.compass = true; te.sync(); if (!pl.capabilities.isCreativeMode) held.shrink(1); }
                return true;
            }
            if (held.isEmpty() && te.compass) {
                if (!w.isRemote) { te.compass = false; te.sync(); pl.inventory.placeItemBackInInventory(w, new ItemStack(Items.COMPASS)); }
                return true;
            }
            return false;
        }

        @Override
        public void breakBlock(World w, BlockPos pos, IBlockState s) {
            net.minecraft.tileentity.TileEntity te = w.getTileEntity(pos);
            if (te instanceof LodefocusTE && ((LodefocusTE) te).compass) spawnAsEntity(w, pos, new ItemStack(Items.COMPASS));
            super.breakBlock(w, pos, s);
        }
    }

    public static class LodefocusTE extends nl.melonstudios.create.legacyplus.LPTileBase {
        public boolean compass;

        @Override
        protected void save(net.minecraft.nbt.NBTTagCompound t) { t.setBoolean("Compass", this.compass); }

        @Override
        protected void load(net.minecraft.nbt.NBTTagCompound t) { this.compass = t.getBoolean("Compass"); }
    }

    /** CwSensors hook: the heading from `facing` (world direction) to the world spawn, -180..180 deg, if a lodefocus with a compass is in front */
    static double lodefocusHeading(World w, BlockPos sensor, EnumFacing f, double fx, double fz, double atX, double atZ) {
        net.minecraft.tileentity.TileEntity te = w.getTileEntity(sensor.offset(f));
        if (!(te instanceof LodefocusTE) || !((LodefocusTE) te).compass) return Double.NaN;
        BlockPos sp = w.getSpawnPoint();
        double tx = sp.getX() + 0.5 - atX, tz = sp.getZ() + 0.5 - atZ;
        double a = Math.toDegrees(Math.atan2(tz, tx) - Math.atan2(fz, fx));
        return MathHelper.wrapDegrees(a);
    }

    // ================================================================ meteors
    /**
     * Clockwork's Debug Meteor Spawner (creative): placed, it calls down a meteor nearby. VS1 cannot spawn a falling
     * ship from code the way Clockwork's MeteorStorm does, so the meteor arrives as its impact: a blast, then
     * Clockwork's metaball blob of nyx with charged nyx and wanderlite ore in it (MeteorGenerator), sitting in the crater.
     */
    public static class MeteorSpawner extends Block {
        MeteorSpawner() {
            super(Material.ROCK, MapColor.BLACK);
            this.setHardness(1.0F);
            this.setCreativeTab(CreativeTabs.MISC);
        }

        @Override
        public void onBlockAdded(World w, BlockPos pos, IBlockState s) {
            if (w.isRemote) return;
            w.setBlockToAir(pos);
            Random r = w.rand;
            BlockPos at = w.getTopSolidOrLiquidBlock(pos.add(r.nextInt(25) - 12, 0, r.nextInt(25) - 12));
            impact(w, at, r, true);
        }
    }

    static void impact(World w, BlockPos ground, Random r, boolean blast) {
        if (blast) {
            w.createExplosion(null, ground.getX() + 0.5, ground.getY(), ground.getZ() + 0.5, 5.0F, true);
            for (int i = 0; i < 6; i++) w.playSound(null, ground, SoundEvents.ENTITY_LIGHTNING_THUNDER, net.minecraft.util.SoundCategory.WEATHER, 4F, 0.6F);
        }
        meteor(w, ground.down(1), r, 3 + r.nextInt(3), 2 + r.nextInt(3));
    }

    /** Clockwork MeteorGenerator: metaballs around the centre; ore deep inside, charged nyx near the skin, nyx elsewhere */
    static void meteor(World w, BlockPos centre, Random r, int maxDist, int balls) {
        List<BlockPos> bs = new ArrayList<>();
        bs.add(centre);
        for (int i = 1; i < balls; i++) bs.add(centre.add(r.nextInt(maxDist * 2 + 1) - maxDist, r.nextInt(maxDist + 1) - maxDist / 2, r.nextInt(maxDist * 2 + 1) - maxDist));
        double t = 0.08 + r.nextDouble() * 0.02;
        int reach = maxDist + 4;
        for (BlockPos p : BlockPos.getAllInBoxMutable(centre.add(-reach, -reach, -reach), centre.add(reach, reach, reach))) {
            double mb = 0;
            for (BlockPos b : bs) mb += 1.0 / Math.max(1, p.distanceSq(b));
            if (mb <= t) continue;
            double n = r.nextDouble();
            IBlockState st = mb > t * 2.2 && n < 0.35 ? WANDERLITE_NYX_ORE.getDefaultState() : mb <= t * 1.25 && n < 0.3 ? CHARGED_NYX.getDefaultState() : NYX.getDefaultState();
            if (w.getBlockState(p).getBlock() != Blocks.BEDROCK) w.setBlockState(p.toImmutable(), st, 2);
        }
    }

    static final class Gen implements IWorldGenerator {
        @Override
        public void generate(Random r, int cx, int cz, World w, IChunkGenerator gen, IChunkProvider prov) {
            int dim = w.provider.getDimension();
            if (dim == 1 && Cfg.endOreVeins > 0) {
                for (int i = 0; i < Cfg.endOreVeins; i++) {
                    BlockPos p = new BlockPos(cx * 16 + 8 + r.nextInt(16), 20 + r.nextInt(60), cz * 16 + 8 + r.nextInt(16));
                    new net.minecraft.world.gen.feature.WorldGenMinable(WANDERLITE_END_ORE.getDefaultState(), 5,
                            s -> s != null && s.getBlock() == Blocks.END_STONE).generate(w, r, p);
                }
            } else if (dim == 0 && Cfg.meteorChunkChance > 0 && r.nextInt(Cfg.meteorChunkChance) == 0) {
                // centred in the populated 16x16 window (+8..+24) so the crater (+-6) never loads a neighbour chunk
                BlockPos top = w.getTopSolidOrLiquidBlock(new BlockPos(cx * 16 + 15 + r.nextInt(3), 0, cz * 16 + 15 + r.nextInt(3)));
                if (top.getY() < 50 || w.getBlockState(top.down()).getMaterial().isLiquid()) return;
                // an old crater: a bowl dug out, the meteor half buried in it (no blast during worldgen)
                for (BlockPos p : BlockPos.getAllInBoxMutable(top.add(-5, -2, -5), top.add(5, 3, 5))) {
                    double dx = p.getX() - top.getX(), dy = p.getY() - (top.getY() + 3), dz = p.getZ() - top.getZ();
                    if (dx * dx + dy * dy * 2 + dz * dz < 30 && w.getBlockState(p).getBlock() != Blocks.BEDROCK) w.setBlockState(p.toImmutable(), Blocks.AIR.getDefaultState(), 2);
                }
                meteor(w, top.down(1), r, 2, 2 + r.nextInt(2));
            }
        }
    }

    // ================================================================ Aeronaut flight suit
    /**
     * Clockwork's flight suit (FLIGHT material: 3/6/8/3, toughness 2, enchantability 15, wanderlite repair). Full set:
     * no fall damage up to 6 blocks plus slow-fall in thin air above y 160 (our stand-in for Clockwork's gas breathing /
     * altitude kit). Goggles show the ship you stand on or look at: mass, speed and height (CwParityClient HUD), like
     * Clockwork's lens readout.
     */
    public static class Aeronaut extends ItemArmor {
        Aeronaut(EntityEquipmentSlot slot) { super(FLIGHT, 0, slot); }

        @Override
        public String getArmorTexture(ItemStack s, Entity e, EntityEquipmentSlot slot, String type) {
            return "create:textures/models/armor/aeronaut_layer_" + (slot == EntityEquipmentSlot.LEGS ? 2 : 1) + ".png";
        }

        static boolean fullSet(EntityLivingBase e) {
            for (EntityEquipmentSlot s : new EntityEquipmentSlot[]{EntityEquipmentSlot.HEAD, EntityEquipmentSlot.CHEST, EntityEquipmentSlot.LEGS, EntityEquipmentSlot.FEET})
                if (!(e.getItemStackFromSlot(s).getItem() instanceof Aeronaut)) return false;
            return true;
        }
    }
}
