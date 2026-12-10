package nl.melonstudios.create.palette;

import com.melonstudios.melonlib.recipe.Ingredient;
import net.minecraft.block.Block;
import net.minecraft.block.BlockStairs;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.IStringSerializable;
import net.minecraft.util.NonNullList;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.CreateLegacy;
import nl.melonstudios.create.bitsnbobs.Deco;
import nl.melonstudios.create.block.deco.BlockOrestone;
import nl.melonstudios.create.block.state.EnumOrestoneVariant;
import nl.melonstudios.create.init.BlockInit;
import nl.melonstudios.create.init.ItemInit;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/**
 * Create 6's stone palette (AllPaletteBlocks / PaletteBlockPattern): cut, polished cut, cut bricks and small bricks with
 * slabs, stairs and walls for every stone, plus cut / layered / pillar for andesite, diorite and granite (the Create
 * stones already had those). Full blocks are one block id per pattern with the stone as metadata; textures are ours.
 */
@Mod.EventBusSubscriber(modid = "create")
public final class Palette6 {
    private Palette6() { }

    private static final CreativeTabs TAB = ItemInit.TAB_CREATE_DECORATIONS;
    private static final List<Block> BLOCKS = new ArrayList<>();
    private static final List<Item> ITEMS = new ArrayList<>();

    /** the vanilla stones that had no Create palette in this port */
    public enum Vanilla implements IStringSerializable {
        ANDESITE, DIORITE, GRANITE;
        @Override public String getName() { return this.name().toLowerCase(Locale.ROOT); }
    }

    public static final PropertyEnum<Vanilla> VSTONE = PropertyEnum.create("stone", Vanilla.class);
    public static final PropertyEnum<EnumFacing.Axis> AXIS = PropertyEnum.create("axis", EnumFacing.Axis.class);

    /** shape patterns: lang key / registry prefix (%s = stone) */
    public enum Pattern {
        CUT("cut_%s", "cut_%s"), POLISHED_CUT("polished_cut_%s", "polished_cut_%s"),
        CUT_BRICK("cut_%s_bricks", "cut_%s_brick"), SMALL_BRICK("small_%s_bricks", "small_%s_brick");
        public final String full, shape;
        Pattern(String full, String shape) { this.full = full; this.shape = shape; }
    }

    // ---- full blocks
    public static class Stone extends Block {
        public Stone() {
            super(Material.ROCK);
            this.setHardness(1.5F);
            this.setResistance(6.0F);
            this.setSoundType(SoundType.STONE);
            this.setHarvestLevel("pickaxe", 0);
        }

