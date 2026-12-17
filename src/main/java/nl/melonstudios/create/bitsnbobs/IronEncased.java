package nl.melonstudios.create.bitsnbobs;

import com.melonstudios.melonlib.misc.BlockStateProperties;
import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.world.World;
import nl.melonstudios.create.block.BlockCasing;
import nl.melonstudios.create.block.BlockCogwheel;
import nl.melonstudios.create.block.BlockEncasedCogwheel;
import nl.melonstudios.create.block.BlockEncasedShaft;
import nl.melonstudios.create.block.BlockPistonPole;
import nl.melonstudios.create.init.BlockInit;
import nl.melonstudios.create.kinetics.contraption.IWrenchable;

import javax.annotation.Nullable;
import java.util.Random;

/**
 * Bits 'n' Bobs industrial-iron / weathered-iron encased shafts, cogwheels and flanged cogwheels, and the encased piston
 * extension poles (andesite / brass / industrial iron / weathered iron). Right-click a shaft, cog or pole with the casing
 * (a block of industrial or weathered iron, or Create's andesite / brass casing for poles); sneak-wrench takes it off.
 * Encased poles stay in the world as a casing: a piston that extends takes the pole out of it (EMPTY) and puts it back
 * when it retracts, like BnB's PistonContraptionMixin. Based on Create: Bits 'n' Bobs by Industrialists of Create (MIT):
 * BnbEncasedBlockLists, EncasedPistonExtensionPoleBlock. Art: tools/gen_parity_core.py (ours).
 */
public final class IronEncased {
    private IronEncased() { }

    public static final PropertyBool EMPTY = PropertyBool.create("empty");

    /** the casing material: what is held to encase, and what a sneak-wrench gives back */
    public enum Metal {
        INDUSTRIAL_IRON, WEATHERED_IRON;

        ItemStack casing() { return new ItemStack(this == INDUSTRIAL_IRON ? BlockInit.INDUSTRIAL_IRON_BLOCK : BlockInit.WEATHERED_IRON_BLOCK); }

        @Nullable
        static Metal of(ItemStack held) {
            if (held.isEmpty() || !(held.getItem() instanceof ItemBlock)) return null;
            Block b = ((ItemBlock) held.getItem()).getBlock();
            return b == BlockInit.INDUSTRIAL_IRON_BLOCK ? INDUSTRIAL_IRON : b == BlockInit.WEATHERED_IRON_BLOCK ? WEATHERED_IRON : null;
        }
    }

    public static final Shaft INDUSTRIAL_IRON_ENCASED_SHAFT = new Shaft(Metal.INDUSTRIAL_IRON, "industrial_iron_encased_shaft");
    public static final Shaft WEATHERED_IRON_ENCASED_SHAFT = new Shaft(Metal.WEATHERED_IRON, "weathered_iron_encased_shaft");
    public static final Cog INDUSTRIAL_IRON_ENCASED_COGWHEEL = new Cog(Metal.INDUSTRIAL_IRON, false, "industrial_iron_encased_cogwheel");
    public static final Cog INDUSTRIAL_IRON_ENCASED_LARGE_COGWHEEL = new Cog(Metal.INDUSTRIAL_IRON, true, "industrial_iron_encased_large_cogwheel");
    public static final Cog WEATHERED_IRON_ENCASED_COGWHEEL = new Cog(Metal.WEATHERED_IRON, false, "weathered_iron_encased_cogwheel");
    public static final Cog WEATHERED_IRON_ENCASED_LARGE_COGWHEEL = new Cog(Metal.WEATHERED_IRON, true, "weathered_iron_encased_large_cogwheel");
    public static final Flanged INDUSTRIAL_IRON_ENCASED_FLANGED = new Flanged(Metal.INDUSTRIAL_IRON, false, "industrial_iron_encased_flanged_cogwheel");
    public static final Flanged INDUSTRIAL_IRON_ENCASED_LARGE_FLANGED = new Flanged(Metal.INDUSTRIAL_IRON, true, "industrial_iron_encased_large_flanged_cogwheel");
    public static final Flanged WEATHERED_IRON_ENCASED_FLANGED = new Flanged(Metal.WEATHERED_IRON, false, "weathered_iron_encased_flanged_cogwheel");
    public static final Flanged WEATHERED_IRON_ENCASED_LARGE_FLANGED = new Flanged(Metal.WEATHERED_IRON, true, "weathered_iron_encased_large_flanged_cogwheel");
    public static final Pole ANDESITE_POLE = new Pole("andesite_encased_piston_extension_pole");
    public static final Pole BRASS_POLE = new Pole("brass_encased_piston_extension_pole");
    public static final Pole INDUSTRIAL_IRON_POLE = new Pole("industrial_iron_encased_piston_extension_pole");
    public static final Pole WEATHERED_IRON_POLE = new Pole("weathered_iron_encased_piston_extension_pole");

