package nl.melonstudios.create.nuclear;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;

/** the control desk's server side: buttons arrive as enchant-button ids (no slots, no own packets) */
public class DeskContainer extends Container {
    public static final int START = 0, SCRAM = 1, PUMP = 2, RELIEF = 3, AUTO = 4, LINK = 5, RODS = 100;   // RODS + 0..100
    final NucTiles.DeskTE desk;

    public DeskContainer(NucTiles.DeskTE desk) { this.desk = desk; }

    @Override public boolean canInteractWith(EntityPlayer p) { return !this.desk.isInvalid() && p.getDistanceSq(this.desk.getPos()) < 64; }

    @Override
    public void detectAndSendChanges() {
        super.detectAndSendChanges();
        ReactorTE r = this.desk.reactor();
        if (r != null) r.watchedUntil = r.getWorld().getTotalWorldTime() + 10;
    }

    @Override
    public boolean enchantItem(EntityPlayer p, int id) {
        if (id == LINK) { this.desk.relink(); return true; }
        ReactorTE r = this.desk.reactor();
        if (r == null) return false;
        switch (id) {
            case START: r.start(); break;
            case SCRAM: r.scram("SCRAM (manual)"); break;
            case PUMP: r.setPump(!r.pump); break;
            case RELIEF: r.setRelief(!r.relief); break;
            case AUTO: r.setAuto(!r.auto); break;
            default: if (id >= RODS && id <= RODS + 100) r.setRods((id - RODS) / 100f); else return false;
        }
        return true;
    }
}
