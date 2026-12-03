package nl.melonstudios.create.gui.style;

import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.IntUnaryOperator;

/**
 * Create's ScrollInput / SelectionScrollInput for 1.12: hover the field and scroll to change it, Shift for the bigger
 * step. Options = a selection list (the tooltip lists them with the current one marked, like Create).
 */
@SideOnly(Side.CLIENT)
public class ScrollInput {
    public final int x, y, w, h;
    public boolean visible = true;
    private int min, max, state, shiftStep = 1;
    private String title = "";
    private List<String> options;
    private IntConsumer callback = v -> { };
    private IntUnaryOperator step;    // optional custom step: given current value and direction sign -> step size

    public ScrollInput(int x, int y, int w, int h) { this.x = x; this.y = y; this.w = w; this.h = h; }

    public ScrollInput range(int min, int maxInclusive) { this.min = min; this.max = maxInclusive; this.state = clamp(this.state); return this; }
    public ScrollInput options(List<String> opts) { this.options = opts; return range(0, opts.size() - 1); }
    public ScrollInput titled(String t) { this.title = t; return this; }
    public ScrollInput shiftStep(int s) { this.shiftStep = s; return this; }
    public ScrollInput stepFunction(IntUnaryOperator f) { this.step = f; return this; }
    public ScrollInput calling(IntConsumer c) { this.callback = c; return this; }
    public ScrollInput setState(int s) { this.state = clamp(s); return this; }
    public int getState() { return state; }

    private int clamp(int v) { return Math.max(min, Math.min(max, v)); }

    public boolean isHovered(int mx, int my) { return visible && mx >= x && my >= y && mx < x + w && my < y + h; }

    /** @return true if consumed */
    public boolean scroll(int mx, int my, int wheel, boolean shift) {
        if (!isHovered(mx, my) || wheel == 0) return false;
        int dir = wheel > 0 ? 1 : -1;
        int amount = step != null ? step.applyAsInt(dir * (shift ? 2 : 1)) : (shift ? shiftStep : 1);
        int next = options != null ? Math.floorMod(state - min + dir, max - min + 1) + min : clamp(state + dir * amount);
        if (options == null && next == state) return true;
        state = next;
        callback.accept(state);
        return true;
    }

    /** Create's tooltip: title, then (selection) every option with the current one highlighted, then the hint */
    public List<String> tooltip() {
        List<String> l = new ArrayList<>();
        l.add(TextFormatting.WHITE + title);
        if (options != null) {
            for (int i = 0; i < options.size(); i++)
                l.add((i == state ? TextFormatting.WHITE + "-> " : TextFormatting.GRAY + "> ") + options.get(i));
        }
        l.add(TextFormatting.DARK_GRAY.toString() + TextFormatting.ITALIC + "Scroll to modify");
        if (options == null && shiftStep > 1) l.add(TextFormatting.DARK_GRAY.toString() + TextFormatting.ITALIC + "Hold Shift for bigger steps");
        return l;
    }
}
