package nl.melonstudios.create.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import nl.melonstudios.create.gui.style.CreateGui;
import nl.melonstudios.create.gui.style.ScrollInput;
import nl.melonstudios.create.init.BlockInit;
import nl.melonstudios.create.network.CreateLegacyPacketManager;
import nl.melonstudios.create.network.CreateLegacySPackets;
import nl.melonstudios.create.tileentity.TileEntitySequencedGearshift;
import nl.melonstudios.create.tileentity.TileEntitySequencedGearshift.Instruction;
import nl.melonstudios.create.tileentity.TileEntitySequencedGearshift.Type;
import org.lwjgl.input.Mouse;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Sequenced Gearshift, laid out like Create's SequencedGearshiftScreen (MIT): 173x161 window, 5 rows of
 * [instruction][value][speed] scroll inputs at x+30 / +88 / +118, confirm button at the bottom right, the block
 * drawn big beside the window, settings sent when the screen closes.
 */
public class GuiSequencedGearshift extends GuiScreen {
    private static final int W = 173, H = 161, ROW = 22, ROWS = 5;
    private static final List<String> INSTRUCTIONS = Arrays.asList("Turn by angle", "Turn for distance", "Time Delay",
            "Await new Redstone Pulse", "End");
    private static final List<String> SHORT = Arrays.asList("Turn", "Move", "Wait", "Pulse", "End");
    private static final List<String> SPEEDS = Arrays.asList(">>", "->", "<-", "<<");
    private static final List<String> SPEED_NAMES = Arrays.asList("Fast Forward", "Forward", "Reverse", "Fast Reverse");
    private static final String[] PARAM = {"Rotated angle", "Distance", "Duration", "", ""};

    private final BlockPos pos;
    private final List<Instruction> rows = new ArrayList<>();
    private final List<ScrollInput[]> inputs = new ArrayList<>();
    private final ItemStack rendered = new ItemStack(BlockInit.SEQUENCED_GEARSHIFT);
    private int left, top;
    private boolean sent;

    private GuiSequencedGearshift(BlockPos pos, List<Instruction> src) {
        this.pos = pos;
        for (Instruction in : src) this.rows.add(new Instruction(in.type, in.value, in.modifier));
        if (this.rows.isEmpty()) this.rows.add(new Instruction(Type.TURN_ANGLE, 90, 1));
    }

    public static void open(BlockPos pos, List<Instruction> src) { Minecraft.getMinecraft().displayGuiScreen(new GuiSequencedGearshift(pos, src)); }

    @Override
    public void initGui() {
        this.left = (this.width - W) / 2 - 20;     // Create: setWindowOffset(-20, 0) to make room for the big block
        this.top = (this.height - H) / 2;
        this.inputs.clear();
        for (int r = 0; r < this.rows.size() && r < ROWS; r++) this.inputs.add(rowInputs(r));
    }

    private ScrollInput[] rowInputs(int r) {
        final int row = r;
        int x = this.left + 30, y = this.top + 20 + ROW * r;
        Instruction in = this.rows.get(r);
        ScrollInput type = new ScrollInput(x, y, 50, 18).options(INSTRUCTIONS).titled("Instruction").setState(in.type.ordinal())
                .calling(s -> instructionChanged(row, s));
        ScrollInput value = new ScrollInput(x + 58, y, 28, 18).calling(s -> this.rows.get(row).value = s);
        ScrollInput speed = new ScrollInput(x + 88, y, 28, 18).options(SPEED_NAMES).titled("Speed").setState(in.modifier)
                .calling(s -> this.rows.get(row).modifier = s);
        ScrollInput[] set = {type, value, speed};
        updateParams(row, set);
        return set;
    }

    private void updateParams(int row, ScrollInput[] set) {
        Instruction in = this.rows.get(row);
        int t = in.type.ordinal();
        boolean hasValue = in.type == Type.TURN_ANGLE || in.type == Type.TURN_DISTANCE || in.type == Type.DELAY;
        boolean hasSpeed = in.type == Type.TURN_ANGLE || in.type == Type.TURN_DISTANCE;
        set[1].visible = hasValue;
        if (hasValue) {
            set[1].range(1, TileEntitySequencedGearshift.MAX[t]).titled(PARAM[t]).shiftStep(TileEntitySequencedGearshift.STEP[t]).setState(in.value);
            if (in.type == Type.DELAY)      // Create's delay steps: ticks below 1 s, then whole seconds
                set[1].stepFunction(signed -> {
                    int v = this.rows.get(row).value - (signed < 0 ? 1 : 0);
                    boolean shift = Math.abs(signed) > 1;
                    return v < 20 ? (shift ? 20 : 1) : (shift ? 100 : 20);
                });
        }
        set[2].visible = hasSpeed;
    }

