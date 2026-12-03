package nl.melonstudios.create.schematics;

import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.InventoryHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.IStringSerializable;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import nl.melonstudios.create.gui.CreateGuiHandler;
import nl.melonstudios.create.init.ItemInit;

import javax.annotation.Nullable;

/**
 * Create's SchematicannonBlock (MIT, simibubi/Create). PART only picks the model: the world always holds BASE, the
 * renderer draws CONNECTOR (turns to the target) and PIPE (aims + recoils) like Create's partial models.
 */
public class BlockSchematicannon extends Block implements ITileEntityProvider {
    public enum Part implements IStringSerializable {
        BASE, CONNECTOR, PIPE;
        @Override public String getName() { return name().toLowerCase(java.util.Locale.ROOT); }
    }

    public static final PropertyEnum<Part> PART = PropertyEnum.create("part", Part.class);

    public BlockSchematicannon() {
        super(Material.IRON, MapColor.GRAY);
        this.setHardness(3.5F);
        this.setSoundType(SoundType.METAL);
        this.setCreativeTab(ItemInit.TAB_CREATE);
        this.setRegistryName("schematicannon");
        this.setUnlocalizedName("create.schematicannon");
        this.setDefaultState(this.blockState.getBaseState().withProperty(PART, Part.BASE));
    }

    @Override protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, PART); }
    @Override public int getMetaFromState(IBlockState s) { return 0; }
    @Override public IBlockState getStateFromMeta(int meta) { return getDefaultState(); }
    @Override public boolean isOpaqueCube(IBlockState s) { return false; }
    @Override public boolean isFullCube(IBlockState s) { return false; }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World w, int meta) { return new TileEntitySchematicannon(); }

    @Override
    public void onBlockPlacedBy(World w, BlockPos p, IBlockState s, EntityLivingBase placer, ItemStack stack) {
        TileEntity te = w.getTileEntity(p);
        if (te instanceof TileEntitySchematicannon) {
            float yaw = placer.rotationYaw + (placer.isSneaking() ? 180F : 0F);
            ((TileEntitySchematicannon) te).defaultYaw = (-MathHelper.floor(yaw * 16F / 360F + .5F) & 15) * 360F / 16F;
        }
    }

    @Override
    public boolean onBlockActivated(World w, BlockPos p, IBlockState s, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
        if (!w.isRemote) player.openGui("create", CreateGuiHandler.SCHEMATICANNON, w, p.getX(), p.getY(), p.getZ());
        return true;
    }

    @Override
    public void neighborChanged(IBlockState s, World w, BlockPos p, Block b, BlockPos from) {
        TileEntity te = w.getTileEntity(p);
        if (te instanceof TileEntitySchematicannon) ((TileEntitySchematicannon) te).findInventories();
    }

    @Override
    public void breakBlock(World w, BlockPos p, IBlockState s) {
        TileEntity te = w.getTileEntity(p);
        if (te instanceof TileEntitySchematicannon)
            for (int i = 0; i < 5; i++) InventoryHelper.spawnItemStack(w, p.getX(), p.getY(), p.getZ(), ((TileEntitySchematicannon) te).inventory.getStackInSlot(i));
        super.breakBlock(w, p, s);
    }
}
