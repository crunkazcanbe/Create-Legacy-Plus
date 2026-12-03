package nl.melonstudios.create.event;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import nl.melonstudios.create.entity.EntityContraptionTrain;
import nl.melonstudios.create.network.CreateLegacyPacketManager;
import nl.melonstudios.create.network.CreateLegacySPackets;

/** While you sit on a train that has Train Controls: W = go, S = brake / back up. */
@Mod.EventBusSubscriber(modid = "create", value = Side.CLIENT)
public final class TrainControlClient {
    private static int lastSent = 0, lastTrain = -1, age;

    private TrainControlClient() {}

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null || mc.isGamePaused()) return;
        Entity seat = mc.player.getRidingEntity();
        if (seat == null) { lastTrain = -1; return; }
        EntityContraptionTrain train = null;
        for (Entity e : mc.world.loadedEntityList)
            if (e instanceof EntityContraptionTrain && ((EntityContraptionTrain) e).isRiding(seat) && ((EntityContraptionTrain) e).hasControls()) { train = (EntityContraptionTrain) e; break; }
        if (train == null) { lastTrain = -1; return; }   // riding a horse / boat / a seat that is not on a driven train
        int t = mc.gameSettings.keyBindForward.isKeyDown() ? 1 : mc.gameSettings.keyBindBack.isKeyDown() ? -1 : 0;
        age++;
        if (t != lastSent || train.getEntityId() != lastTrain || (t != 0 && age >= 5)) {
            CreateLegacyPacketManager.sendToServer(CreateLegacySPackets.TRAIN_CONTROL.create(train.getEntityId(), t));
            lastSent = t; lastTrain = train.getEntityId(); age = 0;
        }
    }
}
