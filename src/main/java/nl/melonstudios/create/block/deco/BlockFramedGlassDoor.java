package nl.melonstudios.create.block.deco;

import net.minecraft.block.SoundType;
import net.minecraft.util.BlockRenderLayer;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.BlockSlidingDoor;

/** Framed Glass Door (Create's framed_glass_door, a sliding door with a glass panel) */
public class BlockFramedGlassDoor extends BlockSlidingDoor {
    public BlockFramedGlassDoor() {
        this.setSoundType(SoundType.GLASS);
        this.setRegistryName("framed_glass_door");
        this.setUnlocalizedName("create.framed_glass_door");
    }

    @Override
    @SideOnly(Side.CLIENT)
    public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }
}
