/*
 * Create Propulsion port (Create: Aerodyne Propulsion): the Hot Air Pump. Ported from Create Propulsion (MIT,
 * (c) 2025 Sergey Feduk / Propulsion Team); see META-INF/propulsion/. Lives in this package because it is a heater
 * of the Aeronautics balloon system (AeroBlocks.BurnerTE: shared balloons, lift at the balloon centre).
 */
package nl.melonstudios.create.aeronautics;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import nl.melonstudios.create.tileentity.TileEntityKinetic;

/**
 * Blows hot air up into the balloon above it: needs heat below (a lit Liquid / Solid Burner, fire, lava, magma, a lit
 * furnace or blaze burner) and rotation from a kinetic neighbour (shaft / cog on any side but the top); the output
 * follows the RPM (full at Cfg.pumpFullRpm). No fuel of its own: the burner below burns it.
 */
public class PropHotAirPumpTE extends AeroBlocks.BurnerTE {
    private int rpmLevel;

    @Override
    boolean canRun() {
        return this.world != null && nl.melonstudios.create.aerodyne.PropBlocks.Burner.heatBelow(this.world, this.pos);
    }

    @Override
    void consume(double out) { }

    @Override
    int output() { return this.rpmLevel; }

    @Override
    public void update() {
        if (this.world != null && !this.world.isRemote && this.world.getTotalWorldTime() % 10 == 0) {
            float rpm = 0;
            for (EnumFacing f : EnumFacing.VALUES) {
                if (f == EnumFacing.UP) continue;
                TileEntity te = this.world.getTileEntity(this.pos.offset(f));
                if (te instanceof TileEntityKinetic) rpm = Math.max(rpm, Math.abs(((TileEntityKinetic) te).getSpeed()));
            }
            this.rpmLevel = (int) Math.round(Math.min(1, rpm / nl.melonstudios.create.aerodyne.PropContent.Cfg.pumpFullRpm) * 15);
        }
        super.update();
    }
}
