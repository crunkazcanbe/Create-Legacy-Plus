package nl.melonstudios.create.loconautics;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.inventory.Slot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.init.ItemInit;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Loconautics 0.1.5-indev.472 bogey building (Lycoris, code MIT; our own art): a Boiler Bogey is built from piece items,
 * chassis -> piston frame -> wheels -> pistons -> valve motion (+ coupling rods from two wheel pairs). Every piece and the
 * wheels carry a colour (16 dyes + andesite / brass / copper / industrial / zinc). The Bogey Toolbox (empty-hand click) shows
 * the pieces, recolours them and switches the gauge. Port of BogeyPiece / BogeyPieces / BogeyPieceHandler / toolbox screen.
 */
public final class BogeyPieces {
    private BogeyPieces() { }

    public static final String BASE = "industrial", WHEELS = "wheels";
    public static final List<String> COLORS = Boilers.colors();

    public enum Piece {
        RODS("coupling_rods", "Coupling Rods"), PISTONS("piston_set", "Piston Set"), VALVE("valve_motion", "Valve Motion"),
        FRAME("piston_frame", "Piston Frame"), CHASSIS("bogey_chassis", "Bogey Chassis");
        public final String id, title;
        Piece(String id, String title) { this.id = id; this.title = title; }

        /** what has to be on the bogey before this piece goes on (upstream BogeyPiece.needs) */
        public List<String> needs(BoilerBogey.TE b) {
            List<String> out = new ArrayList<>();
            if (this == FRAME && b.piece(CHASSIS) == null) out.add(CHASSIS.title);
            if ((this == VALVE || this == RODS) && b.piece(PISTONS) == null) out.add(PISTONS.title);
            if (this == PISTONS) {
                if (b.piece(FRAME) == null) out.add(FRAME.title);
                if (b.pairs == 0) out.add("Train Wheels");
            }
            return out;
        }

        /** what this piece holds in place (it comes off only after those) */
        public boolean holds(BoilerBogey.TE b) {
            if (this == FRAME) return b.piece(PISTONS) != null;
            if (this == PISTONS) return b.piece(VALVE) != null || b.piece(RODS) != null;
            if (this == CHASSIS) return b.piece(FRAME) != null || b.pairs > 0;
            return false;
        }
    }

    /** a complete bogey drives: wheels, chassis, frame, pistons, valve motion, and coupling rods from two pairs on */
    public static boolean complete(BoilerBogey.TE b) {
        return b.pairs >= 1 && b.piece(Piece.FRAME) != null && b.piece(Piece.CHASSIS) != null && b.piece(Piece.PISTONS) != null
                && b.piece(Piece.VALVE) != null && (b.pairs < 2 || b.piece(Piece.RODS) != null);
    }

    @Nullable
    public static String nextStep(BoilerBogey.TE b) {
        if (b.piece(Piece.CHASSIS) == null) return Piece.CHASSIS.title;
        if (b.piece(Piece.FRAME) == null) return Piece.FRAME.title;
        if (b.pairs == 0) return "Train Wheels";
        for (Piece p : new Piece[]{Piece.PISTONS, Piece.VALVE}) if (b.piece(p) == null) return p.title;
        return b.pairs > 1 && b.piece(Piece.RODS) == null ? Piece.RODS.title : null;
    }

    // ---------------------------------------------------------------- items
    public static class PieceItem extends Item {
        @Nullable public final Piece piece;   // null = a train wheel pair
        public final String color;
        PieceItem(@Nullable Piece piece, String color) {
            this.piece = piece; this.color = color;
            String name = color + "_" + (piece == null ? "train_wheel" : piece.id);
            this.setRegistryName("create", name).setUnlocalizedName("create." + name).setCreativeTab(ItemInit.TAB_CREATE);
        }
        @Override
        public String getItemStackDisplayName(ItemStack st) {
            return colorName(this.color) + " " + (this.piece == null ? "Train Wheel" : this.piece.title);
        }
        @Override
        public void addInformation(ItemStack st, @Nullable World w, List<String> tip, net.minecraft.client.util.ITooltipFlag f) {
            tip.add(net.minecraft.util.text.TextFormatting.GRAY + (this.piece == null ? "A wheel pair for a Boiler Bogey" : "A Boiler Bogey piece: right-click the bogey"));
        }
    }

