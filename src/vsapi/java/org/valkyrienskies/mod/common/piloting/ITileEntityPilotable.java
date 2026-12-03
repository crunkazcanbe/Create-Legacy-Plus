package org.valkyrienskies.mod.common.piloting;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import org.valkyrienskies.mod.common.ships.ship_world.PhysicsObject;

public interface ITileEntityPilotable {
    void onPilotControlsMessage(PilotControlsMessage message, EntityPlayerMP sender);
    EntityPlayer getPilotEntity();
    void setPilotEntity(EntityPlayer player);
    void playerWantsToStopPiloting(EntityPlayer player);
    PhysicsObject getParentPhysicsEntity();
    void onBlockBroken();
    void onStartTileUsage();
    void onStopTileUsage();
    default void renderPilotText(FontRenderer f, ScaledResolution r) { }
}
