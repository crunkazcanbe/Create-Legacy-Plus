package nl.melonstudios.create.nuclear;

import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The control desk's SCADA panel, drawn after the original's (tan desk frame, PLANT / CORE / POWER / Trends tabs, Link,
 * brass pressure + temperature dials, readout rows with bars, trend chart, spent fuel / containment, event log, state
 * box with lamps, START, SCRAM, PUMP, control-rod slider). All drawn in code: no texture of the original is used.
 */
@SideOnly(Side.CLIENT)
public class DeskGui extends GuiContainer {
    static final int W = 384, H = 200;
    static final int TAN = 0xFFD9BC8C, TAN_HI = 0xFFEDD9B0, BROWN = 0xFF6B4E2A, INK = 0xFF3A2A16, SCREEN = 0xFF0E1712, GRID = 0xFF1F3A2A,
            GREEN = 0xFF5CFF7A, BRASS = 0xFFB58B3A, RED = 0xFFE04030, AMBER = 0xFFFFB030, CYAN = 0xFF60D0FF, YELLOW = 0xFFF0E060;
    static final String[] TABS = {"PLANT", "CORE", "POWER", "Trends"};
    static final int[] TAB_X = {8, 50, 88, 130}, TAB_W = {40, 36, 40, 42};

    final DeskContainer c;
    int tab;
    float scale = 1; int ox, oy;
    int dragRods = -1;

    public DeskGui(DeskContainer c) { super(c); this.c = c; this.xSize = W; this.ySize = H; }

    ReactorTE reactor() {
        BlockPos l = this.c.desk.link;
        if (l == null || this.mc.world == null) return null;
        TileEntity te = this.mc.world.getTileEntity(l);
        return te instanceof ReactorTE ? (ReactorTE) te : null;
    }

    // ------------------------------------------------------------------ input
    private int mx(int x) { return (int) ((x - this.ox) / this.scale); }
    private int my(int y) { return (int) ((y - this.oy) / this.scale); }
    private static boolean in(int x, int y, int rx, int ry, int rw, int rh) { return x >= rx && y >= ry && x < rx + rw && y < ry + rh; }
    private void send(int id) { this.mc.playerController.sendEnchantPacket(this.c.windowId, id); }

    @Override
    protected void mouseClicked(int x0, int y0, int button) {
        int x = this.mx(x0), y = this.my(y0);
        for (int i = 0; i < 4; i++) if (in(x, y, TAB_X[i], 16, TAB_W[i], 13)) { this.tab = i; this.click(); return; }
        if (in(x, y, 330, 4, 46, 12)) { this.send(DeskContainer.LINK); this.click(); return; }
        if (in(x, y, 302, 66, 48, 14)) { this.send(DeskContainer.START); this.click(); return; }
        if (in(x, y, 352, 66, 26, 14)) { this.send(DeskContainer.AUTO); this.click(); return; }
        if (in(x, y, 302, 84, 76, 16)) { this.send(DeskContainer.SCRAM); this.click(); return; }
        if (in(x, y, 302, 104, 36, 14)) { this.send(DeskContainer.PUMP); this.click(); return; }
        if (in(x, y, 342, 104, 36, 14)) { this.send(DeskContainer.RELIEF); this.click(); return; }
        if (in(x, y, 300, 132, 80, 14)) { this.dragRods = this.rodsAt(x); return; }
    }
    @Override protected void mouseClickMove(int x0, int y0, int b, long t) { if (this.dragRods >= 0) this.dragRods = this.rodsAt(this.mx(x0)); }
    @Override protected void mouseReleased(int x0, int y0, int st) { if (this.dragRods >= 0) { this.send(DeskContainer.RODS + this.dragRods); this.dragRods = -1; } }
    private int rodsAt(int x) { return Math.max(0, Math.min(100, Math.round((x - 304) / 72f * 100))); }
    private void click() { this.mc.getSoundHandler().playSound(net.minecraft.client.audio.PositionedSoundRecord.getMasterRecord(net.minecraft.init.SoundEvents.UI_BUTTON_CLICK, 1F)); }

    @Override protected void drawGuiContainerBackgroundLayer(float pt, int x, int y) { }