    static final Map<Piece, Map<String, PieceItem>> ITEMS = new LinkedHashMap<>();
    static final Map<String, PieceItem> WHEEL_ITEMS = new LinkedHashMap<>();

    /** called from LocoExtras' static init: 5 pieces x 21 colours + 20 coloured wheels (industrial = the old train_wheel) */
    static void register(List<Item> into) {
        for (Piece p : Piece.values()) {
            Map<String, PieceItem> m = new LinkedHashMap<>();
            for (String c : COLORS) { PieceItem i = new PieceItem(p, c); m.put(c, i); into.add(i); }
            ITEMS.put(p, m);
        }
        for (String c : COLORS) if (!c.equals(BASE)) { PieceItem i = new PieceItem(null, c); WHEEL_ITEMS.put(c, i); into.add(i); }
    }

    public static ItemStack stack(@Nullable Piece p, String color, int n) {
        if (p == null) return new ItemStack(color.equals(BASE) || !WHEEL_ITEMS.containsKey(color) ? LocoExtras.TRAIN_WHEEL : WHEEL_ITEMS.get(color), n);
        return new ItemStack(ITEMS.get(p).get(COLORS.contains(color) ? color : BASE), n);
    }

    /** the wheel colour an item stands for, or null when it is no wheel */
    @Nullable
    public static String wheelColor(ItemStack st) {
        if (st.getItem() == LocoExtras.TRAIN_WHEEL) return BASE;
        return st.getItem() instanceof PieceItem && ((PieceItem) st.getItem()).piece == null ? ((PieceItem) st.getItem()).color : null;
    }

    static String colorName(String c) {
        String s = c.equals("silver") ? "light gray" : c.replace('_', ' ');
        StringBuilder b = new StringBuilder();
        for (String w : s.split(" ")) b.append(b.length() > 0 ? " " : "").append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        return b.toString();
    }

    /** render / icon tint; industrial = untinted so the original bogey keeps its look */
    public static int tint(String color) {
        if (color == null || BASE.equals(color)) return 0xFFFFFF;
        int c = Boilers.rgb(color);   // lighten a bit so dark dyes stay readable on dark metal
        int r = (c >> 16 & 255) / 2 + 128, g = (c >> 8 & 255) / 2 + 128, b = (c & 255) / 2 + 128;
        return r << 16 | g << 8 | b;
    }

    // ---------------------------------------------------------------- the Bogey Toolbox (container + screen)
    /** slot order as upstream's BoilerBogeyMenu.SLOT_PIECES: chassis, frame, wheels, pistons, valve, rods */
    static final Piece[] SLOTS = {Piece.CHASSIS, Piece.FRAME, null, Piece.PISTONS, Piece.VALVE, Piece.RODS};
    public static final int GUI_ID = 140;

    public static class Toolbox extends Container {
        final BoilerBogey.TE bogey;
        final IInventory view = new InventoryBasic("toolbox", false, SLOTS.length);

        public Toolbox(EntityPlayer p, BoilerBogey.TE bogey) {
            this.bogey = bogey;
            for (int i = 0; i < SLOTS.length; i++) {
                final int k = i;
                this.addSlotToContainer(new Slot(this.view, i, 26 + i * 22, 30) {
                    @Override public ItemStack getStack() { return Toolbox.this.shown(k); }
                    @Override public boolean isItemValid(ItemStack st) { return Toolbox.this.fits(k, st); }
                    @Override public int getSlotStackLimit() { return SLOTS[k] == null ? BoilerBogey.MAX_PAIRS : 1; }
                    @Override public int getItemStackLimit(ItemStack st) { return this.getSlotStackLimit(); }
                    @Override public void putStack(ItemStack st) { Toolbox.this.set(k, st); }
                    @Override public ItemStack decrStackSize(int n) { return Toolbox.this.take(k, n); }
                    @Override public boolean canTakeStack(EntityPlayer pl) { return !Toolbox.this.take(k, 1, true).isEmpty(); }
                    @Override public void onSlotChanged() { }
                });
            }
            for (int r = 0; r < 3; r++) for (int c = 0; c < 9; c++) this.addSlotToContainer(new Slot(p.inventory, 9 + r * 9 + c, 8 + c * 18, 84 + r * 18));
            for (int c = 0; c < 9; c++) this.addSlotToContainer(new Slot(p.inventory, c, 8 + c * 18, 142));
        }