    static final Block[] ALL = {INDUSTRIAL_IRON_ENCASED_SHAFT, WEATHERED_IRON_ENCASED_SHAFT, INDUSTRIAL_IRON_ENCASED_COGWHEEL,
            INDUSTRIAL_IRON_ENCASED_LARGE_COGWHEEL, WEATHERED_IRON_ENCASED_COGWHEEL, WEATHERED_IRON_ENCASED_LARGE_COGWHEEL,
            INDUSTRIAL_IRON_ENCASED_FLANGED, INDUSTRIAL_IRON_ENCASED_LARGE_FLANGED, WEATHERED_IRON_ENCASED_FLANGED, WEATHERED_IRON_ENCASED_LARGE_FLANGED,
            ANDESITE_POLE, BRASS_POLE, INDUSTRIAL_IRON_POLE, WEATHERED_IRON_POLE};

    /** BlockEncasedShaft.tryEncase hook: the iron casing for a shaft / cog / flanged cog in `s`, or null */
    @Nullable
    public static IBlockState encased(World w, BlockPos pos, IBlockState s, ItemStack held) {
        Metal m = Metal.of(held);
        if (m == null) return null;
        boolean ind = m == Metal.INDUSTRIAL_IRON;
        if (s.getBlock() == BlockInit.SHAFT)
            return (ind ? INDUSTRIAL_IRON_ENCASED_SHAFT : WEATHERED_IRON_ENCASED_SHAFT).getDefaultState().withProperty(BlockEncasedShaft.AXIS, s.getValue(BlockEncasedShaft.AXIS));
        if (s.getBlock() instanceof IFlangedCog) {
            IBlockState e = EncasedFlangedCog.getEncasedState(w, pos, s, false);
            boolean large = ((BlockFlangedCog) s.getBlock()).isLargeCog();
            return copyAll(e, (ind ? (large ? INDUSTRIAL_IRON_ENCASED_LARGE_FLANGED : INDUSTRIAL_IRON_ENCASED_FLANGED)
                    : (large ? WEATHERED_IRON_ENCASED_LARGE_FLANGED : WEATHERED_IRON_ENCASED_FLANGED)).getDefaultState());
        }
        if (s.getBlock() instanceof BlockCogwheel) {
            IBlockState e = BlockEncasedCogwheel.getEncasedState(w, pos, s, false);
            boolean large = ((BlockCogwheel) s.getBlock()).isLarge;
            return copyAll(e, (ind ? (large ? INDUSTRIAL_IRON_ENCASED_LARGE_COGWHEEL : INDUSTRIAL_IRON_ENCASED_COGWHEEL)
                    : (large ? WEATHERED_IRON_ENCASED_LARGE_COGWHEEL : WEATHERED_IRON_ENCASED_COGWHEEL)).getDefaultState());
        }
        return null;
    }