    // ------------------------------------------------------------------ draw
    @Override
    public void drawScreen(int mouseX, int mouseY, float pt) {
        this.drawDefaultBackground();
        this.scale = Math.min(1f, Math.min((this.width - 8) / (float) W, (this.height - 8) / (float) H));
        this.ox = (int) ((this.width - W * this.scale) / 2); this.oy = (int) ((this.height - H * this.scale) / 2);
        GlStateManager.pushMatrix();
        GlStateManager.translate(this.ox, this.oy, 0);
        GlStateManager.scale(this.scale, this.scale, 1);
        ReactorTE r = this.reactor();
        this.frame();
        if (r == null) {
            box(6, 32, 292, 162, SCREEN);
            this.text("No reactor linked.", 16, 44, AMBER);
            this.text("Build the reactor within 24 blocks, then press Link.", 16, 58, GREEN);
        } else {
            switch (this.tab) {
                case 0: this.plant(r); break;
                case 1: this.core(r); break;
                case 2: this.powerTab(r); break;
                default: this.chart(r, 6, 32, 292, 162, true);
            }
        }
        this.controls(r);
        int x = this.mx(mouseX), y = this.my(mouseY);
        GlStateManager.popMatrix();
        String tip = in(x, y, 300, 128, 80, 30) ? "How deep the rods sit. 100 percent is shut down. Pull them out slowly."
                : in(x, y, 302, 66, 48, 14) ? "START: clears a SCRAM and lets the rods go to the slider"
                : in(x, y, 352, 66, 26, 14) ? "Safety Operator: pump, relief valve, rods in a little, then SCRAM"
                : in(x, y, 302, 84, 76, 16) ? "SCRAM: all rods in, now"
                : in(x, y, 302, 104, 36, 14) ? "Feedwater pump (Cold Leg nozzles)"
                : in(x, y, 342, 104, 36, 14) ? "Relief valve (Relief nozzles). Opens by itself above " + (int) ReactorTE.RELIEF_AUTO + " bar"
                : in(x, y, 330, 4, 46, 12) ? "Link to the nearest reactor" : null;
        if (tip != null) this.drawHoveringText(Arrays.asList(tip.split("(?<=\\.) ")), mouseX, mouseY);
    }

    private void frame() {
        box(0, 0, W, H, BROWN);
        Gui2.rect(2, 2, W - 4, H - 4, TAN);
        Gui2.rect(2, 2, W - 4, 1, TAN_HI); Gui2.rect(2, 2, 1, H - 4, TAN_HI);
        this.fontRenderer.drawString("Control Desk", 8, 5, INK);
        for (int i = 0; i < 4; i++) {
            boolean on = i == this.tab;
            box(TAB_X[i], 16, TAB_W[i], 13, BROWN);
            Gui2.rect(TAB_X[i] + 1, 17, TAB_W[i] - 2, 11, on ? TAN_HI : 0xFFC9A874);
            this.fontRenderer.drawString(TABS[i], TAB_X[i] + (TAB_W[i] - this.fontRenderer.getStringWidth(TABS[i])) / 2, 19, on ? INK : 0xFF5A4326);
        }
        // the radiation badge on a brass cog, then Link
        Gui2.disc(312, 10, 8, BRASS); Gui2.disc(312, 10, 5.5, YELLOW);
        for (int k = 0; k < 3; k++) Gui2.sector(312, 10, 1.3, 5, k * 120 - 90 - 30, k * 120 - 90 + 30, INK);
        Gui2.disc(312, 10, 1.1, INK);
        box(330, 4, 46, 12, BROWN); Gui2.rect(331, 5, 44, 10, TAN_HI);
        this.fontRenderer.drawString("Link", 342, 6, INK);
    }

