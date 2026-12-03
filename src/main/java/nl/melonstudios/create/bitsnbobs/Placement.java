package nl.melonstudios.create.bitsnbobs;

import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * A chain drive while it is being placed: the cogs clicked so far, in world space.
 * Based on Create: Bits 'n' Bobs by Industrialists of Create (MIT): PlacingCogwheelChain.
 */
public final class Placement {
    public final List<ChainNode> nodes = new ArrayList<>();
    public final ChainType type;

    public Placement(ChainNode start, ChainType type) {
        this.nodes.add(start);
        this.type = type;
    }

    public Placement(List<ChainNode> nodes, ChainType type) {
        this.nodes.addAll(nodes);
        this.type = type;
    }

    public ChainNode first() { return this.nodes.get(0); }

    public ChainNode last() { return this.nodes.get(this.nodes.size() - 1); }

    /** chain cost of the closed loop through the clicked cogs */
    public static int chainsRequiredInLoop(List<ChainNode> nodes) {
        double len = nodes.get(nodes.size() - 1).pos.getDistance(nodes.get(0).pos.getX(), nodes.get(0).pos.getY(), nodes.get(0).pos.getZ());
        for (int i = 0; i < nodes.size() - 1; i++) {
            BlockPos a = nodes.get(i).pos, b = nodes.get(i + 1).pos;
            len += a.getDistance(b.getX(), b.getY(), b.getZ());
        }
        return CogChain.chainsForLength(len);
    }

    /** add the cog at pos (false = not a cogwheel at all) */
    public boolean tryAdd(World world, BlockPos pos) throws ChainException {
        ChainNode c = ChainLink.candidate(world, pos);
        if (c == null) return false;
        if (!this.type.acceptsCog(world.getBlockState(pos).getBlock())) throw new ChainException("invalid_cogwheel_type." + this.type.id);
        for (int i = 1; i < this.nodes.size(); i++) if (this.nodes.get(i).pos.equals(pos)) throw new ChainException("cannot_revisit_node");
        if (this.nodes.size() >= ChainGeometry.maxNodes() && !pos.equals(this.first().pos)) throw new ChainException("out_of_node_count");
        if (exceedsBounds(c)) throw new ChainException("out_of_bounds");
        ChainNode previous = this.nodes.size() >= 2 ? this.nodes.get(this.nodes.size() - 2) : null;
        ChainGeometry.validateConnection(this.last(), c, previous, this.type);
        this.nodes.add(c);
        return true;
    }

    /** last click hit the first cog again: drop the repeat and make sure a path exists */
    public boolean tryCompleteLoop() throws ChainException {
        if (this.nodes.size() < 2 || !this.first().pos.equals(this.last().pos)) return false;
        this.nodes.remove(this.nodes.size() - 1);
        ChainGeometry.buildChainPath(this.nodes);
        return true;
    }

    private boolean exceedsBounds(ChainNode extra) {
        int[] min = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE}, max = {Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        List<ChainNode> all = new ArrayList<>(this.nodes);
        all.add(extra);
        for (ChainNode n : all) {
            int[] p = {n.pos.getX(), n.pos.getY(), n.pos.getZ()};
            for (int i = 0; i < 3; i++) { min[i] = Math.min(min[i], p[i]); max[i] = Math.max(max[i], p[i]); }
        }
        return Math.max(Math.max(max[0] - min[0], max[1] - min[1]), max[2] - min[2]) > ChainGeometry.maxBounds();
    }

    /** server re-check: every clicked cog still there and the right kind */
    public boolean missingNodes(World world) {
        for (ChainNode n : this.nodes) {
            ChainNode c = ChainLink.candidate(world, n.pos);
            if (c == null || !c.sameShape(n) || !this.type.acceptsCog(world.getBlockState(n.pos).getBlock())) return true;
        }
        return false;
    }

    /** next-target check for the preview colour; null = fine */
    @Nullable
    public ChainException check(World world, BlockPos pos) {
        Placement copy = new Placement(this.nodes, this.type);
        try {
            if (!copy.tryAdd(world, pos)) return new ChainException("no_cogwheel_connection");
            copy.tryCompleteLoop();
            return null;
        } catch (ChainException e) {
            return e;
        }
    }
}
