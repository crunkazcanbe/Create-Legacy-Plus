package nl.melonstudios.create.tileentity;

import com.melonstudios.melonlib.network.TrackedByteBuf;
import io.netty.buffer.ByteBuf;
import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import nl.melonstudios.create.cfg.CommonConfig;
import nl.melonstudios.create.init.BlockInit;
import nl.melonstudios.create.tileentity.marker.ISpeedRequirement;

import java.io.IOException;
import java.util.function.Consumer;

/**
 * Create 6 Display Board: a kinetic small-cog block (no stress) that needs medium speed (30 RPM) to flip its flaps.
 * 2 lines x 8 flaps per block; a row of boards shares its 2 lines, boards stacked above/below are further lines.
 * target = text written (name tag / display link / blockdata L0,L1); committed = what the flaps show (S0,S1), only
 * catches up with target while the board turns, so an unpowered board freezes like Create's. Per line: dye colour
 * (white resets) and glow (full bright).
 * Back-compat: boards saved before this update (no S0 key) or with Static:1b show their text without power until
 * they are powered once; config displayBoardsNeedRotation=false makes every board static.
 */
public class TileEntityFlapDisplay extends TileEntityKinetic implements ISpeedRequirement {
    /** flap slots stored per block (Create packs 16/7 = 2.3 flaps per block, so a block holds at most 3) */
    public static final int CHARS = 8;
    /** Create's FlapDisplaySection.MONOSPACE: one flap is 7/16 of a block wide */
    public static final int MONOSPACE = 7;
    /** this block's place in its row and the row's length (blocks), so the client knows where its flaps sit */
    public int rowIndex, rowSize = 1;
    /** 0 = saved with our old 8-flaps-per-block layout (re-laid out once, server side) */
    private int layoutVersion = 2;
    public static final float MEDIUM_SPEED = 30.0F;
    public static final String FLAPS = " ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789:.,-+/%!?<>#'()*=";
    public static final int MODE_FROZEN = 0, MODE_RUNNING = 1, MODE_STATIC = 2;
    public final char[][] target = blank();
    public final char[][] committed = blank();
    /** client: what each flap shows right now */
    public final char[][] shown = blank();
    /** client: the character each flap showed before its current flip (for the falling half-flap) */
    public final char[][] was = blank();
    /** dye metadata per line, -1 = default cream */
    public final int[] colour = {-1, -1};
    public final boolean[] glow = new boolean[2];
    /** legacy/showcase label: shows its text without power until powered once */
    public boolean staticLabel;
    /** synced display mode */
    public int mode = MODE_FROZEN;
    private boolean clientSeen;
    /** client: world time of the last flip step */
    public long flipTime;

    private static char[][] blank() {
        char[][] a = new char[2][CHARS];
        for (char[] l : a) java.util.Arrays.fill(l, ' ');
        return a;
    }

    @Override
    public float minimumSpeed() { return MEDIUM_SPEED; }

    public boolean isRunning() { return Math.abs(this.getSpeed()) >= MEDIUM_SPEED; }

    /** reading direction for someone looking at the front */
    public static EnumFacing right(IBlockState s) { return s.getValue(BlockHorizontal.FACING).getOpposite().rotateY(); }

    private static boolean sameRow(World w, BlockPos p, IBlockState s) {
        IBlockState o = w.getBlockState(p);
        return o.getBlock() == BlockInit.DISPLAY_BOARD && o.getValue(BlockHorizontal.FACING) == s.getValue(BlockHorizontal.FACING);
    }

    /** runs the action on every board of the row this block is in, left to right; returns the row's first block */
    private static int forRow(World w, BlockPos pos, Consumer<TileEntityFlapDisplay> action) {
        IBlockState s = w.getBlockState(pos);
        EnumFacing r = right(s);
        BlockPos p = pos;
        for (int i = 0; i < 64 && sameRow(w, p.offset(r.getOpposite()), s); i++) p = p.offset(r.getOpposite());
        int n = 0;
        for (; n < 64 && sameRow(w, p, s); n++, p = p.offset(r)) {
            TileEntity te = w.getTileEntity(p);
            if (te instanceof TileEntityFlapDisplay) action.accept((TileEntityFlapDisplay) te);
        }
        return n;
    }

    /** flaps in a row n blocks long (Create: floor(n * 16 / 7)) */
    public static int rowChars(int n) { return n * 16 / MONOSPACE; }