    private static IBlockState copyAll(IBlockState from, IBlockState to) {
        for (IProperty<?> p : from.getPropertyKeys()) to = copy(to, from, p);
        return to;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static IBlockState copy(IBlockState to, IBlockState from, IProperty p) {
        return to.getPropertyKeys().contains(p) ? to.withProperty(p, from.getValue(p)) : to;
    }

    private static void placeSound(World w, BlockPos pos, IBlockState s) {
        SoundType st = s.getBlock().getSoundType(s, w, pos, null);
        w.playSound(null, pos, st.getPlaceSound(), SoundCategory.BLOCKS, (st.getVolume() + 1) / 2F, st.getPitch() * 0.8F);
    }

    public static class Shaft extends BlockEncasedShaft {
        final Metal metal;

        Shaft(Metal m, String name) {
            super(false, name);
            this.metal = m;
            this.setSoundType(SoundType.METAL);
        }

        @Override
        public ItemStack getPickBlock(IBlockState s, RayTraceResult t, World w, BlockPos p, EntityPlayer pl) {
            return t != null && t.sideHit != null && t.sideHit.getAxis() == s.getValue(AXIS) ? new ItemStack(BlockInit.SHAFT) : this.metal.casing();
        }
    }

    public static class Cog extends BlockEncasedCogwheel {
        final Metal metal;

        Cog(Metal m, boolean large, String name) {
            super(false, large, name);
            this.metal = m;
            this.blockSoundType = SoundType.METAL;
        }

        @Override
        public ItemStack getPickBlock(IBlockState s, RayTraceResult t, World w, BlockPos p, EntityPlayer pl) {
            if (t != null && t.sideHit != null && t.sideHit.getAxis() != s.getValue(AXIS)) return super.getPickBlock(s, t, w, p, pl);
            return this.metal.casing();
        }
    }

    public static class Flanged extends EncasedFlangedCog {
        final Metal metal;

        Flanged(Metal m, boolean large, String name) {
            super(false, large, name);
            this.metal = m;
            this.blockSoundType = SoundType.METAL;
        }

        @Override
        public ItemStack getPickBlock(IBlockState s, RayTraceResult t, World w, BlockPos p, EntityPlayer pl) {
            if (t != null && t.sideHit != null && t.sideHit.getAxis() != s.getValue(AXIS)) return super.getPickBlock(s, t, w, p, pl);
            return this.metal.casing();
        }
    }

    // ------------------------------------------------------------------ encased piston extension poles

    /** the pole block for this casing item, or null */
    @Nullable
    static Pole poleFor(ItemStack held) {
        Metal m = Metal.of(held);
        if (m != null) return m == Metal.INDUSTRIAL_IRON ? INDUSTRIAL_IRON_POLE : WEATHERED_IRON_POLE;
        Boolean brass = BlockEncasedShaft.casingKind(held);
        return brass == null ? null : brass ? BRASS_POLE : ANDESITE_POLE;
    }

    /** BlockPistonPole right-click: encase it */
    public static boolean tryEncasePole(World w, BlockPos pos, IBlockState s, ItemStack held) {
        Pole p = poleFor(held);
        if (p == null) return false;
        if (!w.isRemote) {
            IBlockState to = p.getDefaultState().withProperty(BlockPistonPole.AXIS, s.getValue(BlockPistonPole.AXIS));
            w.setBlockState(pos, to, 3);
            placeSound(w, pos, to);
        }
        return true;
    }

    /** a pole a piston can use: a plain pole, or a filled encased one, on this axis */
    public static boolean isPole(IBlockState s, EnumFacing.Axis axis) {
        if (s.getBlock() == BlockInit.PISTON_POLE) return s.getValue(BlockPistonPole.AXIS) == axis;
        return s.getBlock() instanceof Pole && s.getValue(BlockPistonPole.AXIS) == axis && !s.getValue(EMPTY);
    }

    /** the piston takes its poles: an encased one keeps its casing (EMPTY), a plain one goes */
    public static void takePole(World w, BlockPos pos) {
        IBlockState s = w.getBlockState(pos);
        if (s.getBlock() instanceof Pole) w.setBlockState(pos, s.withProperty(EMPTY, true), 2);
        else w.setBlockState(pos, net.minecraft.init.Blocks.AIR.getDefaultState());
    }

    /** the piston puts a pole back: into an empty casing on that axis if there is one */
    public static void putPole(World w, BlockPos pos, EnumFacing.Axis axis) {
        IBlockState s = w.getBlockState(pos);
        if (s.getBlock() instanceof Pole && s.getValue(BlockPistonPole.AXIS) == axis) w.setBlockState(pos, s.withProperty(EMPTY, false), 2);
        else w.setBlockState(pos, BlockInit.PISTON_POLE.getDefaultState().withProperty(BlockPistonPole.AXIS, axis));
    }

    public static class Pole extends Block implements IWrenchable {
        Pole(String name) {
            super(Material.ROCK);
            this.setRegistryName("create", name);
            this.setUnlocalizedName("create." + name);
            this.setHardness(1.5F).setResistance(6.0F);
            this.setSoundType(name.startsWith("andesite") || name.startsWith("brass") ? SoundType.WOOD : SoundType.METAL);
            this.setHarvestLevel("pickaxe", 0);
            this.setDefaultState(this.blockState.getBaseState().withProperty(BlockPistonPole.AXIS, EnumFacing.Axis.Y).withProperty(EMPTY, false));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, BlockPistonPole.AXIS, EMPTY); }

        @Override
        public IBlockState getStateFromMeta(int meta) {
            return this.getDefaultState().withProperty(BlockPistonPole.AXIS, EnumFacing.Axis.values()[(meta & 3) % 3]).withProperty(EMPTY, (meta & 4) != 0);
        }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(BlockPistonPole.AXIS).ordinal() | (s.getValue(EMPTY) ? 4 : 0); }

