package nl.melonstudios.create.bitsnbobs;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IStringSerializable;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.actor.BlockPulleyRope;
import nl.melonstudios.create.block.actor.BlockRopePulley;
import nl.melonstudios.create.tesr.actor.TESRRopePulley;
import nl.melonstudios.create.tileentity.actor.TileEntityRopePulley;
import nl.melonstudios.create.util.EnumRenderPart;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;

/**
 * Chain Pulley: a rope pulley that hangs chain. Based on Create: Bits 'n' Bobs by Industrialists of Create (MIT):
 * ChainPulleyBlock / ChainPulleyBlockEntity (which are themselves Create's pulley with the rope blocks swapped).
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public final class ChainPulley {
    private ChainPulley() { }

    public static class PulleyBlock extends BlockRopePulley {
        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new TE(); }
    }

    public static class TE extends TileEntityRopePulley {
        @Override
        protected Block ropeBlock() { return BnbInit.CHAIN_ROPE; }

        @Override
        protected Block magnetBlock() { return BnbInit.CHAIN_PULLEY_MAGNET; }
    }

    /** which model a hanging chain block shows: the world only ever has the first; the others are for the renderer */
    public enum Part implements IStringSerializable {
        FULL, HALF, COIL;

        @Override
        public String getName() { return this.name().toLowerCase(java.util.Locale.ROOT); }
    }

    /** chain rope (magnet = false) and the chain pulley magnet (magnet = true); climbable like the original */
    public static class Rope extends BlockPulleyRope {
        public static final PropertyEnum<Part> PART = PropertyEnum.create("part", Part.class);

        public Rope(boolean magnet) {
            super(magnet);
            this.setSoundType(SoundType.METAL);
            this.setDefaultState(this.blockState.getBaseState().withProperty(PART, Part.FULL));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, PART); }

        @Override
        public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(PART, Part.values()[Math.floorMod(meta, 3)]); }

        @Override
        public int getMetaFromState(IBlockState state) { return state.getValue(PART).ordinal(); }

        @Override
        public IBlockState getStateForPlacement(World w, BlockPos p, net.minecraft.util.EnumFacing f, float x, float y, float z, int meta, EntityLivingBase placer) {
            return this.getDefaultState();
        }

        @Override
        public boolean isLadder(IBlockState state, IBlockAccess world, BlockPos pos, EntityLivingBase entity) { return true; }
    }

    @SideOnly(Side.CLIENT)
    public static class Renderer extends TESRRopePulley {
        @Override
        protected IBlockState partState(EnumRenderPart part) {
            switch (part) {
                case ROPE_COIL: return BnbInit.CHAIN_ROPE.getDefaultState().withProperty(Rope.PART, Part.COIL);
                case ROPE: return BnbInit.CHAIN_ROPE.getDefaultState();
                case ROPE_HALF: return BnbInit.CHAIN_ROPE.getDefaultState().withProperty(Rope.PART, Part.HALF);
                case ROPE_MAGNET: return BnbInit.CHAIN_PULLEY_MAGNET.getDefaultState();
                case ROPE_HALF_MAGNET: return BnbInit.CHAIN_PULLEY_MAGNET.getDefaultState().withProperty(Rope.PART, Part.HALF);
                default: return super.partState(part);
            }
        }
    }
}
