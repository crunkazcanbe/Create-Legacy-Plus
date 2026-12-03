package nl.melonstudios.create.block.deco;

import net.minecraft.block.BlockPane;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.util.BlockRenderLayer;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.init.ItemInit;

/**
 * Metal bars (andesite / brass / copper bars) and Create's glass panes (framed glass panes, window panes):
 * vanilla pane connection logic, our own textures (Create's AllBlocks / AllPaletteBlocks, MIT).
 */
public class BlockMetalBars extends BlockPane {
    public BlockMetalBars(String name, boolean glass) {
        super(glass ? Material.GLASS : Material.IRON, true);
        this.setRegistryName(name);
        this.setUnlocalizedName("create." + name);
        this.setSoundType(glass ? SoundType.GLASS : SoundType.METAL);
        this.setHardness(glass ? 0.5F : 5.0F);
        this.setResistance(glass ? 0.5F : 6.0F);
        this.setHarvestLevel("pickaxe", 0);
        this.setCreativeTab(ItemInit.TAB_CREATE_DECORATIONS);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }
}
