package nl.melonstudios.create.equipment;

import com.melonstudios.melonlib.network.TrackedByteBuf;
import io.netty.buffer.ByteBuf;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.MathHelper;
import nl.melonstudios.create.tileentity.TileEntityKinetic;

import java.io.IOException;

/**
 * Create's BacktankBlockEntity (MIT, simibubi/Create): while turning, adds clamp((|rpm|-100)/20, 1, 5) air per step,
 * one step every clamp(128 - |rpm|/5 - 108, 0, 20) ticks, up to 900. Puffs particles while filling.
 */
public class TileEntityBacktank extends TileEntityKinetic {
    public int air, airTimer;
    private String customName;
    /** the rest of the item's tag (enchantments...), handed back when broken */
    private NBTTagCompound itemTag;

    @Override
    public void tick() {
        super.tick();
        if (this.getSpeed() == 0) return;
        if (this.airTimer > 0) { this.airTimer--; return; }
        if (this.world.isRemote) {
            if (this.air < AirUtil.MAX_AIR) {
                double x = this.pos.getX() + .5 + (this.world.rand.nextDouble() - .5) * 1.3, y = this.pos.getY() + .5 + (this.world.rand.nextDouble() - .5) * 1.3,
                        z = this.pos.getZ() + .5 + (this.world.rand.nextDouble() - .5) * 1.3;
                this.world.spawnParticle(EnumParticleTypes.CLOUD, x, y, z, (this.pos.getX() + .5 - x) * .1, (this.pos.getY() + .5 - y) * .1, (this.pos.getZ() + .5 - z) * .1);
            }
            return;
        }
        if (this.air >= AirUtil.MAX_AIR) return;
        float abs = Math.abs(this.getSpeed());
        int before = this.comparator();
        this.air = Math.min(AirUtil.MAX_AIR, this.air + MathHelper.clamp(((int) abs - 100) / 20, 1, 5));
        if (this.comparator() != before) this.world.updateComparatorOutputLevel(this.pos, this.getBlockType());
        if (this.air == AirUtil.MAX_AIR) {
            this.world.playSound(null, this.pos, SoundEvents.BLOCK_NOTE_PLING, SoundCategory.BLOCKS, .4F, 1F);
            this.sync();
        } else this.markDirty();
        this.airTimer = MathHelper.clamp((int) (128F - abs / 5F) - 108, 0, 20);
    }

    private int comparator() { return this.air <= 0 ? 0 : 1 + Math.round(this.air / (float) AirUtil.MAX_AIR * 14); }

    public void readFromItem(ItemStack stack) {
        this.air = AirUtil.getAir(stack);
        this.customName = stack.hasDisplayName() ? stack.getDisplayName() : null;
        if (stack.hasTagCompound()) {
            this.itemTag = stack.getTagCompound().copy();
            this.itemTag.removeTag(AirUtil.AIR);
        }
        this.sync();
    }

    public void writeToItem(ItemStack stack) {
        if (this.itemTag != null) stack.setTagCompound(this.itemTag.copy());
        AirUtil.setAir(stack, this.air);
        if (this.customName != null) stack.setStackDisplayName(this.customName);
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound c) {
        super.writeToNBT(c);
        c.setInteger("Air", this.air);
        c.setInteger("Timer", this.airTimer);
        if (this.customName != null) c.setString("CustomName", this.customName);
        if (this.itemTag != null) c.setTag("ItemTag", this.itemTag);
        return c;
    }

    @Override
    public void readFromNBT(NBTTagCompound c) {
        super.readFromNBT(c);
        this.air = c.getInteger("Air");
        this.airTimer = c.getInteger("Timer");
        this.customName = c.hasKey("CustomName") ? c.getString("CustomName") : null;
        this.itemTag = c.hasKey("ItemTag") ? c.getCompoundTag("ItemTag") : null;
    }

    @Override
    public void writePacket(TrackedByteBuf buf) throws IOException {
        super.writePacket(buf);
        buf.writeInt(this.air);
    }

    @Override
    public void readPacket(ByteBuf buf) throws IOException {
        super.readPacket(buf);
        int prev = this.air;
        this.air = buf.readInt();
        if (prev != 0 && prev != this.air && this.air == AirUtil.MAX_AIR && this.world != null)    // Create's playFilledEffect
            for (int i = 0; i < 360; i += 10) {
                double r = Math.toRadians(i);
                this.world.spawnParticle(EnumParticleTypes.CLOUD, this.pos.getX() + .5 + Math.cos(r) * .25, this.pos.getY() + .5,
                        this.pos.getZ() + .5 + Math.sin(r) * .25, Math.cos(r) * .25, .1, Math.sin(r) * .25);
            }
    }
}