        ItemStack shown(int k) {
            Piece p = SLOTS[k];
            if (p == null) return this.bogey.pairs == 0 ? ItemStack.EMPTY : stack(null, this.bogey.wheelColor, this.bogey.pairs);
            String c = this.bogey.piece(p);
            return c == null ? ItemStack.EMPTY : stack(p, c, 1);
        }

        boolean fits(int k, ItemStack st) {
            Piece p = SLOTS[k];
            if (p == null) {
                String c = wheelColor(st);
                return c != null && this.bogey.piece(Piece.CHASSIS) != null && this.bogey.pairs < BoilerBogey.MAX_PAIRS && (this.bogey.pairs == 0 || c.equals(this.bogey.wheelColor));
            }
            return st.getItem() instanceof PieceItem && ((PieceItem) st.getItem()).piece == p && this.bogey.piece(p) == null && p.needs(this.bogey).isEmpty();
        }

        void set(int k, ItemStack st) {
            Piece p = SLOTS[k];
            if (p == null) {
                if (st.isEmpty()) { this.bogey.pairs = 0; }
                else { this.bogey.pairs = Math.min(BoilerBogey.MAX_PAIRS, st.getCount()); this.bogey.wheelColor = wheelColor(st) == null ? BASE : wheelColor(st); }
            } else this.bogey.setPiece(p, st.isEmpty() || !(st.getItem() instanceof PieceItem) ? null : ((PieceItem) st.getItem()).color);
            if (!this.bogey.getWorld().isRemote) this.bogey.changed();
        }

        ItemStack take(int k, int n) { return this.take(k, n, false); }

        ItemStack take(int k, int n, boolean simulate) {
            Piece p = SLOTS[k];
            if (p == null) {
                int keep = this.bogey.piece(Piece.PISTONS) != null ? 1 : 0;   // the pistons hold the last pair on
                int m = Math.min(n, this.bogey.pairs - keep);
                if (m <= 0) return ItemStack.EMPTY;
                ItemStack out = stack(null, this.bogey.wheelColor, m);
                if (!simulate) { this.bogey.pairs -= m; if (!this.bogey.getWorld().isRemote) this.bogey.changed(); }
                return out;
            }
            String c = this.bogey.piece(p);
            if (c == null || p.holds(this.bogey)) return ItemStack.EMPTY;
            if (!simulate) { this.bogey.setPiece(p, null); if (!this.bogey.getWorld().isRemote) this.bogey.changed(); }
            return stack(p, c, 1);
        }

        @Override public boolean canInteractWith(EntityPlayer p) { return !this.bogey.isInvalid() && p.getDistanceSq(this.bogey.getPos()) < 64; }

        /** shift-click from the inventory: into the first slot that takes it */
        @Override
        public ItemStack transferStackInSlot(EntityPlayer p, int index) {
            Slot s = this.inventorySlots.get(index);
            if (index < SLOTS.length || !s.getHasStack()) return ItemStack.EMPTY;
            ItemStack st = s.getStack();
            for (int k = 0; k < SLOTS.length; k++) {
                if (!this.fits(k, st)) continue;
                if (SLOTS[k] == null) { this.bogey.wheelColor = wheelColor(st); this.bogey.pairs++; }
                else this.bogey.setPiece(SLOTS[k], ((PieceItem) st.getItem()).color);
                st.shrink(1);
                s.onSlotChanged();
                if (!p.world.isRemote) this.bogey.changed();
                return ItemStack.EMPTY;
            }
            return ItemStack.EMPTY;
        }

