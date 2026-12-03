package nl.melonstudios.create.equipment;

import net.minecraft.block.state.IBlockState;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.Mirror;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.BlockPos;

import java.util.HashMap;
import java.util.Map;

/**
 * Create's SymmetryMirror / PlaneMirror / CrossPlaneMirror / TriplePlaneMirror (MIT, simibubi/Create) in one class.
 * The mirror sits on a block; positions are reflected through that block's centre.
 * Plane: orientation 0 = along Z (XY plane, flips Z), 1 = along X (YZ plane, flips X).
 * Cross ("Rectangular"): 0 = orthogonal (X and Z), 1 = diagonal. Triple ("Octagonal"): X, Z and the diagonals.
 */
public class SymmetryMirror {
    public static final int EMPTY = -1, PLANE = 0, CROSS = 1, TRIPLE = 2;
    public static final String[] TYPE_NAMES = {"Mirror Once", "Rectangular", "Octagonal"};

    public int type, orientation;
    public BlockPos pos;
    public boolean enabled;

    public SymmetryMirror(int type, int orientation, BlockPos pos, boolean enabled) {
        this.type = type; this.orientation = orientation; this.pos = pos; this.enabled = enabled;
    }

    public static String[] orientationNames(int type) {
        return type == PLANE ? new String[]{"Along Z", "Along X"} : type == CROSS ? new String[]{"Orthogonal", "Diagonal"} : new String[]{"Horizontal"};
    }

    public static SymmetryMirror read(NBTTagCompound tag) {
        if (tag == null || !tag.hasKey("Mirror", 10)) return new SymmetryMirror(EMPTY, 0, BlockPos.ORIGIN, false);
        NBTTagCompound m = tag.getCompoundTag("Mirror");
        return new SymmetryMirror(m.getInteger("Type"), m.getInteger("Orientation"),
                new BlockPos(m.getInteger("X"), m.getInteger("Y"), m.getInteger("Z")), tag.getBoolean("Enabled"));
    }

    public void write(NBTTagCompound tag) {
        NBTTagCompound m = new NBTTagCompound();
        m.setInteger("Type", this.type);
        m.setInteger("Orientation", this.orientation);
        m.setInteger("X", this.pos.getX());
        m.setInteger("Y", this.pos.getY());
        m.setInteger("Z", this.pos.getZ());
        tag.setTag("Mirror", m);
        tag.setBoolean("Enabled", this.enabled);
    }

    /** all reflected copies of (pos, state), not including the original */
    public Map<BlockPos, IBlockState> process(BlockPos p, IBlockState s) {
        Map<BlockPos, IBlockState> r = new HashMap<>();
        switch (this.type) {
            case PLANE:
                if (this.orientation == 0) r.put(flipZ(p), flipZ(s));
                else r.put(flipX(p), flipX(s));
                break;
            case CROSS:
                if (this.orientation == 1) {
                    r.put(flipD1(p), flipD1(s));
                    r.put(flipD2(p), flipD2(s));
                    r.put(flipD1(flipD2(p)), flipD1(flipD2(s)));
                } else {
                    r.put(flipX(p), flipX(s));
                    r.put(flipZ(p), flipZ(s));
                    r.put(flipX(flipZ(p)), flipX(flipZ(s)));
                }
                break;
            case TRIPLE:
                r.put(flipX(p), flipX(s));
                r.put(flipZ(p), flipZ(s));
                r.put(flipX(flipZ(p)), flipX(flipZ(s)));
                r.put(flipD1(p), flipD1(s));
                r.put(flipD1(flipX(p)), flipD1(flipX(s)));
                r.put(flipD1(flipZ(p)), flipD1(flipZ(s)));
                r.put(flipD1(flipX(flipZ(p))), flipD1(flipX(flipZ(s))));
                break;
            default:
        }
        r.remove(p);
        return r;
    }

    private BlockPos diff(BlockPos p) { return p.subtract(this.pos); }

    BlockPos flipX(BlockPos p) { return new BlockPos(p.getX() - 2 * diff(p).getX(), p.getY(), p.getZ()); }
    BlockPos flipZ(BlockPos p) { return new BlockPos(p.getX(), p.getY(), p.getZ() - 2 * diff(p).getZ()); }
    BlockPos flipD2(BlockPos p) { BlockPos d = diff(p); return new BlockPos(p.getX() - d.getX() + d.getZ(), p.getY(), p.getZ() - d.getZ() + d.getX()); }
    BlockPos flipD1(BlockPos p) { BlockPos d = diff(p); return new BlockPos(p.getX() - d.getX() - d.getZ(), p.getY(), p.getZ() - d.getZ() - d.getX()); }

    static IBlockState flipX(IBlockState s) { return s.withMirror(Mirror.FRONT_BACK); }
    static IBlockState flipZ(IBlockState s) { return s.withMirror(Mirror.LEFT_RIGHT); }
    static IBlockState flipD1(IBlockState s) { return s.withRotation(Rotation.COUNTERCLOCKWISE_90).withMirror(Mirror.FRONT_BACK); }
    static IBlockState flipD2(IBlockState s) { return s.withRotation(Rotation.COUNTERCLOCKWISE_90).withMirror(Mirror.LEFT_RIGHT); }
}
