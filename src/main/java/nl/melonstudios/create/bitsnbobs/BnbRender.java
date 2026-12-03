package nl.melonstudios.create.bitsnbobs;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.IStringSerializable;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.Locale;

/**
 * Render-only block of the Bits 'n' Bobs group: its states only exist so renderers can fetch baked models
 * (like this port's BlockRender). Never placed in a world, no item.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class BnbRender extends Block {
    public enum Part implements IStringSerializable {
        SMALL_FLANGED_SHAFTLESS, LARGE_FLANGED_SHAFTLESS, THROTTLE_HANDLE, GIGANTIC_COGWHEEL, STRUT_GIRDER, STRUT_WEATHERED, STRUT_CABLE,
        HEADLAMP, HEADLAMP_ON;

        @Override
        public String getName() { return this.name().toLowerCase(Locale.ROOT); }
    }

    public static final PropertyEnum<Part> PART = PropertyEnum.create("part", Part.class);
    public static final PropertyEnum<EnumFacing.Axis> AXIS = PropertyEnum.create("axis", EnumFacing.Axis.class);

    public BnbRender() {
        super(Material.BARRIER);
        this.setDefaultState(this.blockState.getBaseState().withProperty(PART, Part.SMALL_FLANGED_SHAFTLESS).withProperty(AXIS, EnumFacing.Axis.Y));
    }

    @Override
    protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, PART, AXIS); }

    @Override
    public int getMetaFromState(IBlockState state) { return 0; }

    @Override
    public EnumBlockRenderType getRenderType(IBlockState state) { return EnumBlockRenderType.INVISIBLE; }

    public static IBlockState of(Part part, EnumFacing.Axis axis) {
        return BnbInit.RENDER.getDefaultState().withProperty(PART, part).withProperty(AXIS, axis);
    }

    public static IBlockState of(Part part) { return of(part, EnumFacing.Axis.Y); }
}