        /** buttons: 0..5 next colour of a slot, 10..15 previous colour, 20 gauge (standard / narrow / wide) */
        @Override
        public boolean enchantItem(EntityPlayer p, int id) {
            if (id == 20) { this.bogey.gauge = (this.bogey.gauge + 1) % 3; this.bogey.changed(); return true; }
            int k = id % 10, step = id >= 10 ? -1 : 1;
            if (k >= SLOTS.length) return false;
            Piece pc = SLOTS[k];
            String now = pc == null ? (this.bogey.pairs > 0 ? this.bogey.wheelColor : null) : this.bogey.piece(pc);
            if (now == null) return false;
            String next = COLORS.get(Math.floorMod(COLORS.indexOf(now) + step, COLORS.size()));
            if (pc == null) this.bogey.wheelColor = next; else this.bogey.setPiece(pc, next);
            this.bogey.changed();
            return true;
        }
    }

    @SideOnly(Side.CLIENT)
    public static class ToolboxScreen extends GuiContainer {
        static final String[] GAUGES = {"Standard", "Narrow", "Wide"};
        final Toolbox box;
        public ToolboxScreen(Toolbox box) { super(box); this.box = box; this.xSize = 176; this.ySize = 166; }

        @Override
        public void initGui() {
            super.initGui();
            for (int i = 0; i < SLOTS.length; i++) {
                this.buttonList.add(new GuiButton(10 + i, this.guiLeft + 25 + i * 22, this.guiTop + 49, 9, 12, "<"));
                this.buttonList.add(new GuiButton(i, this.guiLeft + 34 + i * 22, this.guiTop + 49, 9, 12, ">"));
            }
            this.buttonList.add(new GuiButton(20, this.guiLeft + 110, this.guiTop + 4, 60, 14, ""));
        }

        @Override
        protected void actionPerformed(GuiButton b) {
            this.mc.playerController.sendEnchantPacket(this.box.windowId, b.id);
        }

        @Override
        public void drawScreen(int mx, int my, float pt) {
            for (GuiButton b : this.buttonList) if (b.id == 20) b.displayString = GAUGES[Math.floorMod(this.box.bogey.gauge, 3)];
            this.drawDefaultBackground();
            super.drawScreen(mx, my, pt);
            this.renderHoveredToolTip(mx, my);
        }

        @Override
        protected void drawGuiContainerBackgroundLayer(float pt, int mx, int my) {
            int x = this.guiLeft, y = this.guiTop;
            drawRect(x, y, x + this.xSize, y + this.ySize, 0xFF3A3F44);              // industrial iron plate
            drawRect(x + 2, y + 2, x + this.xSize - 2, y + this.ySize - 2, 0xFF6B7176);
            drawRect(x + 4, y + 20, x + this.xSize - 4, y + 66, 0xFF4E5459);
            for (int i = 0; i < SLOTS.length; i++) {
                int sx = x + 25 + i * 22, sy = y + 29;
                drawRect(sx, sy, sx + 18, sy + 18, 0xFF8B8B8B);
                drawRect(sx + 1, sy + 1, sx + 17, sy + 17, 0xFF373737);
            }
            for (Slot s : this.box.inventorySlots) {
                if (s.slotNumber < SLOTS.length) continue;
                drawRect(x + s.xPos - 1, y + s.yPos - 1, x + s.xPos + 17, y + s.yPos + 17, 0xFF8B8B8B);
                drawRect(x + s.xPos, y + s.yPos, x + s.xPos + 16, y + s.yPos + 16, 0xFF373737);
            }
        }

        @Override
        protected void drawGuiContainerForegroundLayer(int mx, int my) {
            this.fontRenderer.drawString("Bogey Toolbox", 8, 7, 0xFFFFFF);
            String next = nextStep(this.box.bogey);
            this.fontRenderer.drawString(next == null ? "Complete: ready to drive" : "Next: " + next, 8, 69, next == null ? 0x9CFF9C : 0xFFD27A);
            for (int i = 0; i < SLOTS.length; i++) {
                if (mx >= this.guiLeft + 25 + i * 22 && mx < this.guiLeft + 43 + i * 22 && my >= this.guiTop + 29 && my < this.guiTop + 47 && this.box.shown(i).isEmpty())
                    this.drawHoveringText(SLOTS[i] == null ? "Train Wheels (0-4 pairs)" : SLOTS[i].title, mx - this.guiLeft, my - this.guiTop);
            }
        }
    }
}