        @Override protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, Deco.STONE); }
        @Override public IBlockState getStateFromMeta(int m) { return this.getDefaultState().withProperty(Deco.STONE, Deco.Stone.values()[Math.min(m, Deco.Stone.values().length - 1)]); }
        @Override public int getMetaFromState(IBlockState s) { return s.getValue(Deco.STONE).ordinal(); }
        @Override public int damageDropped(IBlockState s) { return this.getMetaFromState(s); }
        @Override public void getSubBlocks(CreativeTabs tab, NonNullList<ItemStack> items) { for (Deco.Stone s : Deco.Stone.values()) items.add(new ItemStack(this, 1, s.ordinal())); }
    }

    public static class VStone extends Block {
        public VStone() {
            super(Material.ROCK);
            this.setHardness(1.5F);
            this.setResistance(6.0F);
            this.setSoundType(SoundType.STONE);
            this.setHarvestLevel("pickaxe", 0);
        }

        @Override protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, VSTONE); }
        @Override public IBlockState getStateFromMeta(int m) { return this.getDefaultState().withProperty(VSTONE, Vanilla.values()[Math.min(m, 2)]); }
        @Override public int getMetaFromState(IBlockState s) { return s.getValue(VSTONE).ordinal(); }
        @Override public int damageDropped(IBlockState s) { return this.getMetaFromState(s); }
        @Override public void getSubBlocks(CreativeTabs tab, NonNullList<ItemStack> items) { for (Vanilla s : Vanilla.values()) items.add(new ItemStack(this, 1, s.ordinal())); }
    }

    /** andesite / diorite / granite pillars: stone + axis in the metadata (3 x 3) */
    public static class VPillar extends VStone {
        @Override protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, VSTONE, AXIS); }
        @Override public IBlockState getStateFromMeta(int m) {
            return this.getDefaultState().withProperty(VSTONE, Vanilla.values()[Math.min(m / 3, 2)]).withProperty(AXIS, EnumFacing.Axis.values()[m % 3]);
        }
        @Override public int getMetaFromState(IBlockState s) { return s.getValue(VSTONE).ordinal() * 3 + s.getValue(AXIS).ordinal(); }
        @Override public int damageDropped(IBlockState s) { return s.getValue(VSTONE).ordinal(); }
        @Override public IBlockState getStateForPlacement(World w, BlockPos p, EnumFacing side, float x, float y, float z, int meta, EntityLivingBase placer) {
            return this.getDefaultState().withProperty(VSTONE, Vanilla.values()[Math.min(meta, 2)]).withProperty(AXIS, side.getAxis());
        }
        @Override public ItemStack getPickBlock(IBlockState s, net.minecraft.util.math.RayTraceResult t, World w, BlockPos p, net.minecraft.entity.player.EntityPlayer pl) {
            return new ItemStack(this, 1, s.getValue(VSTONE).ordinal());
        }
    }

    public static class MetaItem extends ItemBlock {
        private final Function<Integer, String> name;
        public MetaItem(Block b, Function<Integer, String> name) { super(b); this.name = name; this.setHasSubtypes(true); }
        @Override public int getMetadata(int damage) { return damage; }
        @Override public String getUnlocalizedName(ItemStack stack) { return "tile.create." + this.name.apply(stack.getMetadata()); }
    }

    public static class Stairs extends BlockStairs {
        public Stairs(IBlockState base) { super(base); this.useNeighborBrightness = true; this.setHarvestLevel("pickaxe", 0); }
    }

    public static final Stone CUT_BRICKS = named(new Stone(), "palette_cut_bricks");
    public static final Stone POLISHED_CUT = named(new Stone(), "palette_polished_cut");
    public static final Stone SMALL_BRICKS = named(new Stone(), "palette_small_bricks");
    public static final VStone VCUT = named(new VStone(), "palette_cut");
    public static final VStone VLAYERED = named(new VStone(), "palette_layered");
    public static final VPillar VPILLAR = named(new VPillar(), "palette_pillar");
    /** [pattern][stone][0 stairs, 1 slab, 2 wall] */
    public static final Block[][][] SHAPES = new Block[Pattern.values().length][Deco.Stone.values().length][3];

    private static <T extends Block> T named(T b, String name) {
        b.setRegistryName("create", name);
        b.setUnlocalizedName("create." + name);
        b.setCreativeTab(TAB);
        return b;
    }

    @SuppressWarnings("deprecation")
    public static IBlockState full(Pattern p, Deco.Stone s) {
        switch (p) {
            case CUT_BRICK: return CUT_BRICKS.getStateFromMeta(s.ordinal());
            case POLISHED_CUT: return POLISHED_CUT.getStateFromMeta(s.ordinal());
            case SMALL_BRICK: return SMALL_BRICKS.getStateFromMeta(s.ordinal());
            default:
                Vanilla v = vanilla(s);
                return v != null ? VCUT.getStateFromMeta(v.ordinal()) : BlockInit.ORESTONE_CUT.getDefaultState().withProperty(BlockOrestone.VARIANT, orestone(s));
        }
    }

    public static ItemStack fullStack(Pattern p, Deco.Stone s) {
        IBlockState st = full(p, s);
        return new ItemStack(st.getBlock(), 1, st.getBlock().damageDropped(st));
    }

    public static Vanilla vanilla(Deco.Stone s) {
        switch (s) { case ANDESITE: return Vanilla.ANDESITE; case DIORITE: return Vanilla.DIORITE; case GRANITE: return Vanilla.GRANITE; default: return null; }
    }

    public static EnumOrestoneVariant orestone(Deco.Stone s) { return EnumOrestoneVariant.valueOf(s.name()); }

    static {
        for (Pattern p : Pattern.values()) {
            for (Deco.Stone s : Deco.Stone.values()) {
                String pre = String.format(p.shape, s.getName());
                Block[] b = SHAPES[p.ordinal()][s.ordinal()];
                b[0] = named(new Stairs(full(p, s)), pre + "_stairs");
                b[1] = named(new Deco.TileSlab(), pre + "_slab");
                b[2] = named(new Deco.TileWall(), pre + "_wall");
            }
        }
        Deco.Stone[] st = Deco.Stone.values();
        add(CUT_BRICKS, m -> String.format(Pattern.CUT_BRICK.full, st[Math.min(m, st.length - 1)].getName()));
        add(POLISHED_CUT, m -> String.format(Pattern.POLISHED_CUT.full, st[Math.min(m, st.length - 1)].getName()));
        add(SMALL_BRICKS, m -> String.format(Pattern.SMALL_BRICK.full, st[Math.min(m, st.length - 1)].getName()));
        add(VCUT, m -> "cut_" + Vanilla.values()[Math.min(m, 2)].getName());
        add(VLAYERED, m -> "layered_" + Vanilla.values()[Math.min(m, 2)].getName());
        add(VPILLAR, m -> Vanilla.values()[Math.min(m, 2)].getName() + "_pillar");
        for (Block[][] perStone : SHAPES) for (Block[] b : perStone) {
            BLOCKS.add(b[0]); ITEMS.add(new ItemBlock(b[0]).setRegistryName(b[0].getRegistryName()));
            BLOCKS.add(b[1]); ITEMS.add(new Deco.SlabItem(b[1]).setRegistryName(b[1].getRegistryName()));
            BLOCKS.add(b[2]); ITEMS.add(new ItemBlock(b[2]).setRegistryName(b[2].getRegistryName()));
        }
    }

    private static void add(Block b, Function<Integer, String> name) {
        BLOCKS.add(b);
        ITEMS.add(new MetaItem(b, name).setRegistryName(b.getRegistryName()));
    }

    @SubscribeEvent
    public static void registerBlocks(RegistryEvent.Register<Block> event) { for (Block b : BLOCKS) event.getRegistry().register(b); }

    @SubscribeEvent
    public static void registerItems(RegistryEvent.Register<Item> event) { for (Item i : ITEMS) event.getRegistry().register(i); }

    /** Create's stonecutting on 1.12 = the mechanical saw: stone -> each full palette block */
    public static void cutting(nl.melonstudios.create.recipe.server.CuttingRecipes recipes) {
        for (Deco.Stone s : Deco.Stone.values()) {
            String n = s.getName(), ore = "stone" + Character.toUpperCase(n.charAt(0)) + n.substring(1);
            for (Pattern p : Pattern.values()) {
                if (p == Pattern.CUT && vanilla(s) == null) continue;   // Create stones: cut already registered
                recipes.addRecipe("create:palette6/" + String.format(p.full, n), Ingredient.of(ore), fullStack(p, s), 300);
            }
            Vanilla v = vanilla(s);
            if (v != null) {
                recipes.addRecipe("create:palette6/layered_" + n, Ingredient.of(ore), new ItemStack(VLAYERED, 1, v.ordinal()), 300);
                recipes.addRecipe("create:palette6/" + n + "_pillar", Ingredient.of(ore), new ItemStack(VPILLAR, 1, v.ordinal()), 300);
            }
        }
    }

    @Mod.EventBusSubscriber(value = Side.CLIENT, modid = "create")
    @SideOnly(Side.CLIENT)
    public static final class Client {
        @SubscribeEvent
        public static void models(net.minecraftforge.client.event.ModelRegistryEvent e) {
            Deco.Stone[] st = Deco.Stone.values();
            for (Deco.Stone s : st) {
                CreateLegacy.proxy.setItemModel(Item.getItemFromBlock(CUT_BRICKS), s.ordinal(), String.format(Pattern.CUT_BRICK.full, s.getName()));
                CreateLegacy.proxy.setItemModel(Item.getItemFromBlock(POLISHED_CUT), s.ordinal(), String.format(Pattern.POLISHED_CUT.full, s.getName()));
                CreateLegacy.proxy.setItemModel(Item.getItemFromBlock(SMALL_BRICKS), s.ordinal(), String.format(Pattern.SMALL_BRICK.full, s.getName()));
            }
            for (Vanilla v : Vanilla.values()) {
                CreateLegacy.proxy.setItemModel(Item.getItemFromBlock(VCUT), v.ordinal(), "cut_" + v.getName());
                CreateLegacy.proxy.setItemModel(Item.getItemFromBlock(VLAYERED), v.ordinal(), "layered_" + v.getName());
                CreateLegacy.proxy.setItemModel(Item.getItemFromBlock(VPILLAR), v.ordinal(), v.getName() + "_pillar");
            }
            for (Block[][] perStone : SHAPES) for (Block[] b : perStone) for (Block x : b) CreateLegacy.proxy.setItemModel(Item.getItemFromBlock(x));
        }
    }
}