    private void controls(ReactorTE r) {
        String st = r == null ? "No link" : r.melted ? "MELTDOWN" : r.state;
        int col = r == null ? AMBER : r.scrammed || r.melted ? RED : r.alarm ? AMBER : GREEN;
        box(302, 32, 76, 16, SCREEN);
        this.fontRenderer.drawString(st, 306, 36, col);
        boolean crit = r != null && "Critical".equals(r.state), alarm = r != null && r.alarm, scram = r != null && (r.scrammed || r.melted);
        Gui2.disc(310, 58, 4.5, 0xFF2A1E10); Gui2.disc(310, 58, 3.5, crit ? 0xFF7CFF90 : 0xFF2E4A30);
        Gui2.disc(326, 58, 4.5, 0xFF2A1E10); Gui2.disc(326, 58, 3.5, alarm ? AMBER : 0xFF4A3A1E);
        Gui2.disc(342, 58, 4.5, 0xFF2A1E10); Gui2.disc(342, 58, 3.5, scram ? RED : 0xFF4A2420);
        this.button(302, 66, 48, 14, "START", 0xFF3FA548, 0xFFB8FFB0);
        this.button(352, 66, 26, 14, "AUTO", r != null && r.auto ? 0xFF3F7FA5 : 0xFF6A5A46, 0xFFE0F0FF);
        this.button(302, 84, 76, 16, "SCRAM", 0xFFC8302A, 0xFFFFD0C0);
        this.button(302, 104, 36, 14, "PUMP", r != null && r.pump ? 0xFF3A78D8 : 0xFF5A6E90, 0xFFDDEEFF);
        this.button(342, 104, 36, 14, "VALVE", r != null && r.relief ? 0xFFD08030 : 0xFF7A6A56, 0xFFFFF0D0);
        this.fontRenderer.drawString("Control rods", 302, 124, INK);
        int v = this.dragRods >= 0 ? this.dragRods : r == null ? 100 : Math.round(r.rodSet * 100);
        box(302, 136, 76, 6, BROWN); Gui2.rect(303, 137, 74, 4, 0xFF8A6A3A);
        int kx = 304 + Math.round(v / 100f * 72);
        box(kx - 3, 132, 7, 14, INK); Gui2.rect(kx - 2, 133, 5, 12, BRASS);
        this.fontRenderer.drawString(v + " %", 302, 150, INK);
        if (r != null) this.small("actual " + Math.round(r.rod * 100) + " %", 340, 151, 0xFF5A4326);
    }

    private void button(int x, int y, int w, int h, String s, int fill, int textCol) {
        box(x, y, w, h, 0xFF2A1E10);
        Gui2.rect(x + 1, y + 1, w - 2, h - 2, fill);
        Gui2.rect(x + 1, y + 1, w - 2, 1, 0x40FFFFFF);
        this.fontRenderer.drawString(s, x + (w - this.fontRenderer.getStringWidth(s)) / 2, y + (h - 8) / 2 + 1, textCol);
    }

    // ------------------------------------------------------------------ PLANT
    private void plant(ReactorTE r) {
        double p = r.pressure();
        this.dial(6, 32, "Temperature", r.temp, 0, 400, "°C", 285, 330);
        this.dial(78, 32, "Pressure", p, 0, 100, "BAR", 70, 85);
        box(6, 104, 70, 12, SCREEN); this.textR(Math.round(r.temp) + "°C", 72, 106, GREEN);
        box(78, 104, 70, 12, SCREEN); this.textR(String.format("%.0f bar", p), 144, 106, GREEN);
        this.row(118, "Rate", String.format("%+.2f dpm", r.rate), 0, 0);
        this.row(131, "Flux", String.format("%.1e", r.flux), Math.min(1, r.flux), 0xFFE08030);
        this.row(144, "Poisoning", Math.round(r.xenon * 50) + "%", r.xenon, 0xFFB060E0);
        this.row(157, "Steam", Math.round(r.steam) + " mB", Math.min(1, r.steam / r.steamCap), 0xFF40C060);
        this.row(170, "Coolant", Math.round(r.water) + " mB", Math.min(1, r.water / r.waterCap), 0xFF3A78D8);
        this.small(String.format("Boils at %.0f°C   Fuel %d/%d", r.tsat(), r.loaded(), r.channels.size()), 8, 185, INK);
        this.chart(r, 152, 32, 146, 78, false);
        this.pair(113, "Spent fuel", r.spent + " rods");
        this.pair(126, "Containment", "NONE");
        box(152, 140, 146, 54, SCREEN);
        int y = 143;
        for (String s : r.log) {
            if (y > 186) break;
            int sp = s.indexOf(' ');
            this.small(s.substring(0, sp), 155, y, GREEN);
            this.small(s.substring(sp + 1), 178, y, s.contains("SCRAM") || s.contains("MELT") || s.contains("EXPLO") || s.contains("DAMAGE") ? RED : s.startsWith("Safety", sp + 1) ? AMBER : GREEN);
            y += 7;
        }
    }
    private static int reached(ReactorTE r) { int n = 0; for (boolean b : r.reach) if (b) n++; return n; }

    private void row(int y, String label, String value, double bar, int barCol) {
        box(6, y, 142, 12, SCREEN);
        Gui2.rect(7, y + 1, 52, 10, 0xFF22303A);
        this.small(label, 9, y + 3, 0xFFD0D8E0);
        if (barCol != 0) Gui2.rect(60, y + 2, (int) Math.round(86 * Math.max(0, Math.min(1, bar))), 8, barCol);
        this.textR(value, 146, y + 2, barCol != 0 && bar > 0.6 ? 0xFFFFFFFF : GREEN);
    }
    private void pair(int y, String label, String value) {
        box(152, y, 146, 11, SCREEN);
        this.small(label, 155, y + 3, 0xFFD0D8E0);
        this.small(value, 296 - (int) (this.fontRenderer.getStringWidth(value) * 0.75), y + 3, GREEN);
    }

