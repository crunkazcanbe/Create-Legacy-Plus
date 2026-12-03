package nl.melonstudios.create.schematics.client;

import net.minecraft.client.settings.KeyBinding;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.input.Keyboard;

/** Create's AllKeys TOOL_MENU (Left Alt) and ACTIVATE_TOOL (Left Ctrl) */
@SideOnly(Side.CLIENT)
public final class SchematicKeys {
    public static final KeyBinding TOOL_MENU = new KeyBinding("create.keyinfo.toolmenu", Keyboard.KEY_LMENU, "Create");
    public static final KeyBinding ACTIVATE_TOOL = new KeyBinding("create.keyinfo.toolbelt", Keyboard.KEY_LCONTROL, "Create");

    private SchematicKeys() { }

    public static void register() {
        ClientRegistry.registerKeyBinding(TOOL_MENU);
        ClientRegistry.registerKeyBinding(ACTIVATE_TOOL);
    }

    static boolean down(KeyBinding kb) {
        int c = kb.getKeyCode();
        if (c == 0) return false;
        return c < 0 ? org.lwjgl.input.Mouse.isButtonDown(c + 100) : Keyboard.isKeyDown(c);
    }

    /** Create's AllKeys.ctrlDown (Screen.hasControlDown) */
    static boolean ctrlDown() { return Keyboard.isKeyDown(Keyboard.KEY_LCONTROL) || Keyboard.isKeyDown(Keyboard.KEY_RCONTROL); }
}
