package nl.melonstudios.create.tileentity.train;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.MathHelper;

/** Holds the wheel angle; the train entity spins it while it moves (also inside the contraption). */
public class TileEntityBogey extends TileEntity {
    public float wheelAngle, prevWheelAngle;
    public float yaw, prevYaw;            // swivel relative to the carriage while on a train (follows curves)
    /** tilt relative to the carriage while on a train (follows slopes the body's chord does not), about (pitchX, 0, pitchZ) */
    public float pitch, prevPitch, pitchX, pitchZ;
    /**
     * on a train: where the rail line is sideways of the bogey's own line, at -4..4 blocks along the track (index d + 4;
     * forward = the train's way; flipped = the bogey is turned round on it). Long bogeys put each axle on the rail.
     */
    public float[] lat = new float[9], prevLat = new float[9];
    public boolean latFlipped;

    /** client: the rail's sideways offset at local z (blocks along the bogey), in the bogey's own frame; s = +1 if local +z is the train's forward */
    public float railSide(float z, int s, float pt) {
        float sg = s * (this.latFlipped ? -1 : 1), d = MathHelper.clamp(sg * z + 4, 0, 8);
        int i = Math.min((int) d, 7); float f = d - i;
        float a = this.prevLat[i] + (this.lat[i] - this.prevLat[i]) * pt, b = this.prevLat[i + 1] + (this.lat[i + 1] - this.prevLat[i + 1]) * pt;
        return sg * (a + (b - a) * f);
    }

    /**
     * Client: the swivel (yaw) and slope tilt (pitch) on a train, applied by every bogey renderer after it moved to the
     * block centre. The tilt pivots on the rail line (1 block under the centre, 1 above when hanging).
     */
    @net.minecraftforge.fml.relauncher.SideOnly(net.minecraftforge.fml.relauncher.Side.CLIENT)
    public void applySwivel(float pt, boolean hang) {
        float y = this.prevYaw + net.minecraft.util.math.MathHelper.wrapDegrees(this.yaw - this.prevYaw) * pt;
        if (y != 0) net.minecraft.client.renderer.GlStateManager.rotate(y, 0, 1, 0);
        float p = this.prevPitch + (this.pitch - this.prevPitch) * pt;
        if (p != 0) {
            float pv = hang ? 1 : -1;
            net.minecraft.client.renderer.GlStateManager.translate(0, pv, 0);
            net.minecraft.client.renderer.GlStateManager.rotate(p, this.pitchX, 0, this.pitchZ);
            net.minecraft.client.renderer.GlStateManager.translate(0, -pv, 0);
        }
    }

    @Override
    public AxisAlignedBB getRenderBoundingBox() { return new AxisAlignedBB(this.pos).grow(2); }
}
