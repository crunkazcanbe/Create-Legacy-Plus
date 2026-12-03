package nl.melonstudios.create.equipment;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.List;

/**
 * Create's item tooltips (TooltipHelper / ItemDescription): "Hold [Shift] for Summary", then the summary with
 * _highlighted_ words in gold, then each "condition" (gray) with its "behaviour" (indented). Keys:
 * {base}.tooltip.summary, {base}.tooltip.condition1..n, {base}.tooltip.behaviour1..n
 */
@SideOnly(Side.CLIENT)
public final class EquipTooltip {
    public static void add(String base, List<String> tooltip) {
        if (!I18n.hasKey(base + ".tooltip.summary")) return;
        if (!GuiScreen.isShiftKeyDown()) {
            tooltip.add(TextFormatting.DARK_GRAY + "Hold [" + TextFormatting.GRAY + "Shift" + TextFormatting.DARK_GRAY + "] for Summary");
            return;
        }
        tooltip.add(TextFormatting.DARK_GRAY + "Hold [" + TextFormatting.WHITE + "Shift" + TextFormatting.DARK_GRAY + "] for Summary");
        tooltip.addAll(wrap(I18n.format(base + ".tooltip.summary"), TextFormatting.GRAY, ""));
        for (int i = 1; I18n.hasKey(base + ".tooltip.condition" + i); i++) {
            tooltip.add("");
            tooltip.add(TextFormatting.GRAY + I18n.format(base + ".tooltip.condition" + i));
            if (I18n.hasKey(base + ".tooltip.behaviour" + i))
                tooltip.addAll(wrap(I18n.format(base + ".tooltip.behaviour" + i), TextFormatting.GRAY, " "));
        }
    }

    /** _word_ -> gold, wrapped at ~40 characters like Create */
    private static List<String> wrap(String text, TextFormatting base, String indent) {
        StringBuilder sb = new StringBuilder();
        boolean hi = false;
        for (String part : text.split("_", -1)) {
            sb.append(hi ? TextFormatting.GOLD : base).append(part);
            hi = !hi;
        }
        List<String> lines = new java.util.ArrayList<>();
        StringBuilder line = new StringBuilder(indent);
        int visible = 0;
        String last = base.toString();
        for (String word : sb.toString().split(" ")) {
            int len = TextFormatting.getTextWithoutFormattingCodes(word).length();
            if (visible > 0 && visible + len > 38) {
                lines.add(line.toString());
                line = new StringBuilder(indent).append(last);
                visible = 0;
            }
            line.append(word).append(' ');
            visible += len + 1;
            int idx = word.lastIndexOf('§');
            if (idx >= 0 && idx + 1 < word.length()) last = word.substring(idx, idx + 2);
        }
        if (visible > 0) lines.add(line.toString());
        return lines;
    }

    private EquipTooltip() { }
}