        ItemStack casing() {
            if (this == INDUSTRIAL_IRON_POLE) return Metal.INDUSTRIAL_IRON.casing();
            if (this == WEATHERED_IRON_POLE) return Metal.WEATHERED_IRON.casing();
            return new ItemStack(BlockInit.CASING, 1, (this == BRASS_POLE ? BlockCasing.Variant.BRASS : BlockCasing.Variant.ANDESITE).getID());
        }

        @Override
        public boolean onBlockActivated(World w, BlockPos pos, IBlockState s, EntityPlayer pl, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            ItemStack held = pl.getHeldItem(hand);
            // BnB: an empty casing takes a pole by hand
            if (s.getValue(EMPTY) && held.getItem() == Item.getItemFromBlock(BlockInit.PISTON_POLE)) {
                if (!w.isRemote) {
                    w.setBlockState(pos, s.withProperty(EMPTY, false), 3);
                    if (!pl.capabilities.isCreativeMode) held.shrink(1);
                }
                return true;
            }
            return false;
        }

        @Override
        public boolean onWrenched(World w, BlockPos pos, IBlockState s, EnumFacing side, float hx, float hy, float hz) { return false; }

        @Override
        public boolean onSneakWrenched(World w, BlockPos pos, IBlockState s, EntityPlayer pl) {
            if (w.isRemote) return true;
            w.playEvent(2001, pos, Block.getStateId(s));
            if (s.getValue(EMPTY)) w.setBlockToAir(pos);
            else w.setBlockState(pos, BlockInit.PISTON_POLE.getDefaultState().withProperty(BlockPistonPole.AXIS, s.getValue(BlockPistonPole.AXIS)), 3);
            if (!pl.capabilities.isCreativeMode) pl.inventory.placeItemBackInInventory(w, this.casing());
            return true;
        }

        @Override
        public void getDrops(net.minecraft.util.NonNullList<ItemStack> drops, net.minecraft.world.IBlockAccess w, BlockPos pos, IBlockState s, int fortune) {
            drops.add(this.casing());
            if (!s.getValue(EMPTY)) drops.add(new ItemStack(BlockInit.PISTON_POLE));
        }

        @Override
        public ItemStack getPickBlock(IBlockState s, RayTraceResult t, World w, BlockPos p, EntityPlayer pl) { return this.casing(); }

        @Override
        public Item getItemDropped(IBlockState s, Random r, int fortune) { return net.minecraft.init.Items.AIR; }
    }
}
