package nl.melonstudios.create.tileentity.actor;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.Tuple;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import nl.melonstudios.create.block.BlockKineticRotatedPillarBase;
import nl.melonstudios.create.block.actor.BlockCrushingWheel;
import nl.melonstudios.create.init.ItemInit;
import nl.melonstudios.create.recipe.PulverizationRecipe;
import nl.melonstudios.create.recipe.server.MillingRecipes;
import nl.melonstudios.create.tileentity.TileEntityKinetic;

import java.util.List;
import java.util.Random;

/**
 * One wheel of a pair. The wheel with the partner on its positive side runs the crushing (so each gap is handled
 * once). Items in the gap are held still, crushed (the Milling / Crushing recipes, ores included) and dropped out underneath.
 * Mobs caught in the gap get hurt.
 */
public class TileEntityCrushingWheel extends TileEntityKinetic {
    private static final String KEY = "CreateCrushTime";
    public static final DamageSource CRUSHING = new DamageSource("create.crushing").setDamageBypassesArmor();

    @Override
    public void tick() {
        super.tick();
        if (this.isVirtual() || this.world == null) return;
        if (this.getSpeed() == 0) return;
        EnumFacing toPartner = this.partnerSide();
        if (toPartner == null) return;
        TileEntityCrushingWheel partner = (TileEntityCrushingWheel) this.world.getTileEntity(this.pos.offset(toPartner, 2));
        if (partner == null || partner.getSpeed() == 0 || Math.signum(partner.getSpeed()) == Math.signum(this.getSpeed())) return;

        BlockPos gap = this.pos.offset(toPartner);
        AxisAlignedBB zone = new AxisAlignedBB(gap).expand(0, 0.6, 0).shrink(0.05);
        if (this.world.isRemote) {
            // hold items in the gap on the client too (Create's controller positions the entity every tick),
            // otherwise the client lets them fall onto whatever is below and they pop back up when crushed
            for (EntityItem e : this.world.getEntitiesWithinAABB(EntityItem.class, zone)) {
                if (results(e.getItem()) == null) continue;
                e.setPosition(gap.getX() + 0.5, Math.max(e.posY, gap.getY() + 0.6), gap.getZ() + 0.5);
                e.motionX = e.motionY = e.motionZ = 0;
            }
            nl.melonstudios.create.util.CreateSounds.crushingAmbience(this.world, gap, Math.abs(this.getSpeed()));
            return;
        }
        float rate = Math.max(1, Math.abs(this.getSpeed()) / 32.0F);
        for (Entity e : this.world.getEntitiesWithinAABB(Entity.class, zone)) {
            if (e instanceof EntityItem) this.crush((EntityItem) e, gap, rate);
            else if (e instanceof EntityLivingBase && !(e instanceof EntityPlayer && ((EntityPlayer) e).isCreative())) {
                e.motionX = e.motionZ = 0;
                if (this.world.getTotalWorldTime() % 10 == 0) e.attackEntityFrom(CRUSHING, Math.max(2, Math.abs(this.getSpeed()) / 16));
            }
        }
    }

    /** the horizontal side the partner wheel is on (2 blocks away, same axis), only checked towards + */
    private EnumFacing partnerSide() {
        IBlockState s = this.getState();
        EnumFacing.Axis axis = s.getValue(BlockKineticRotatedPillarBase.AXIS);
        if (axis == EnumFacing.Axis.Y) return null;
        EnumFacing side = axis == EnumFacing.Axis.X ? EnumFacing.SOUTH : EnumFacing.EAST;   // the + direction across the axis
        IBlockState o = this.world.getBlockState(this.pos.offset(side, 2));
        if (o.getBlock() instanceof BlockCrushingWheel && o.getValue(BlockKineticRotatedPillarBase.AXIS) == axis
                && this.world.isAirBlock(this.pos.offset(side))) return side;
        return null;
    }

    private void crush(EntityItem item, BlockPos gap, float rate) {
        if (item.isDead) return;
        if (this.world.getEntitiesWithinAABB(EntityItem.class, new AxisAlignedBB(gap.down(3), gap.down()).grow(0.5, 0, 0.5)).size() > 4) {   // output backed up: hold (Create's controller waits for its output)
            item.setPosition(gap.getX() + 0.5, Math.max(item.posY, gap.getY() + 0.6), gap.getZ() + 0.5);
            item.motionX = item.motionY = item.motionZ = 0;
            return;
        }
        ItemStack stack = item.getItem();
        List<Tuple<ItemStack, Float>> recipe = results(stack);
        if (recipe == null) return;
        // hold it in the gap while the wheels work on it
        item.setPosition(gap.getX() + 0.5, Math.max(item.posY, gap.getY() + 0.6), gap.getZ() + 0.5);
        item.motionX = item.motionY = item.motionZ = 0;
        NBTTagCompound d = item.getEntityData();
        float need = 60 + 8 * stack.getCount();
        float t = d.getFloat(KEY) + rate;
        if (this.world.getTotalWorldTime() % 4 == 0)
            ((net.minecraft.world.WorldServer) this.world).spawnParticle(EnumParticleTypes.ITEM_CRACK, item.posX, item.posY, item.posZ,
                    3, 0.15, 0.1, 0.15, 0.05, net.minecraft.item.Item.getIdFromItem(stack.getItem()), stack.getMetadata());
        if (t < need) { d.setFloat(KEY, t); return; }
        item.setDead();
        Random r = this.world.rand;
        for (Tuple<ItemStack, Float> res : recipe) {
            int n = 0;
            for (int i = 0; i < stack.getCount(); i++) {
                float chance = res.getSecond();
                n += (int) chance;
                if (r.nextFloat() < chance - (int) chance) n++;
            }
            int total = n * res.getFirst().getCount();
            while (total > 0) {
                ItemStack out = res.getFirst().copy();
                out.setCount(Math.min(total, out.getMaxStackSize()));
                total -= out.getCount();
                EntityItem o = new EntityItem(this.world, gap.getX() + 0.5, gap.getY() - 0.3, gap.getZ() + 0.5, out);
                o.motionX = o.motionZ = 0; o.motionY = -0.2;
                this.world.spawnEntity(o);
            }
        }
    }

    /** crushing results for one input item, or null */
    public static List<Tuple<ItemStack, Float>> results(ItemStack in) {
        if (in.isEmpty()) return null;
        PulverizationRecipe mill = MillingRecipes.instance.getRecipeForInput(in);
        if (mill != null) return mill.results;
        return null;
    }


    @Override
    protected AxisAlignedBB createRenderBoundingBox() {
        return new AxisAlignedBB(this.pos).grow(1.2);
    }
}
