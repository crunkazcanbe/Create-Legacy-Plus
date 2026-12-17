package nl.melonstudios.create.block;

import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.world.World;
import nl.melonstudios.create.init.BlockInit;
import nl.melonstudios.create.tileentity.TileEntityShaft;
import nl.melonstudios.create.util.BlockProperties;

import javax.annotation.Nullable;
import java.util.Random;

/**
 * Andesite / Brass Encased Shaft.
 * Port of Create's EncasedShaftBlock + EncasableBlock#tryEncase (MIT, simibubi): right-click a shaft with a casing to
 * encase it (the casing is not used up, like in Create), sneak-wrench to take the casing off again.
 * The spinning shaft is the normal {@link TileEntityShaft} renderer showing through the casing's end holes.
 */
public class BlockEncasedShaft extends BlockEncasedShaftBase implements ITileEntityProvider {
    public final boolean brass;

    public BlockEncasedShaft(boolean brass) { this(brass, (brass ? "brass" : "andesite") + "_encased_shaft"); }

    /** Loconautics bolted encased shafts reuse everything but the name */
    protected BlockEncasedShaft(boolean brass, String name) {
        super(brass ? MapColor.YELLOW_STAINED_HARDENED_CLAY : MapColor.STONE, SoundType.WOOD);
        this.brass = brass;
        this.setRegistryName(name);
        this.setUnlocalizedName("create." + name);
        this.setHardness(BlockProperties.WOOD_HARDNESS);
        this.setResistance(BlockProperties.WOOD_RESISTANCE);
        this.setHarvestLevel("pickaxe", 0);
    }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World worldIn, int meta) {
        return new TileEntityShaft();
    }

    @Override
    public Item getItemDropped(IBlockState state, Random rand, int fortune) {
        return Item.getItemFromBlock(BlockInit.SHAFT);
    }

    @Override
    public int damageDropped(IBlockState state) {
        return 0;
    }

    @Override
    public ItemStack getPickBlock(IBlockState state, RayTraceResult target, World world, BlockPos pos, EntityPlayer player) {
        // Create: looking at the shaft end gives the shaft, looking at the casing gives the casing
        if (target != null && target.sideHit != null && target.sideHit.getAxis() == state.getValue(AXIS))
            return new ItemStack(BlockInit.SHAFT);
        return new ItemStack(BlockInit.CASING, 1, this.brass ? BlockCasing.Variant.BRASS.getID() : BlockCasing.Variant.ANDESITE.getID());
    }

    @Override
    public boolean onSneakWrenched(World world, BlockPos pos, IBlockState state, EntityPlayer player) {
        if (!world.isRemote) {
            world.playEvent(2001, pos, net.minecraft.block.Block.getStateId(state));
            world.setBlockState(pos, BlockInit.SHAFT.getDefaultState().withProperty(AXIS, state.getValue(AXIS)), 3);
        }
        return true;
    }

    /** @return true if the held stack is the andesite (false) / brass (true) casing, null if it is no encasing casing */
    @Nullable
    public static Boolean casingKind(ItemStack held) {
        if (held.isEmpty() || !(held.getItem() instanceof ItemBlock) || ((ItemBlock) held.getItem()).getBlock() != BlockInit.CASING) return null;
        int meta = held.getMetadata();
        if (meta == BlockCasing.Variant.ANDESITE.getID()) return false;
        if (meta == BlockCasing.Variant.BRASS.getID()) return true;
        return null;
    }

    /**
     * Create's EncasableBlock#tryEncase, called from shaft / cogwheel right-click.
     * @return true when the block got encased (or would be, client side)
     */
    public static boolean tryEncase(World world, BlockPos pos, IBlockState state, ItemStack held) {
        IBlockState encased = nl.melonstudios.create.loconautics.LocoExtras.boltedEncased(world, pos, state, held);   // Loconautics bolted casings
        if (encased == null) encased = nl.melonstudios.create.bitsnbobs.IronEncased.encased(world, pos, state, held);   // BnB industrial / weathered iron
        if (encased == null) encased = nl.melonstudios.create.encase.EncaseMore.encased(world, pos, state, held);   // copper / railway / radiance / shadow casings
        if (encased == null && nl.melonstudios.create.clockwork.ClockworkInit.enabled())
            encased = nl.melonstudios.create.clockwork.CwParity.balloonEncased(state, held);   // Clockwork balloon casing
        Boolean brass = encased != null ? Boolean.FALSE : casingKind(held);
        if (brass == null) return false;
        if (encased != null) { }
        else if (state.getBlock() instanceof nl.melonstudios.create.bitsnbobs.IFlangedCog) {
            encased = nl.melonstudios.create.bitsnbobs.EncasedFlangedCog.getEncasedState(world, pos, state, brass);
        } else if (state.getBlock() instanceof BlockCogwheel) {
            encased = BlockEncasedCogwheel.getEncasedState(world, pos, state, brass);
        } else if (state.getBlock() == BlockInit.SHAFT) {
            encased = (brass ? BlockInit.BRASS_ENCASED_SHAFT : BlockInit.ANDESITE_ENCASED_SHAFT).getDefaultState()
                    .withProperty(AXIS, state.getValue(AXIS));
        } else return false;
        if (!world.isRemote) {
            world.setBlockState(pos, encased, 3);
            SoundType sound = encased.getBlock().getSoundType(encased, world, pos, null);
            world.playSound(null, pos, sound.getPlaceSound(), SoundCategory.BLOCKS,
                    (sound.getVolume() + 1.0F) / 2.0F, sound.getPitch() * 0.8F);
        }
        return true;
    }
}
