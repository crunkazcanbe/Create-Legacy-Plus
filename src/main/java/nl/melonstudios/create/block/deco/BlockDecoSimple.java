package nl.melonstudios.create.block.deco;

import net.minecraft.block.Block;
import net.minecraft.block.BlockRotatedPillar;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.init.ItemInit;

import java.util.Random;

/**
 * Plain Create palette blocks (Create Legacy+): radiant / shadow casing, industrial / weathered iron, rose quartz
 * tiles, experience block. Properties follow Create's AllBlocks / AllPaletteBlocks (MIT, simibubi).
 */
public class BlockDecoSimple extends Block {
    private boolean sparkles;

    public BlockDecoSimple(String name, Material material, MapColor color, SoundType sound, float hardness, String tool, int level) {
        super(material, color);
        this.setRegistryName(name);
        this.setUnlocalizedName("create." + name);
        this.setSoundType(sound);
        this.setHardness(hardness);
        this.setResistance(6.0F);
        this.setHarvestLevel(tool, level);
        this.setCreativeTab(ItemInit.TAB_CREATE_DECORATIONS);
    }

    /** Create's ExperienceBlock: full light and a slow drift of end-rod sparkles */
    public BlockDecoSimple experience() {
        this.sparkles = true;
        this.setLightLevel(1.0F);
        return this;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void randomDisplayTick(IBlockState state, World world, BlockPos pos, Random rand) {
        if (!this.sparkles || rand.nextInt(5) != 0) return;
        double x = pos.getX() + 0.5 + (rand.nextDouble() - 0.5) * 1.1, y = pos.getY() + 0.5 + (rand.nextDouble() - 0.5) * 1.1,
                z = pos.getZ() + 0.5 + (rand.nextDouble() - 0.5) * 1.1;
        world.spawnParticle(EnumParticleTypes.END_ROD, x, y, z, rand.nextGaussian() * 0.005, rand.nextGaussian() * 0.005, rand.nextGaussian() * 0.005);
    }

    /** Create's rose quartz block is a log-like pillar */
    public static class Pillar extends BlockRotatedPillar {
        public Pillar(String name) {
            super(Material.ROCK, MapColor.PINK);
            this.setRegistryName(name);
            this.setUnlocalizedName("create." + name);
            this.setSoundType(SoundType.STONE);
            this.setHardness(1.5F);
            this.setResistance(6.0F);
            this.setHarvestLevel("pickaxe", 0);
            this.setCreativeTab(ItemInit.TAB_CREATE_DECORATIONS);
        }
    }
}
