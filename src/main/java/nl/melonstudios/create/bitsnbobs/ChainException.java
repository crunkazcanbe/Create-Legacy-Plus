package nl.melonstudios.create.bitsnbobs;

import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;

/** a chain drive placement step that is not allowed; the key names the reason (create.bitsnbobs.chain.fail.*) */
public class ChainException extends Exception {
    public final String key;

    public ChainException(String key) {
        super(key, null, false, false);
        this.key = key;
    }

    public ITextComponent text() {
        ITextComponent t = new TextComponentTranslation("create.bitsnbobs.chain.fail." + this.key);
        t.getStyle().setColor(TextFormatting.RED);
        return t;
    }
}
