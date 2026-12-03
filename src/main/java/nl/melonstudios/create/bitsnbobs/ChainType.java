package nl.melonstudios.create.bitsnbobs;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.oredict.OreDictionary;
import nl.melonstudios.create.init.ItemInit;

/**
 * The three chain drive kinds. Based on Create: Bits 'n' Bobs by Industrialists of Create (MIT): BnbCogwheelChainTypes
 * + CogwheelChainType.ChainRenderInfo (cross-plane chain 3x3, square rope 3x3, flat belt 3 wide x 2 thick).
 */
public enum ChainType {
    /** any cogwheel; vanilla 1.12 has no chain, so anything ore-dicted "chain" (ours: create:chain) */
    CHAIN("chain", true, false, 3, 3, false, "create:textures/block/chain_drive_chain.png", Blocks.IRON_BARS),
    /** flanged cogwheels only, no axis changes, the belt keeps one face outwards */
    BELT("belt", false, true, 3, 2, true, "create:textures/block/chain_drive_belt.png", Blocks.WOOL),
    /** flanged cogwheels only; 1.12 has no rope tag: anything ore-dicted "rope", or a lead */
    ROPE("rope", true, true, 3, 3, false, "create:textures/block/chain_drive_rope.png", Blocks.WOOL);

    public final String id;
    public final boolean permitsAxisChange, flangedOnly, cross, consistentInsideOutside;
    public final int width, height;
    public final ResourceLocation texture;
    public final Block breakEffect;

    ChainType(String id, boolean axisChange, boolean flangedOnly, int width, int height, boolean consistent, String tex, Block breakEffect) {
        this.id = id;
        this.permitsAxisChange = axisChange;
        this.flangedOnly = flangedOnly;
        this.cross = !flangedOnly;
        this.width = width;
        this.height = height;
        this.consistentInsideOutside = consistent;
        this.texture = new ResourceLocation(tex);
        this.breakEffect = breakEffect;
    }

    public boolean acceptsCog(Block block) {
        if (block instanceof IFlangedCog) return true;
        return !this.flangedOnly && BnbConfig.undedicatedCogwheelChainDrives;
    }

    public static ChainType byId(String id) {
        for (ChainType t : values()) if (t.id.equals(id)) return t;
        return CHAIN;
    }

    /** CogwheelChainType.COGWHEEL_TYPE_BY_ITEM */
    public static ChainType forItem(ItemStack s) {
        if (s.isEmpty()) return null;
        if (s.getItem() == ItemInit.BELT_CONNECTOR) return BELT;
        if (s.getItem() == Items.LEAD || hasOre(s, "rope")) return ROPE;
        if (s.getItem() == BnbInit.CHAIN || hasOre(s, "chain")) return CHAIN;
        return null;
    }

    private static boolean hasOre(ItemStack s, String ore) {
        for (int id : OreDictionary.getOreIDs(s)) if (OreDictionary.getOreName(id).equals(ore)) return true;
        return false;
    }
}