    /** index (in the row) of the first flap whose left edge lies in block b of the row */
    public static int firstFlap(int b) { return (b * 16 + MONOSPACE - 1) / MONOSPACE; }

    /** flaps this block draws: those starting inside it (a flap may hang over into the next board, like Create's) */
    public int flapCount() { return Math.max(0, Math.min(firstFlap(this.rowIndex + 1), rowChars(this.rowSize)) - firstFlap(this.rowIndex)); }

    /** "TOP|BOTTOM" across the row this block is in (Create's 7/16-block flaps); a lone line goes on the top line */
    public static void writeRow(World w, BlockPos pos, String text) {
        String[] lines = text.toUpperCase().split("\\|", -1);
        for (int line = 0; line < 2 && line < lines.length; line++) {
            if (lines.length == 1 && line == 1) continue;
            writeLine(w, pos, line, lines[line]);
        }
    }

    /** one line (0 top, 1 bottom) across the whole row */
    public static void writeLine(World w, BlockPos pos, int line, String text) {
        int n = forRow(w, pos, d -> {});
        String laid = layout(text.toUpperCase(), rowChars(n));
        int[] b = {0};
        forRow(w, pos, d -> {
            int i = b[0]++;
            boolean changed = d.rowIndex != i || d.rowSize != n;
            d.rowIndex = i; d.rowSize = n;
            String seg = pad(laid.substring(Math.min(laid.length(), firstFlap(i))), 0);
            int k = d.flapCount();
            for (int c = 0; c < CHARS; c++) {
                char ch = c >= k ? ' ' : FLAPS.indexOf(seg.charAt(c)) >= 0 ? seg.charAt(c) : ' ';
                if (d.target[line][c] != ch) { d.target[line][c] = ch; changed = true; }
            }
            if (changed) { d.updateCommitted(); d.sync(); }
        });
    }

    /** dye a line across the row (white = back to default) */
    public static void setColour(World w, BlockPos pos, int line, EnumDyeColor dye) {
        forRow(w, pos, d -> { d.colour[line] = dye == EnumDyeColor.WHITE ? -1 : dye.getMetadata(); d.sync(); });
    }

    public static void setGlowing(World w, BlockPos pos, int line) {
        forRow(w, pos, d -> { d.glow[line] = true; d.sync(); });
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

    /** server: the flaps follow the written text only while turning (or as a static label) */
    private boolean updateCommitted() {
        if (this.world == null || this.world.isRemote) return false;
        boolean running = this.isRunning();
        if (running) this.staticLabel = false;
        int m = running ? MODE_RUNNING : (this.staticLabel || !CommonConfig.displayBoardsNeedRotation) ? MODE_STATIC : MODE_FROZEN;
        boolean changed = m != this.mode;
        this.mode = m;
        if (m != MODE_FROZEN) for (int l = 0; l < 2; l++) for (int c = 0; c < CHARS; c++)
            if (this.committed[l][c] != this.target[l][c]) { this.committed[l][c] = this.target[l][c]; changed = true; }
        return changed;
    }

    @Override
    public void tick() {
        super.tick();
        if (this.isVirtual()) return;
        if (!this.world.isRemote) {
            if (this.layoutVersion < 2) this.relayoutLegacyRow();
            if (this.updateCommitted()) this.sync();
            return;
        }
        if (this.mode == MODE_FROZEN) return;
        boolean instant = this.mode == MODE_STATIC || Math.abs(this.getSpeed()) > 128;
        boolean flipped = false;
        for (int line = 0; line < 2; line++) for (int c = 0; c < CHARS; c++) {
            char want = this.committed[line][c];
            if (this.shown[line][c] == want) continue;
            this.was[line][c] = this.shown[line][c];
            char cur = this.shown[line][c];
            this.shown[line][c] = instant ? want
                    : Character.isDigit(cur) && Character.isDigit(want) ? (char) ('0' + (cur - '0' + 1) % 10)
                    : FLAPS.charAt((FLAPS.indexOf(cur) + 1) % FLAPS.length());
            flipped = true;
        }
        if (flipped) this.flipTime = this.world.getTotalWorldTime();
        else for (int line = 0; line < 2; line++) for (int c = 0; c < CHARS; c++) this.was[line][c] = this.shown[line][c];
        if (flipped && this.mode == MODE_RUNNING && this.world.getTotalWorldTime() % 2 == 0)
            this.world.playSound(this.pos.getX() + 0.5, this.pos.getY() + 0.5, this.pos.getZ() + 0.5, SoundEvents.UI_BUTTON_CLICK, SoundCategory.BLOCKS, 0.08F, 2.0F, false);
    }

    /** boards saved with 8 flaps per block: read the row's old text back and lay it out again in Create's flap size */
    private void relayoutLegacyRow() {
        StringBuilder[] old = {new StringBuilder(), new StringBuilder()};
        java.util.List<TileEntityFlapDisplay> row = new java.util.ArrayList<>();
        forRow(this.world, this.pos, d -> { row.add(d); for (int l = 0; l < 2; l++) old[l].append(new String(d.target[l])); });
        for (TileEntityFlapDisplay d : row) d.layoutVersion = 2;
        for (int l = 0; l < 2; l++) {
            // the old layout padded "LEFT    RIGHT"; keep the gap as a column break so RIGHT stays flush right
            String t = old[l].toString().trim().replaceAll(" {2,}", "\t");
            writeLine(this.world, this.pos, l, t);
        }
    }

    @Override
    protected boolean isNoisy() { return false; }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        for (int l = 0; l < 2; l++) {
            nbt.setString("L" + l, new String(this.target[l]));
            nbt.setString("S" + l, new String(this.committed[l]));
            if (this.colour[l] >= 0) nbt.setByte("C" + l, (byte) this.colour[l]);
            if (this.glow[l]) nbt.setBoolean("G" + l, true);
        }
        if (this.staticLabel) nbt.setBoolean("Static", true);
        nbt.setByte("Layout", (byte) this.layoutVersion);
        nbt.setByte("RowI", (byte) this.rowIndex);
        nbt.setByte("RowN", (byte) this.rowSize);
        return nbt;
    }

