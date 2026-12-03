package nl.melonstudios.create.loconautics;

import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import nl.melonstudios.create.block.BlockEncasedShaftBase;
import nl.melonstudios.create.tileentity.TileEntityShaft;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Bogey Drive (Loconautics' kinetic-driven bogeys: their bearing axle / boiler bogey gear, rebuilt for our blocks): a
 * bolted gearbox with a shaft through it, put directly on top of a Physics / Motor Bogey of a physics car. Whatever turns
 * the shaft drives that bogey's wheels through a fixed gear: the train is held at the shaft's speed (pulled up to it, or
 * braked down to it), up to the drive's tractive effort and the wheels' adhesion. So a steam locomotive is a Create
 * boiler + Steam Engine on the car turning shafts into Bogey Drives; a diesel-electric one a generator + electric motor.
 * With a driver on the train the Analog Controller's notch is the regulator (how much of the shaft speed is geared in,
 * 0 = clutch out) and its sign the reverser.
 */
public final class PhysDrive {
    private PhysDrive() { }

    public static class Block extends BlockEncasedShaftBase implements ITileEntityProvider {
        public Block() {
            super(MapColor.IRON, SoundType.METAL);
            this.setHardness(3.0F);
            this.setResistance(6.0F);
            this.setHarvestLevel("pickaxe", 0);
        }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new TE(); }

        @Override
        public void addInformation(ItemStack stack, @Nullable World w, List<String> tip, ITooltipFlag flag) {
            tip.add(TextFormatting.GRAY + "Put it on top of a Physics / Motor Bogey of a train car");
            tip.add(TextFormatting.GRAY + "and turn its shaft: the wheels are geared to it");
            tip.add(TextFormatting.DARK_GRAY + "256 rpm = 48 km/h. Driver's notch = regulator + reverser");
            tip.add(TextFormatting.DARK_GRAY + "Steam: boiler + Steam Engine on the loco -> shafts -> drives");
        }
    }

    /** a shaft tile (same spinning-shaft renderer) that Create counts as a stress consumer through the block */
    public static class TE extends TileEntityShaft {
    }
}
