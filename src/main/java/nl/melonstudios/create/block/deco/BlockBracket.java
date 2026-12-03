package nl.melonstudios.create.block.deco;

import com.melonstudios.melonlib.misc.BlockStateProperties;
import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.IStringSerializable;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import nl.melonstudios.create.block.BlockFluidPipe;
import nl.melonstudios.create.init.BlockInit;
import nl.melonstudios.create.init.ItemInit;
import nl.melonstudios.create.tileentity.TileEntityShaft;

import javax.annotation.ParametersAreNonnullByDefault;

/**
 * Wooden / Metal Bracket (port of Create's BracketBlock + BracketBlockItem, MIT, simibubi). Never placed as a block:
 * use the item on a shaft or a straight fluid pipe to clamp it (FACING = the face you clicked, the bracket plate sits on
 * the opposite side). On shafts it lives in the shaft's tile entity and is drawn by the shaft renderer, on pipes it is
 * the pipe's meta. Using another bracket swaps them; the bracket drops when the shaft / pipe is broken.
 * This block only holds the models (facing x shaft axis x shaft/pipe size). No cogwheel brackets.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
@SuppressWarnings("deprecation")
public class BlockBracket extends Block {
    public enum Kind implements IStringSerializable {
        SHAFT, PIPE;
        @Override public String getName() { return this.name().toLowerCase(); }
    }
    public static final PropertyDirection FACING = PropertyDirection.create("facing");
    public static final PropertyEnum<EnumFacing.Axis> AXIS = BlockStateProperties.AXIS;
    public static final PropertyEnum<Kind> KIND = PropertyEnum.create("kind", Kind.class);

    public final boolean metal;
    /** first bracket code of this kind: wooden 0, metal 6, Bits 'n' Bobs weathered metal 12 */
    public final int codeBase;

    public BlockBracket(boolean metal) {
        this(metal, (metal ? "metal" : "wooden") + "_bracket", metal ? 6 : 0);
    }

    protected BlockBracket(boolean metal, String name, int codeBase) {
        super(metal ? Material.IRON : Material.WOOD);
        this.metal = metal;
        this.codeBase = codeBase;
        this.setRegistryName(name);
        this.setUnlocalizedName("create." + name);
        this.setSoundType(metal ? SoundType.METAL : SoundType.WOOD);
        this.setCreativeTab(ItemInit.TAB_CREATE_DECORATIONS);
    }

    @Override
    protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING, AXIS, KIND); }

    @Override
    public int getMetaFromState(IBlockState state) { return 0; }

    /** the model state for a bracket code ((metal ? 6 : 0) + facing index) on something running along axis */
    public static IBlockState modelState(int code, EnumFacing.Axis axis, Kind kind) {
        BlockBracket b = code >= 12 ? nl.melonstudios.create.bitsnbobs.BnbInit.WEATHERED_BRACKET : code >= 6 ? BlockInit.METAL_BRACKET : BlockInit.WOODEN_BRACKET;
        return b.getDefaultState().withProperty(FACING, EnumFacing.getFront(code % 6)).withProperty(AXIS, axis).withProperty(KIND, kind);
    }

    public static ItemStack stackFor(int code) {
        return new ItemStack(code >= 12 ? nl.melonstudios.create.bitsnbobs.BnbInit.WEATHERED_BRACKET : code >= 6 ? BlockInit.METAL_BRACKET : BlockInit.WOODEN_BRACKET);
    }

    /** BracketBlockItem#useOn */
    public static class ItemBracket extends ItemBlock {
        public ItemBracket(Block block) { super(block); }

        @Override
        public EnumActionResult onItemUse(EntityPlayer player, World world, BlockPos pos, EnumHand hand, EnumFacing facing,
                                          float hitX, float hitY, float hitZ) {
            IBlockState state = world.getBlockState(pos);
            EnumFacing.Axis axis;
            boolean shaft = state.getBlock() == BlockInit.SHAFT;
            if (shaft) axis = state.getValue(BlockStateProperties.AXIS);
            else if (state.getBlock() == BlockInit.FLUID_PIPE) axis = BlockFluidPipe.straightAxis(world, pos);
            else return EnumActionResult.FAIL;
            if (axis == null) return EnumActionResult.FAIL;
            if (facing.getAxis() == axis) facing = EnumFacing.getDirectionFromEntityLiving(pos, player);
            if (facing.getAxis() == axis) return EnumActionResult.FAIL;
            if (world.isRemote) return EnumActionResult.SUCCESS;

            boolean metal = ((BlockBracket) this.block).metal;
            int code = ((BlockBracket) this.block).codeBase + facing.getIndex();
            if (code >= 12 && !shaft) return EnumActionResult.FAIL;   // pipes keep their bracket in the block state: wooden / metal only
            int old;
            if (shaft) {
                TileEntity te = world.getTileEntity(pos);
                if (!(te instanceof TileEntityShaft)) return EnumActionResult.FAIL;
                TileEntityShaft s = (TileEntityShaft) te;
                old = s.bracket;
                if (old == code) return EnumActionResult.SUCCESS;
                s.bracket = code;
                s.sync();
            } else {
                BlockFluidPipe.Bracket b = state.getValue(BlockFluidPipe.BRACKET);
                old = b == BlockFluidPipe.Bracket.NONE ? -1 : (b.metal() ? 6 : 0) + b.facing().getIndex();
                if (old == code) return EnumActionResult.SUCCESS;
                world.setBlockState(pos, state.withProperty(BlockFluidPipe.BRACKET, BlockFluidPipe.Bracket.of(metal, facing)), 3);
            }
            SoundType st = this.block.getSoundType();
            world.playSound(null, pos, st.getPlaceSound(), SoundCategory.BLOCKS, 0.75F, 1.0F);
            if (!player.capabilities.isCreativeMode) {
                player.getHeldItem(hand).shrink(1);
                if (old >= 0 && !player.inventory.addItemStackToInventory(stackFor(old)))
                    spawnAsEntity(world, pos, stackFor(old));
            }
            return EnumActionResult.SUCCESS;
        }
    }
}
