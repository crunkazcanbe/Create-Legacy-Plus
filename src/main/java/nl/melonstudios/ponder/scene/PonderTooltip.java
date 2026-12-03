package nl.melonstudios.ponder.scene;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public class PonderTooltip {
    public final float x, y, z;
    public final String text;
    public final long expiresAt;
    /** scene tick the text appeared (for Ponder's fade in/out); -1 = unknown, shown fully */
    public final long createdAt;

    public PonderTooltip(float x, float y, float z, String text, long expiresAt) {
        this(x, y, z, text, expiresAt, -1L);
    }

    public PonderTooltip(float x, float y, float z, String text, long expiresAt, long createdAt) {
        this.createdAt = createdAt;
        this.x = x;
        this.y = y;
        this.z = z;
        this.text = text;
        this.expiresAt = expiresAt;
    }
}
