package nl.melonstudios.create.bitsnbobs;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.BlockPlanks;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.IStringSerializable;
import nl.melonstudios.create.tileentity.TileEntityCogwheel;
import nl.melonstudios.create.util.interfaces.ICogwheel;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.Locale;

/**
 * Cogwheel materials: right-click a cogwheel (or flanged cogwheel) with planks to make it out of that wood.
 * Render-only block holding one model per cog kind x wood x axis. Based on Create: Bits 'n' Bobs by Industrialists of
 * Create (MIT): CogwheelMaterialBehaviour / CogwheelMaterialRenderer.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class CogMaterial extends Block {
    public enum Kind implements IStringSerializable {
        SMALL, LARGE, SMALL_FLANGED, LARGE_FLANGED;

        @Override
        public String getName() { return this.name().toLowerCase(Locale.ROOT); }
    }

    public static final PropertyEnum<Kind> KIND = PropertyEnum.create("kind", Kind.class);
    public static final PropertyEnum<BlockPlanks.EnumType> WOOD = PropertyEnum.create("wood", BlockPlanks.EnumType.class);
    public static final PropertyEnum<EnumFacing.Axis> AXIS = PropertyEnum.create("axis", EnumFacing.Axis.class);

    public CogMaterial() { super(Material.BARRIER); }

    @Override
    protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, KIND, WOOD, AXIS); }

    @Override
    public int getMetaFromState(IBlockState state) { return 0; }

    @Override
    public EnumBlockRenderType getRenderType(IBlockState state) { return EnumBlockRenderType.INVISIBLE; }

    public static IBlockState state(TileEntityCogwheel te, EnumFacing.Axis axis) {
        Block b = te.getBlockType();
        boolean large = b instanceof ICogwheel && ((ICogwheel) b).isLargeCog();
        Kind k = b instanceof IFlangedCog ? (large ? Kind.LARGE_FLANGED : Kind.SMALL_FLANGED) : (large ? Kind.LARGE : Kind.SMALL);
        return BnbInit.COG_MATERIAL.getDefaultState().withProperty(KIND, k).withProperty(WOOD, BlockPlanks.EnumType.byMetadata(te.material)).withProperty(AXIS, axis);
    }
}
