package nl.melonstudios.create.schematics.client;

import net.minecraft.client.Minecraft;
import net.minecraftforge.client.event.MouseEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;

/** Create's ClientEvents / InputEvents hooks for the schematic tools (MIT, simibubi/Create) */
@Mod.EventBusSubscriber(modid = "create", value = Side.CLIENT)
public final class SchematicClientEvents {
    private SchematicClientEvents() { }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END || Minecraft.getMinecraft().world == null) return;
        SchematicHandler.tick();
        SchematicAndQuillHandler.tick();
        ClientSchematicLoader.tick();
    }

    @SubscribeEvent
    public static void mouse(MouseEvent e) {
        if (Minecraft.getMinecraft().currentScreen != null || Minecraft.getMinecraft().player == null) return;
        if (e.getDwheel() != 0) {
            int delta = Integer.signum(e.getDwheel());
            if (SchematicHandler.mouseScrolled(delta) || SchematicAndQuillHandler.mouseScrolled(delta)) e.setCanceled(true);
        }
        if (e.getButton() == 1 && e.isButtonstate()) {
            if (SchematicHandler.onRightClick() || SchematicAndQuillHandler.onRightClick()) e.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void world(RenderWorldLastEvent e) {
        SchematicHandler.render(e.getPartialTicks());
        SchematicAndQuillHandler.render(e.getPartialTicks());
    }

    @SubscribeEvent
    public static void overlay(RenderGameOverlayEvent.Post e) {
        if (e.getType() != RenderGameOverlayEvent.ElementType.ALL) return;
        SchematicHandler.renderOverlay(e.getResolution(), e.getPartialTicks());
    }
}