    private void instructionChanged(int row, int state) {
        Instruction in = this.rows.get(row);
        in.type = Type.values()[state];
        in.value = TileEntitySequencedGearshift.DEFAULT[state];
        // Create keeps 5 rows; an End hides nothing here but rows after it stop mattering. Growing: add a row when the
        // last one stops being End and there is room.
        if (row == this.rows.size() - 1 && in.type != Type.END && this.rows.size() < ROWS)
            this.rows.add(new Instruction(Type.END, 0, 1));
        this.initGui();
    }

    private static String format(Instruction in) {
        switch (in.type) {
            case TURN_ANGLE: return in.value + "°";
            case TURN_DISTANCE: return in.value + "m";
            case DELAY: return in.value >= 20 ? (in.value / 20) + "s" : in.value + "t";
            default: return "";
        }
    }

    private static int stripV(Type t) {
        switch (t) {
            case TURN_ANGLE: case TURN_DISTANCE: return 184;   // SEQUENCER_INSTRUCTION (our sheet keeps it at y 184)
            case DELAY: return 60;
            case END: return 82;
            case AWAIT: return 162;
            default: return 104;
        }
    }

    @Override
    public void drawScreen(int mx, int my, float pt) {
        this.drawDefaultBackground();
        int x = this.left, y = this.top;
        CreateGui.blit(CreateGui.SEQUENCER, x, y, 0, 0, W, H);
        for (int r = 0; r < ROWS; r++) {
            int v = r < this.rows.size() ? stripV(this.rows.get(r).type) : 104;
            CreateGui.blit(CreateGui.SEQUENCER, x, y + 16 + r * ROW, 0, v, 162, 22);
        }
        for (int r = 0; r < this.rows.size() && r < ROWS; r++) {
            Instruction in = this.rows.get(r);
            int ly = y + 26 + r * ROW - 1;
            this.fontRenderer.drawStringWithShadow(SHORT.get(in.type.ordinal()), x + 36, ly, CreateGui.LABEL);
            String val = format(in);
            if (!val.isEmpty()) this.fontRenderer.drawStringWithShadow(val, x + 90 + (12 - this.fontRenderer.getStringWidth(val) / 2), ly, CreateGui.LABEL);
            if (in.type == Type.TURN_ANGLE || in.type == Type.TURN_DISTANCE)
                this.fontRenderer.drawStringWithShadow(SPEEDS.get(in.modifier), x + 127, ly, CreateGui.LABEL);
        }
        String title = "Sequenced Gearshift";
        this.fontRenderer.drawString(title, x + (W - 8) / 2 - this.fontRenderer.getStringWidth(title) / 2, y + 4, CreateGui.TITLE);

        // confirm button (Create's IconButton: grey, blue on hover)
        int bx = x + W - 33, by = y + H - 24;
        boolean hov = mx >= bx && my >= by && mx < bx + 18 && my < by + 18;
        CreateGui.button(hov ? (Mouse.isButtonDown(0) ? 2 : 1) : 0, bx, by);
        CreateGui.icon(CreateGui.I_CONFIRM, bx + 1, by + 1);

        CreateGui.bigItem(this.rendered, x + W + 6, y + H - 56, 5F);

        // hover outline + tooltip like Create's scroll inputs
        for (ScrollInput[] set : this.inputs)
            for (ScrollInput in : set)
                if (in.isHovered(mx, my)) {
                    drawRect(in.x, in.y, in.x + in.w, in.y + 1, 0x60FFFFFF);
                    CreateGui.tooltip(this, in.tooltip(), mx, my);
                }
        if (hov) CreateGui.tooltip(this, java.util.Collections.singletonList("Confirm"), mx, my);
        super.drawScreen(mx, my, pt);
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel == 0) return;
        int mx = Mouse.getEventX() * this.width / this.mc.displayWidth, my = this.height - Mouse.getEventY() * this.height / this.mc.displayHeight - 1;
        for (ScrollInput[] set : this.inputs) for (ScrollInput in : set) if (in.scroll(mx, my, wheel, isShiftKeyDown())) return;
    }

    @Override
    protected void mouseClicked(int mx, int my, int button) throws IOException {
        super.mouseClicked(mx, my, button);
        int bx = this.left + W - 33, by = this.top + H - 24;
        if (button == 0 && mx >= bx && my >= by && mx < bx + 18 && my < by + 18) {
            this.mc.getSoundHandler().playSound(net.minecraft.client.audio.PositionedSoundRecord.getMasterRecord(net.minecraft.init.SoundEvents.UI_BUTTON_CLICK, 1F));
            this.mc.displayGuiScreen(null);
        }
    }

    /** like Create: the settings are sent when the screen closes, however it closes */
    @Override
    public void onGuiClosed() {
        if (this.sent) return;
        this.sent = true;
        List<Instruction> out = new ArrayList<>();
        for (Instruction in : this.rows) { out.add(in); if (in.type == Type.END) break; }
        CreateLegacyPacketManager.sendToServer(CreateLegacySPackets.SEQUENCER_CONFIG.create(this.pos, out));
    }

    @Override
    public boolean doesGuiPauseGame() { return false; }
}
