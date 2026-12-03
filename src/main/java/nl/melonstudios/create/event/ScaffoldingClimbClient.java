package nl.melonstudios.create.event;

import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;

/** Metal scaffolding: hold jump inside it to climb (1.12 ladders only climb when walking into a wall). */
@Mod.EventBusSubscriber(modid = "create", value = Side.CLIENT)
public final class ScaffoldingClimbClient {
    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.START || !(event.player instanceof EntityPlayerSP)) return;
        EntityPlayerSP p = (EntityPlayerSP) event.player;
        if (p.movementInput != null && p.movementInput.jump && !p.isSneaking() && !p.capabilities.isFlying
                && ScaffoldingClimb.inScaffolding(p))
            p.motionY = 0.2;
    }

    private ScaffoldingClimbClient() {}
}
