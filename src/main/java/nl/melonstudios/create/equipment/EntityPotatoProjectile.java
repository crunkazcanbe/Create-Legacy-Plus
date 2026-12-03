package nl.melonstudios.create.equipment;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.monster.EntityEnderman;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.projectile.EntityThrowable;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.datasync.DataParameter;
import net.minecraft.network.datasync.DataSerializers;
import net.minecraft.network.datasync.EntityDataManager;
import net.minecraft.network.play.server.SPacketChangeGameState;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EntityDamageSourceIndirect;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/**
 * Create's PotatoProjectileEntity (MIT, simibubi/Create): the item flies with gravity 0.05 and drag 0.99, deals its
 * type's damage and knockback, may set fire / apply effects / plant or place blocks, pops into item particles.
 * Sticky types (pies, cakes, fish) cling to what they hit and slide down it, like Create.
 */
public class EntityPotatoProjectile extends EntityThrowable {
    private static final DataParameter<ItemStack> ITEM = EntityDataManager.createKey(EntityPotatoProjectile.class, DataSerializers.ITEM_STACK);
    private Entity stuck;
    private Vec3d stuckOffset = Vec3d.ZERO;
    private double stuckFall;

    public EntityPotatoProjectile(World world) {
        super(world);
        this.setSize(.25F, .25F);
    }

    public EntityPotatoProjectile(World world, EntityLivingBase thrower) {
        super(world, thrower);
        this.setSize(.25F, .25F);
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataManager.register(ITEM, ItemStack.EMPTY);
    }

    public ItemStack getItem() { return this.dataManager.get(ITEM); }

    public void setItem(ItemStack s) { this.dataManager.set(ITEM, s.copy()); }

    public PotatoTypes.Type type() {
        PotatoTypes.Type t = PotatoTypes.of(this.getItem());
        return t != null ? t : PotatoTypes.TYPES.get(0);
    }

    @Override
    protected float getGravityVelocity() { return this.stuck != null ? 0 : 0.05F * this.type().gravity; }

    @Override
    public void onUpdate() {
        if (this.stuck != null) {
            if (!this.stuck.isEntityAlive() || this.posY < this.stuck.posY - 0.1) {
                this.pop();
                this.setDead();
                return;
            }
            this.stuckFall += 0.007;
            this.stuckOffset = this.stuckOffset.addVector(0, -this.stuckFall, 0);
            this.setPosition(this.stuck.posX + this.stuckOffset.x, this.stuck.posY + this.stuckOffset.y, this.stuck.posZ + this.stuckOffset.z);
            this.motionX = this.motionY = this.motionZ = 0;
            return;
        }
        super.onUpdate();
        if (this.world.isRemote && this.ticksExisted > 1)
            this.world.spawnParticle(EnumParticleTypes.CLOUD, this.posX, this.posY, this.posZ, 0, 0, 0);
    }

    @Override
    protected void onImpact(RayTraceResult ray) {
        if (this.isDead || this.stuck != null) return;
        PotatoTypes.Type type = this.type();
        ItemStack stack = this.getItem();
        EntityLivingBase owner = this.getThrower();
        if (ray.typeOfHit == RayTraceResult.Type.ENTITY && ray.entityHit != null) {
            Entity target = ray.entityHit;
            if (target == owner && this.ticksExisted < 5) return;
            if (!target.isEntityAlive()) return;
            this.pop();
            if (this.world.isRemote) return;
            boolean enderman = target instanceof EntityEnderman;
            if (type.fireSeconds > 0 && !enderman) target.setFire(type.fireSeconds);
            DamageSource src = new EntityDamageSourceIndirect("create.potato_cannon", this, owner == null ? this : owner).setProjectile();
            if (!target.attackEntityFrom(src, type.damage)) { this.setDead(); return; }
            if (enderman) return;
            if (type.onEntity != null) type.onEntity.apply(type, stack, target, owner);
            if (!(target instanceof EntityLivingBase)) { this.hitSound(); this.setDead(); return; }
            EntityLivingBase living = (EntityLivingBase) target;
            if (type.reload < 10) living.hurtResistantTime = type.reload + 10;
            double h = Math.sqrt(this.motionX * this.motionX + this.motionZ * this.motionZ);
            if (type.knockback > 0 && h > 0) living.knockBack(this, type.knockback * 0.6F, -this.motionX / h, -this.motionZ / h);
            if (living != owner && living instanceof EntityPlayer && owner instanceof EntityPlayerMP)
                ((EntityPlayerMP) owner).connection.sendPacket(new SPacketChangeGameState(6, 0.0F));
            if (type.sticky && living.isEntityAlive()) {
                this.stuck = living;
                this.stuckOffset = this.getPositionVector().subtract(living.getPositionVector());
                this.stuckFall = 0;
                this.motionX = this.motionY = this.motionZ = 0;
            } else this.setDead();
            return;
        }
        if (ray.typeOfHit == RayTraceResult.Type.BLOCK) {
            this.pop();
            if (!this.world.isRemote) {
                if (type.onBlock != null) type.onBlock.apply(this.world, stack, ray);
                this.setDead();
            }
        }
    }

    private void pop() {
        ItemStack stack = this.getItem();
        if (this.world.isRemote && !stack.isEmpty())
            for (int i = 0; i < 7; i++)
                this.world.spawnParticle(EnumParticleTypes.ITEM_CRACK, this.posX, this.posY, this.posZ,
                        (this.rand.nextDouble() - .5) * .5, (this.rand.nextDouble() - .5) * .5, (this.rand.nextDouble() - .5) * .5,
                        Item.getIdFromItem(stack.getItem()), stack.getMetadata());
        if (!this.world.isRemote) this.hitSound();
    }

    private void hitSound() {
        this.world.playSound(null, this.posX, this.posY, this.posZ, SoundEvents.ENTITY_SLIME_SQUISH, SoundCategory.NEUTRAL, 1F, 1.4F + this.rand.nextFloat() * .2F);
    }

    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (source.isFireDamage() || this.isEntityInvulnerable(source)) return false;
        this.pop();
        this.setDead();
        return true;
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound c) {
        super.writeEntityToNBT(c);
        c.setTag("Item", this.getItem().writeToNBT(new NBTTagCompound()));
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound c) {
        super.readEntityFromNBT(c);
        this.setItem(new ItemStack(c.getCompoundTag("Item")));
    }
}
