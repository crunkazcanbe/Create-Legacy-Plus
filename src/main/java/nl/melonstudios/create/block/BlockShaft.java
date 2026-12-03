package nl.melonstudios.create.block;

import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import nl.melonstudios.create.init.ItemInit;
import nl.melonstudios.create.util.BlockProperties;

public class BlockShaft extends BlockSimpleShaftBase {
    public BlockShaft(Material blockMaterialIn, MapColor blockMapColorIn) {
        super(blockMaterialIn, blockMapColorIn);

        this.setRegistryName("shaft");
        this.setUnlocalizedName("create.shaft");

        this.setResistance(BlockProperties.STONE_RESISTANCE);
        this.setHardness(BlockProperties.STONE_HARDNESS);

        this.setHarvestLevel("pickaxe", 0);

        this.setCreativeTab(ItemInit.TAB_CREATE);
    }

    /** Create Legacy+: a bracket on the shaft (kept in its TileEntityShaft) drops with it */
    @Override
    public void breakBlock(net.minecraft.world.World world, net.minecraft.util.math.BlockPos pos, IBlockState state) {
        net.minecraft.tileentity.TileEntity te = world.getTileEntity(pos);
        if (te instanceof nl.melonstudios.create.tileentity.TileEntityShaft && ((nl.melonstudios.create.tileentity.TileEntityShaft) te).bracket >= 0)
            spawnAsEntity(world, pos, nl.melonstudios.create.block.deco.BlockBracket.stackFor(((nl.melonstudios.create.tileentity.TileEntityShaft) te).bracket));
        super.breakBlock(world, pos, state);
    }

    public static boolean isShaft(IBlockState state) {
        return state.getBlock() instanceof BlockShaft;
    }
}