    /** a brass dial: green / yellow / red band, ticks, needle */
    private void dial(int x, int y, String title, double v, double lo, double hi, String unit, double warn, double danger) {
        box(x, y, 70, 70, 0xFF2A1E10);
        Gui2.rect(x + 1, y + 1, 68, 68, 0xFF3A2C1C);
        this.small(title, x + 3, y + 2, 0xFFBFA88A);
        double cx = x + 35, cy = y + 38;
        Gui2.disc(cx, cy, 28, BRASS); Gui2.disc(cx, cy, 25, 0xFFEFE4C8);
        double a0 = -225, a1 = 45;
        double aw = a0 + (a1 - a0) * (warn - lo) / (hi - lo), ad = a0 + (a1 - a0) * (danger - lo) / (hi - lo);
        Gui2.arc(cx, cy, 19, 23, a0, aw, 0xFF40A050); Gui2.arc(cx, cy, 19, 23, aw, ad, 0xFFE0C030); Gui2.arc(cx, cy, 19, 23, ad, a1, 0xFFD03828);
        for (int i = 0; i <= 10; i++) { double a = Math.toRadians(a0 + (a1 - a0) * i / 10); Gui2.line(cx + Math.cos(a) * 17, cy + Math.sin(a) * 17, cx + Math.cos(a) * 23, cy + Math.sin(a) * 23, 1, INK); }
        this.small(unit, (int) cx - (int) (this.fontRenderer.getStringWidth(unit) * 0.375), (int) cy + 8, INK);
        double a = Math.toRadians(a0 + (a1 - a0) * Math.max(0, Math.min(1.04, (v - lo) / (hi - lo))));
        Gui2.line(cx, cy, cx + Math.cos(a) * 21, cy + Math.sin(a) * 21, 2, 0xFF201810);
        Gui2.disc(cx, cy, 3, BRASS);
    }

    /** trend chart: temperature (red), reactor power (yellow), pressure (cyan); one minute */
    private void chart(ReactorTE r, int x, int y, int w, int h, boolean big) {
        box(x, y, w, h, SCREEN);
        for (int i = 1; i < 6; i++) Gui2.rect(x + i * w / 6, y + 1, 1, h - 2, GRID);
        for (int i = 1; i < 4; i++) Gui2.rect(x + 1, y + i * h / 4, w - 2, 1, GRID);
        int n = Math.min(ReactorTE.HIST, r.histN);
        float tMax = 400, pMax = (float) Math.max(1, r.pmax), bMax = 100;
        for (int i = 0; i < n; i++) { int k = (r.histN - n + i) % ReactorTE.HIST; tMax = Math.max(tMax, r.hist[0][k]); bMax = Math.max(bMax, r.hist[2][k]); pMax = Math.max(pMax, r.hist[1][k]); }
        float[] max = {tMax, pMax, bMax};
        int[] col = {RED, YELLOW, CYAN};
        for (int s = 0; s < 3; s++) {
            double px = -1, py = 0;
            for (int i = 0; i < n; i++) {
                int k = (r.histN - n + i) % ReactorTE.HIST;
                double xx = x + 2 + (w - 4) * (ReactorTE.HIST - n + i) / (double) (ReactorTE.HIST - 1);
                double yy = y + h - 2 - (h - 4) * Math.min(1, r.hist[s][k] / max[s]);
                if (px >= 0) Gui2.line(px, py, xx, yy, big ? 1.5 : 1, col[s]);
                px = xx; py = yy;
            }
        }
        String[] names = {"Temperature", "Reactor power", "Pressure"};
        String[] vals = {Math.round(tMax) + "°C", String.format("%.0f MW", pMax), Math.round(bMax) + " bar"};
        for (int s = 0; s < 3; s++) { Gui2.rect(x + 4, y + 4 + s * 7, 3, 3, col[s]); this.small(names[s] + (big ? "  (top " + vals[s] + ")" : ""), x + 9, y + 3 + s * 7, 0xFFD0D8E0); }
        this.small("-60s", x + 3, y + h - 8, 0xFF8AA090);
        this.small("0", x + w - 7, y + h - 8, 0xFF8AA090);
    }

