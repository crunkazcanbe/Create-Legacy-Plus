package nl.melonstudios.create.block.deco;

import net.minecraft.block.BlockLadder;
import net.minecraft.block.SoundType;
import nl.melonstudios.create.init.ItemInit;

/** Andesite / brass / copper ladder (Create's MetalLadderBlock, MIT): a vanilla ladder in metal */
public class BlockMetalLadder extends BlockLadder {
    public BlockMetalLadder(String name) {
        this.setRegistryName(name);
        this.setUnlocalizedName("create." + name);
        this.setSoundType(SoundType.METAL);
        this.setHardness(2.0F);
        this.setResistance(6.0F);
        this.setHarvestLevel("pickaxe", 0);
        this.setCreativeTab(ItemInit.TAB_CREATE_DECORATIONS);
    }
}
