package nl.melonstudios.create.event;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import nl.melonstudios.create.block.deco.BlockMetalScaffolding;

/** Metal scaffolding: sinking through it while sneaking never builds up fall damage (both sides track it). */
@Mod.EventBusSubscriber(modid = "create")
public final class ScaffoldingClimb {
    public static boolean inScaffolding(EntityPlayer player) {
        BlockPos feet = new BlockPos(player.posX, player.getEntityBoundingBox().minY, player.posZ);
        return player.world.getBlockState(feet).getBlock() instanceof BlockMetalScaffolding
                || player.world.getBlockState(feet.up()).getBlock() instanceof BlockMetalScaffolding;
    }

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.START || !inScaffolding(event.player)) return;
        event.player.fallDistance = 0;
        if (event.player.isSneaking() && event.player.motionY < -0.15) event.player.motionY = -0.15;
    }

    private ScaffoldingClimb() {}
}
