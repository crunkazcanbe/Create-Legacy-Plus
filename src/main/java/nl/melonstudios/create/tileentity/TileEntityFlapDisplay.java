package nl.melonstudios.create.tileentity;

import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.SoundEvents;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import nl.melonstudios.create.init.BlockInit;

/**
 * 2 lines x 8 flaps per block (narrow tall flaps like Create's board: a 2-wide board fits "PLATFORM 1  14:30").
 * Text flows across the whole joined row; a line split by a tab or 2+ spaces is laid out like a departure board,
 * the left column (destination) left-aligned and the right column (time) right-aligned at the true board end; only the
 * left column gets cut if the board is too short. The server stores the target text; the client flips each flap
 * through the alphabet to it.
 */
public class TileEntityFlapDisplay extends TileEntity implements ITickable {
    public static final int CHARS = 8;
    public static final String FLAPS = " ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789:.,-+/%!?<>#'()*=";
    public final char[][] target = blank();
    public final char[][] shown = blank();
    /** client: the character each flap showed before its current flip (for the falling half-flap) */
    public final char[][] was = blank();

    private static char[][] blank() {
        char[][] a = new char[2][CHARS];
        for (char[] l : a) java.util.Arrays.fill(l, ' ');
        return a;
    }
    /** client: world time of the last flip step */
    public long flipTime;

    /** reading direction for someone looking at the front */
    public static EnumFacing right(IBlockState s) { return s.getValue(BlockHorizontal.FACING).getOpposite().rotateY(); }

    private static boolean sameRow(World w, BlockPos p, IBlockState s) {
        IBlockState o = w.getBlockState(p);
        return o.getBlock() == BlockInit.DISPLAY_BOARD && o.getValue(BlockHorizontal.FACING) == s.getValue(BlockHorizontal.FACING);
    }

    /** "TOP|BOTTOM" across the row this block is in (CHARS letters per block); a lone line keeps the other one */
    public static void writeRow(World w, BlockPos pos, String text) {
        IBlockState s = w.getBlockState(pos);
        EnumFacing r = right(s);
        BlockPos p = pos;
        for (int i = 0; i < 64 && sameRow(w, p.offset(r.getOpposite()), s); i++) p = p.offset(r.getOpposite());
        String[] lines = text.toUpperCase().split("\\|", -1);
        int n = 0;
        for (BlockPos q = p; n < 64 && sameRow(w, q, s); n++) q = q.offset(r);
        for (int i = 0; i < lines.length; i++) lines[i] = layout(lines[i], n * CHARS);
        for (int b = 0; b < 64 && sameRow(w, p, s); b++, p = p.offset(r)) {
            TileEntity te = w.getTileEntity(p);
            if (!(te instanceof TileEntityFlapDisplay)) continue;
            TileEntityFlapDisplay d = (TileEntityFlapDisplay) te;
            boolean changed = false;
            for (int line = 0; line < 2; line++) {
                if (line >= lines.length || (lines.length == 1 && line == 1)) continue;
                String seg = pad(lines[line], b * CHARS);
                for (int c = 0; c < CHARS; c++) {
                    char ch = FLAPS.indexOf(seg.charAt(c)) >= 0 ? seg.charAt(c) : ' ';
                    if (d.target[line][c] != ch) { d.target[line][c] = ch; changed = true; }
                }
            }
            if (changed) { d.markDirty(); w.notifyBlockUpdate(p, s, s, 3); }
        }
    }

    /**
     * Departure-board layout for a row 'width' flaps wide: "LEFT\tRIGHT" (or 2+ spaces between them) puts RIGHT flush
     * against the board end and cuts LEFT if it would run into it; a plain line is just trimmed.
     */
    public static String layout(String line, int width) {
        String[] cols = line.trim().split("\t| {2,}");
        if (cols.length < 2) return line.trim();
        String left = cols[0].trim();
        StringBuilder right = new StringBuilder();
        for (int i = 1; i < cols.length; i++) right.append(i > 1 ? " " : "").append(cols[i].trim());
        if (right.length() >= width) return left + " " + right;          // board far too short: plain flow
        int room = width - right.length() - 1;
        if (left.length() > room) left = left.substring(0, room).trim();
        StringBuilder sb = new StringBuilder(left);
        while (sb.length() < width - right.length()) sb.append(' ');
        return sb.append(right).toString();
    }

    private static String pad(String s, int from) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < CHARS; i++) sb.append(from + i < s.length() ? s.charAt(from + i) : ' ');
        return sb.toString();
    }

    @Override
    public void update() {
        if (!this.world.isRemote) return;
        boolean flipped = false;
        for (int line = 0; line < 2; line++) for (int c = 0; c < CHARS; c++) {
            if (this.shown[line][c] == this.target[line][c]) continue;
            int i = FLAPS.indexOf(this.shown[line][c]);
            this.was[line][c] = this.shown[line][c];
            this.shown[line][c] = FLAPS.charAt((i + 1) % FLAPS.length());
            flipped = true;
        }
        if (flipped) this.flipTime = this.world.getTotalWorldTime();
        else for (int line = 0; line < 2; line++) for (int c = 0; c < CHARS; c++) this.was[line][c] = this.shown[line][c];
        if (flipped && this.world.getTotalWorldTime() % 2 == 0)
            this.world.playSound(this.pos.getX() + 0.5, this.pos.getY() + 0.5, this.pos.getZ() + 0.5, SoundEvents.UI_BUTTON_CLICK, SoundCategory.BLOCKS, 0.08F, 2.0F, false);
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        nbt.setString("L0", new String(this.target[0]));
        nbt.setString("L1", new String(this.target[1]));
        return nbt;
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        for (int line = 0; line < 2; line++) {
            String s = pad(nbt.getString("L" + line).toUpperCase(), 0);
            for (int c = 0; c < CHARS; c++) this.target[line][c] = FLAPS.indexOf(s.charAt(c)) >= 0 ? s.charAt(c) : ' ';
        }
    }

    @Override
    public NBTTagCompound getUpdateTag() { return this.writeToNBT(new NBTTagCompound()); }

    @Override
    public SPacketUpdateTileEntity getUpdatePacket() { return new SPacketUpdateTileEntity(this.pos, 0, this.getUpdateTag()); }

    @Override
    public void onDataPacket(NetworkManager net, SPacketUpdateTileEntity pkt) { this.readFromNBT(pkt.getNbtCompound()); }
}