    private static void readLine(char[] into, String raw) {
        String s = pad(raw.toUpperCase(), 0);
        for (int c = 0; c < CHARS; c++) into[c] = FLAPS.indexOf(s.charAt(c)) >= 0 ? s.charAt(c) : ' ';
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        boolean legacy = !nbt.hasKey("S0");     // saved before the board became kinetic: keep it readable
        for (int l = 0; l < 2; l++) {
            readLine(this.target[l], nbt.getString("L" + l));
            readLine(this.committed[l], nbt.getString(legacy ? "L" + l : "S" + l));
            this.colour[l] = nbt.hasKey("C" + l) ? nbt.getByte("C" + l) : -1;
            this.glow[l] = nbt.getBoolean("G" + l);
        }
        this.staticLabel = legacy || nbt.getBoolean("Static");
        this.layoutVersion = nbt.getByte("Layout");
        this.rowIndex = nbt.getByte("RowI");
        this.rowSize = Math.max(1, nbt.getByte("RowN"));
    }

    @Override
    public void writePacket(TrackedByteBuf buf) throws IOException {
        super.writePacket(buf);
        buf.writeByte(this.mode);
        buf.writeByte(this.rowIndex);
        buf.writeByte(this.rowSize);
        for (int l = 0; l < 2; l++) {
            for (int c = 0; c < CHARS; c++) buf.writeByte(this.committed[l][c]);
            buf.writeByte(this.colour[l]);
            buf.writeBoolean(this.glow[l]);
        }
    }

    @Override
    public void readPacket(ByteBuf buf) throws IOException {
        super.readPacket(buf);
        this.mode = buf.readByte();
        this.rowIndex = buf.readByte();
        this.rowSize = Math.max(1, buf.readByte());
        for (int l = 0; l < 2; l++) {
            for (int c = 0; c < CHARS; c++) this.committed[l][c] = (char) buf.readByte();
            this.colour[l] = buf.readByte();
            this.glow[l] = buf.readBoolean();
        }
        if (!this.clientSeen) {             // first look at a board: show what it shows, no flipping in from blank
            this.clientSeen = true;
            for (int l = 0; l < 2; l++) {
                System.arraycopy(this.committed[l], 0, this.shown[l], 0, CHARS);
                System.arraycopy(this.committed[l], 0, this.was[l], 0, CHARS);
            }
        }
    }

    /** text colour of a line (Create's default cream, or the dye's colour) */
    public int lineColour(int line) {
        return this.colour[line] < 0 ? 0xD3C6BA : EnumDyeColor.byMetadata(this.colour[line]).getColorValue();
    }
}