    // ------------------------------------------------------------------ CORE
    private void core(ReactorTE r) {
        box(6, 32, 150, 162, SCREEN);
        this.small("Core map (top view)", 10, 35, 0xFFD0D8E0);
        int nx = r.max.getX() - r.min.getX() - 1, nz = r.max.getZ() - r.min.getZ() - 1;
        int cell = Math.max(4, Math.min(140 / Math.max(1, nx), 140 / Math.max(1, nz)));
        int gx = 6 + (150 - cell * nx) / 2, gy = 44 + (148 - cell * nz) / 2;
        Map<Integer, double[]> cols = new HashMap<>();   // column -> {channels, loaded, mean factor, reached}
        for (int i = 0; i < r.channels.size(); i++) {
            BlockPos c = r.channels.get(i);
            int key = (c.getX() - r.min.getX() - 1) * 64 + (c.getZ() - r.min.getZ() - 1);
            double[] d = cols.computeIfAbsent(key, k -> new double[4]);
            d[0]++; if (r.fuel.containsKey(c.toLong())) d[1]++; d[2] += r.factor[i]; if (r.reach[i]) d[3] = 1;
        }
        for (int i = 0; i < nx; i++) for (int k = 0; k < nz; k++) {
            int px = gx + i * cell, pz = gy + k * cell;
            Gui2.rect(px, pz, cell - 1, cell - 1, 0xFF1A2420);
            double[] d = cols.get(i * 64 + k);
            if (d == null) continue;
            double heat = d[1] / d[0] * Math.min(1, r.flux * 1.2) * (d[2] / d[0]) / 1.4;
            int fill = d[1] == 0 ? 0xFF404850 : Gui2.mix(0xFF2060A0, 0xFF60E0FF, Math.min(1, heat * 1.5));
            Gui2.rect(px + 1, pz + 1, cell - 3, cell - 3, fill);
            if (d[3] == 0) Gui2.rect(px + 1, pz + 1, cell - 3, 1, RED);
        }
        int y = 34;
        String[] l = {"Size " + r.dims(), "Fuel channels " + r.channels.size(), "Rods loaded " + r.loaded(), "Mean burn-up " + Math.round(meanBurn(r) * 100) + "%",
                "Rod drives " + r.rodDrives, "Out of rod reach " + (r.reach.length - reached(r)), String.format("Moderation %.2f", meanFactor(r)),
                "Rods in " + Math.round(r.rod * 100) + "%", String.format("k-power %.0f / %.0f MW", r.fission, r.pmax)};
        box(160, 32, 138, 162, SCREEN);
        for (String s : l) { this.text(s, 164, y + 4, GREEN); y += 12; }
        this.small("Bright = hot channel", 164, y + 4, 0xFF8AA090);
        this.small("Grey = no fuel", 164, y + 11, 0xFF8AA090);
        this.small("Red edge = out of rod reach", 164, y + 18, RED);
    }
    private static double meanBurn(ReactorTE r) { double s = 0; for (float b : r.fuel.values()) s += b; return r.fuel.isEmpty() ? 0 : s / r.fuel.size(); }
    private static double meanFactor(ReactorTE r) { double s = 0; for (float f : r.factor) s += f; return r.factor.length == 0 ? 0 : s / r.factor.length; }

    // ------------------------------------------------------------------ POWER
    private void powerTab(ReactorTE r) {
        box(6, 32, 292, 162, SCREEN);
        double su = r.steamFlow * NucTiles.SU_PER_MB;
        List<String[]> rows = new ArrayList<>();
        rows.add(new String[] {"Thermal power", String.format("%.1f MW", r.power)});
        rows.add(new String[] {"  fission / decay heat", String.format("%.1f / %.1f MW", r.fission, r.decay)});
        rows.add(new String[] {"Full power (rods out)", String.format("%.0f MW", r.pmax)});
        rows.add(new String[] {"Steam to turbines", Math.round(r.steamFlow) + " mB/t"});
        rows.add(new String[] {"Turbine stages it can feed", String.format("%.1f", r.steamFlow / NucTiles.STAGE_FLOW)});
        rows.add(new String[] {"Shaft power (estimate)", String.format("%,.0f SU", su)});
        rows.add(new String[] {"Feedwater pump", r.pump ? "ON" : "off"});
        rows.add(new String[] {"Relief valve", r.relief ? "OPEN" : "shut"});
        rows.add(new String[] {"Saturation temperature", String.format("%.0f°C", r.tsat())});
        int y = 40;
        for (String[] s : rows) { this.text(s[0], 14, y, 0xFFD0D8E0); this.textR(s[1], 290, y, GREEN); y += 13; }
        Gui2.rect(14, 162, 272, 10, 0xFF22303A);
        Gui2.rect(14, 162, (int) (272 * Math.min(1, r.power / Math.max(1, r.pmax))), 10, YELLOW);
        this.small("Reactor power " + Math.round(100 * Math.min(1, r.power / Math.max(1, r.pmax))) + "%", 16, 176, 0xFFD0D8E0);
    }

