package nl.melonstudios.create.gui.style;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** Create's NoShadowFontWrapper for 1.12: hand it to a GuiTextField and its text is drawn flat (no drop shadow). */
@SideOnly(Side.CLIENT)
public class NoShadowFont extends FontRenderer {
    private static NoShadowFont instance;

    private NoShadowFont(Minecraft mc) {
        super(mc.gameSettings, new ResourceLocation("textures/font/ascii.png"), mc.getTextureManager(), mc.fontRenderer.getUnicodeFlag());
        this.setBidiFlag(mc.fontRenderer.getBidiFlag());
        this.onResourceManagerReload(mc.getResourceManager());
    }

    /** shared instance, rebuilt when the unicode font setting changes */
    public static NoShadowFont get() {
        Minecraft mc = Minecraft.getMinecraft();
        if (instance == null || instance.getUnicodeFlag() != mc.fontRenderer.getUnicodeFlag()) instance = new NoShadowFont(mc);
        return instance;
    }

    @Override
    public int drawStringWithShadow(String text, float x, float y, int color) { return this.drawString(text, x, y, color, false); }
}
