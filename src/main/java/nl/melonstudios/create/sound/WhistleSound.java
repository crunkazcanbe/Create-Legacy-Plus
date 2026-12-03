package nl.melonstudios.create.sound;

import net.minecraft.client.audio.MovingSound;
import net.minecraft.util.SoundCategory;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.init.SoundInit;
import nl.melonstudios.create.tileentity.TileEntitySteamWhistle;

/** Create's looping whistle tone: follows the pipe's pitch and stops when the steam stops. */
@SideOnly(Side.CLIENT)
public class WhistleSound extends MovingSound {
    private final TileEntitySteamWhistle te;

    public WhistleSound(TileEntitySteamWhistle te) {
        super(te.size == nl.melonstudios.create.block.BlockSteamWhistle.Size.SMALL ? SoundInit.block_whistle_high
                : te.size == nl.melonstudios.create.block.BlockSteamWhistle.Size.LARGE ? SoundInit.block_whistle_low : SoundInit.block_whistle,
                SoundCategory.BLOCKS);
        this.te = te;
        this.repeat = true;
        this.repeatDelay = 0;
        this.volume = 0.6F;
        this.pitch = te.pitch();
        this.xPosF = te.getPos().getX() + 0.5F;
        this.yPosF = te.getPos().getY() + 0.5F;
        this.zPosF = te.getPos().getZ() + 0.5F;
    }

    @Override
    public void update() {
        if (this.te.isInvalid() || !this.te.blowing()) { this.donePlaying = true; return; }
        this.pitch = this.te.pitch();
    }
}
