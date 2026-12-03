package nl.melonstudios.ponder.event;

import com.google.common.base.Strings;
import com.melonstudios.melonlib.misc.Localizer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.GuiContainerCreative;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.ItemStack;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.ponder.PonderRegistry;
import nl.melonstudios.ponder.scene.GuiPonder;
import org.lwjgl.input.Keyboard;

/** Ponder's PonderTooltipHandler: "Hold [W] to Ponder" on hovered items, the line fills with bars while W is held */
@SideOnly(Side.CLIENT)
@Mod.EventBusSubscriber(value = Side.CLIENT, modid = "create")   // explicit: the jar also holds createaerodyne, FML skips owner-less subscribers then
public class PonderEventBus {
    private static final int PONDER_KEY = Keyboard.KEY_W;
    private static ItemStack hovered = ItemStack.EMPTY;
    private static long hoverStamp = -1, ticks;
    private static float progress;

    @SubscribeEvent
    public static void addTooltips(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        GuiScreen screen = Minecraft.getMinecraft().currentScreen;
        if (screen == null || screen instanceof GuiPonder || !PonderRegistry.hasPonder(stack)) return;
        if (!ItemStack.areItemsEqual(stack, hovered)) progress = 0;
        hovered = stack;
        hoverStamp = ticks;
        event.getToolTip().add(line(progress));
    }

    /** PonderTooltipHandler.makeProgress: the hint, or a bar of '|' as wide as the hint */
    private static String line(float p) {
        String key = Keyboard.getKeyName(PONDER_KEY);
        String hint = TextFormatting.DARK_GRAY + Localizer.translate("ponder.itemTooltip", TextFormatting.GRAY + key + TextFormatting.DARK_GRAY);
        if (p <= 0) return hint;
        FontRenderer font = Minecraft.getMinecraft().fontRenderer;
        int total = Math.max(1, font.getStringWidth(hint) / Math.max(1, font.getStringWidth("|")));
        int current = (int) (p * total);
        return TextFormatting.GRAY + Strings.repeat("|", current) + (p < 1 ? TextFormatting.DARK_GRAY + Strings.repeat("|", total - current) : "");
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        boolean hovering = hoverStamp == ticks && mc.currentScreen != null && !(mc.currentScreen instanceof GuiPonder) && !typingInSearch(mc.currentScreen);
        ticks++;
        if (!hovering) {
            progress = 0;
            return;
        }
        if (Keyboard.isKeyDown(PONDER_KEY)) {
            if (progress >= 1) {
                progress = 0;
                GuiPonder.open(hovered);
                return;
            }
            progress = Math.min(1, progress + Math.max(.25F, progress) * .25F);
        } else {
            progress = Math.max(0, progress - .05F);
        }
    }

    private static boolean typingInSearch(GuiScreen screen) {
        return screen instanceof GuiContainerCreative
                && ((GuiContainerCreative) screen).getSelectedTabIndex() == CreativeTabs.SEARCH.getTabIndex();
    }
}
