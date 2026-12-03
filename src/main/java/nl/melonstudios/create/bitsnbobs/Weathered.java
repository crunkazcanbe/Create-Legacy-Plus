package nl.melonstudios.create.bitsnbobs;

import net.minecraft.block.Block;
import nl.melonstudios.create.block.deco.BlockBracket;
import nl.melonstudios.create.block.deco.BlockGirder;
import nl.melonstudios.create.block.deco.BlockGirderEncasedShaft;

/**
 * Weathered metal girder, its encased shaft and the weathered metal bracket: Create's girder / bracket with a rusted
 * look, made by washing the metal ones with a fan. Based on Create: Bits 'n' Bobs by Industrialists of Create (MIT):
 * WeatheredGirderBlock, WeatheredGirderEncasedShaftBlock, the weathered bracket and the splashing recipes.
 */
public final class Weathered {
    private Weathered() { }

    public static class Girder extends BlockGirder {
        public Girder() { super("weathered_metal_girder"); }

        @Override
        protected BlockGirderEncasedShaft encasedShaft() { return BnbInit.WEATHERED_GIRDER_ENCASED_SHAFT; }
    }

    public static class EncasedShaft extends BlockGirderEncasedShaft {
        public EncasedShaft() { super("weathered_metal_girder_encased_shaft"); }

        @Override
        protected Block girder() { return BnbInit.WEATHERED_GIRDER; }
    }

    public static class Bracket extends BlockBracket {
        public Bracket() { super(true, "weathered_metal_bracket", 12); }
    }
}