    // ------------------------------------------------------------------ text helpers
    private static void box(int x, int y, int w, int h, int fill) { Gui2.rect(x, y, w, h, 0xFF2A1E10); Gui2.rect(x + 1, y + 1, w - 2, h - 2, fill); }
    private void text(String s, int x, int y, int c) { this.fontRenderer.drawString(s, x, y, c); }
    private void textR(String s, int right, int y, int c) { this.fontRenderer.drawString(s, right - this.fontRenderer.getStringWidth(s), y, c); }
    private void small(String s, int x, int y, int c) {
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, 0); GlStateManager.scale(0.75, 0.75, 1);
        this.fontRenderer.drawString(s, 0, 0, c);
        GlStateManager.popMatrix();
    }

    /** untextured shapes */
    static final class Gui2 {
        static void rect(int x, int y, int w, int h, int c) { if (w > 0 && h > 0) net.minecraft.client.gui.Gui.drawRect(x, y, x + w, y + h, c); }
        static int mix(int a, int b, double t) {
            int r = (int) (((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t), g = (int) (((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t), bl = (int) ((a & 255) * (1 - t) + (b & 255) * t);
            return 0xFF000000 | r << 16 | g << 8 | bl;
        }
        private static BufferBuilder begin(int mode, int c) {
            GlStateManager.disableTexture2D(); GlStateManager.disableCull(); GlStateManager.enableBlend(); GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
            GlStateManager.color(((c >> 16) & 255) / 255f, ((c >> 8) & 255) / 255f, (c & 255) / 255f, ((c >>> 24) & 255) / 255f);
            BufferBuilder b = Tessellator.getInstance().getBuffer();
            b.begin(mode, DefaultVertexFormats.POSITION);
            return b;
        }
        private static void end() { Tessellator.getInstance().draw(); GlStateManager.enableTexture2D(); GlStateManager.enableCull(); GlStateManager.disableBlend(); GlStateManager.color(1, 1, 1, 1); }
        static void disc(double cx, double cy, double r, int c) { sector(cx, cy, 0, r, 0, 360, c); }
        static void sector(double cx, double cy, double r0, double r1, double a0, double a1, int c) { arc(cx, cy, r0, r1, a0, a1, c); }
        static void arc(double cx, double cy, double r0, double r1, double a0, double a1, int c) {
            BufferBuilder b = begin(GL11.GL_QUADS, c);
            int n = Math.max(4, (int) (Math.abs(a1 - a0) / 6));
            for (int i = 0; i < n; i++) {
                double u = Math.toRadians(a0 + (a1 - a0) * i / n), v = Math.toRadians(a0 + (a1 - a0) * (i + 1) / n);
                b.pos(cx + Math.cos(u) * r0, cy + Math.sin(u) * r0, 0).endVertex();
                b.pos(cx + Math.cos(v) * r0, cy + Math.sin(v) * r0, 0).endVertex();
                b.pos(cx + Math.cos(v) * r1, cy + Math.sin(v) * r1, 0).endVertex();
                b.pos(cx + Math.cos(u) * r1, cy + Math.sin(u) * r1, 0).endVertex();
            }
            end();
        }
        static void line(double x0, double y0, double x1, double y1, double w, int c) {
            double dx = x1 - x0, dy = y1 - y0, l = Math.sqrt(dx * dx + dy * dy);
            if (l < 1e-6) return;
            double nx = -dy / l * w / 2, ny = dx / l * w / 2;
            BufferBuilder b = begin(GL11.GL_QUADS, c);
            b.pos(x0 + nx, y0 + ny, 0).endVertex(); b.pos(x1 + nx, y1 + ny, 0).endVertex();
            b.pos(x1 - nx, y1 - ny, 0).endVertex(); b.pos(x0 - nx, y0 - ny, 0).endVertex();
            end();
        }
    }
}
