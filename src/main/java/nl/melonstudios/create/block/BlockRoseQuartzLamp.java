package nl.melonstudios.create.block;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.*;
import java.util.function.BiConsumer;

/**
 * Rose Quartz Lamp (Create, art from Create): a redstone pulse lights it and turns off every other lamp touching it,
 * so a cluster of lamps remembers which one was picked last. Lit lamps give out redstone (not into other lamps).
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class BlockRoseQuartzLamp extends Block {
    public static final PropertyBool POWERED = PropertyBool.create("powered");
    public static final PropertyBool POWERING = PropertyBool.create("powering");
    public static final PropertyBool ACTIVATE = PropertyBool.create("activate");
    private static final int MAX_CLUSTER = 128;   // ponytail: cluster walk capped; Create has no cap but huge clusters are rare

    public BlockRoseQuartzLamp() {
        super(Material.GLASS);
        this.setHardness(0.3F);
        this.setSoundType(SoundType.GLASS);
        this.setDefaultState(this.blockState.getBaseState().withProperty(POWERED, false).withProperty(POWERING, false).withProperty(ACTIVATE, false));
    }

    @Override
    protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, POWERED, POWERING, ACTIVATE); }

    @Override
    public int getMetaFromState(IBlockState s) { return (s.getValue(POWERED) ? 1 : 0) | (s.getValue(POWERING) ? 2 : 0) | (s.getValue(ACTIVATE) ? 4 : 0); }

    @Override
    public IBlockState getStateFromMeta(int m) {
        return this.getDefaultState().withProperty(POWERED, (m & 1) != 0).withProperty(POWERING, (m & 2) != 0).withProperty(ACTIVATE, (m & 4) != 0);
    }

    @Override
    public int getLightValue(IBlockState state, IBlockAccess world, BlockPos pos) { return state.getValue(POWERING) ? 15 : 0; }

    private void forEachInCluster(World w, BlockPos start, BiConsumer<BlockPos, IBlockState> f) {
        Set<BlockPos> seen = new HashSet<>();
        Deque<BlockPos> todo = new ArrayDeque<>();
        todo.add(start); seen.add(start);
        while (!todo.isEmpty() && seen.size() < MAX_CLUSTER) {
            BlockPos p = todo.poll();
            for (EnumFacing d : EnumFacing.VALUES) {
                BlockPos n = p.offset(d);
                if (seen.contains(n) || w.getBlockState(n).getBlock() != this) continue;
                seen.add(n); todo.add(n);
                f.accept(n, w.getBlockState(n));
            }
        }
    }

    @Override
    public void neighborChanged(IBlockState state, World world, BlockPos pos, Block block, BlockPos from) {
        if (world.isRemote) return;
        boolean powered = state.getValue(POWERED), now = world.isBlockPowered(pos);
        if (powered == now) return;
        if (powered) { world.setBlockState(pos, state.withProperty(POWERED, false), 2); return; }
        this.forEachInCluster(world, pos, (p, s) -> {
            world.setBlockState(p, s.withProperty(POWERING, false), 2);
            world.scheduleUpdate(p, this, 1);
        });
        world.setBlockState(pos, state.withProperty(POWERED, true).withProperty(POWERING, true).withProperty(ACTIVATE, true), 2);
        world.notifyNeighborsOfStateChange(pos, this, false);
        world.scheduleUpdate(pos, this, 1);
    }

    @Override
    public void updateTick(World world, BlockPos pos, IBlockState state, Random rand) {
        boolean was = state.getValue(POWERING), should = state.getValue(ACTIVATE);
        if (was || should) world.setBlockState(pos, state.withProperty(ACTIVATE, false).withProperty(POWERING, should), 2);
        world.notifyNeighborsOfStateChange(pos, this, false);
    }

    @Override
    public boolean canProvidePower(IBlockState state) { return true; }

    @Override
    public int getWeakPower(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing side) {
        IBlockState to = world.getBlockState(pos.offset(side.getOpposite()));
        if (to.getBlock() == this) return 0;
        if (to.getBlock() == Blocks.UNPOWERED_COMPARATOR || to.getBlock() == Blocks.POWERED_COMPARATOR) {
            BlockPos.MutableBlockPos c = new BlockPos.MutableBlockPos(pos);
            for (int power = 15; power > 0; power--) {                 // how far along this row the lit lamp is
                IBlockState s = world.getBlockState(c);
                if (s.getBlock() != this) return 0;
                if (s.getValue(POWERING)) return power;
                c.move(side);
            }
            return 0;
        }
        return state.getValue(POWERING) ? 15 : 0;
    }
}
