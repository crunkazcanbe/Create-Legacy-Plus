package nl.melonstudios.create.equipment;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.monster.EntityZombieVillager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.init.MobEffects;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.world.World;
import nl.melonstudios.create.init.ItemInit;

import java.util.ArrayList;
import java.util.List;

/**
 * Create's AllPotatoProjectileTypes + hit actions (MIT, simibubi/Create), the subset that exists in 1.12: potato,
 * baked potato, carrot, golden carrot, poisonous potato, chorus fruit, apple, golden / enchanted golden apple,
 * beetroot, melon slice, glistering melon, melon + pumpkin blocks, pumpkin pie, cake, blaze cake, fish and pufferfish.
 * (No berries, honey or stew in 1.12.) Numbers are Create's.
 */
public final class PotatoTypes {
    public interface EntityHit { boolean apply(PotatoTypes.Type type, ItemStack stack, Entity target, EntityLivingBase owner); }
    public interface BlockHit { boolean apply(World world, ItemStack stack, RayTraceResult ray); }

    public static final class Type {
        public final String name;
        float damage = 1, velocity = 1, knockback = 1, pitch = 1, gravity = 1, drag = .99F;
        int reload = 10, split = 1, fireSeconds;
        boolean tumbling = true, sticky;
        EntityHit onEntity;
        BlockHit onBlock;
        final List<ItemStack> items = new ArrayList<>();

        Type(String name) { this.name = name; }
        Type damage(float d) { this.damage = d; return this; }
        Type reload(int t) { this.reload = t; return this; }
        Type velocity(float v) { this.velocity = v; return this; }
        Type knockback(float k) { this.knockback = k; return this; }
        Type pitch(float p) { this.pitch = p; return this; }
        Type towardMotion() { this.tumbling = false; return this; }
        Type sticky() { this.sticky = true; return this; }
        Type fire(int seconds) { this.fireSeconds = seconds; return this; }
        Type split(int n) { this.split = n; return this; }
        Type entity(EntityHit h) { this.onEntity = h; return this; }
        Type block(BlockHit h) { this.onBlock = h; return this; }
        Type items(Item item, int... metas) {
            if (metas.length == 0) this.items.add(new ItemStack(item, 1, Short.MAX_VALUE));
            for (int m : metas) this.items.add(new ItemStack(item, 1, m));
            return this;
        }

        public float damage() { return this.damage; }
        public int reload() { return this.reload; }
        public float knockback() { return this.knockback; }
        public float velocity() { return this.velocity; }
        public boolean tumbling() { return this.tumbling; }
        public float pitch() { return this.pitch; }
    }

    public static final List<Type> TYPES = new ArrayList<>();

    private static Type add(Type t) { TYPES.add(t); return t; }

    static {
        add(new Type("potato").damage(5).reload(15).velocity(1.25F).knockback(1.5F).block(plantCrop(Blocks.POTATOES)).items(Items.POTATO));
        add(new Type("baked_potato").damage(5).reload(15).velocity(1.25F).knockback(.5F).fire(3).items(Items.BAKED_POTATO));
        add(new Type("carrot").damage(4).reload(12).velocity(1.45F).knockback(.3F).towardMotion().pitch(1.5F).block(plantCrop(Blocks.CARROTS)).items(Items.CARROT));
        add(new Type("golden_carrot").damage(12).reload(15).velocity(1.45F).knockback(.5F).towardMotion().pitch(1.5F).items(Items.GOLDEN_CARROT));
        add(new Type("poison_potato").damage(5).reload(15).velocity(1.25F).knockback(.05F).entity(potion(MobEffects.POISON, 1, 160, true)).items(Items.POISONOUS_POTATO));
        add(new Type("chorus_fruit").damage(3).reload(15).velocity(1.2F).knockback(.05F).entity(chorusTeleport(20)).items(Items.CHORUS_FRUIT));
        add(new Type("apple").damage(5).reload(10).velocity(1.45F).knockback(.5F).pitch(1.1F).items(Items.APPLE));
        add(new Type("golden_apple").damage(1).reload(100).velocity(1.45F).knockback(.05F).pitch(1.1F).entity(cureZombieVillager()).items(Items.GOLDEN_APPLE, 0));
        add(new Type("enchanted_golden_apple").damage(1).reload(100).velocity(1.45F).knockback(.05F).pitch(1.1F).entity(godApple()).items(Items.GOLDEN_APPLE, 1));
        add(new Type("beetroot").damage(2).reload(5).velocity(1.6F).knockback(.1F).towardMotion().pitch(1.6F).items(Items.BEETROOT));
        add(new Type("melon_slice").damage(3).reload(8).velocity(1.45F).knockback(.1F).pitch(1.5F).items(Items.MELON));
        add(new Type("glistering_melon").damage(5).reload(8).velocity(1.45F).knockback(.1F).pitch(1.5F).entity(potion(MobEffects.GLOWING, 1, 100, true)).items(Items.SPECKLED_MELON));
        add(new Type("melon_block").damage(8).reload(20).velocity(.95F).knockback(2F).pitch(.9F).block(placeOnGround(Blocks.MELON_BLOCK)).items(Item.getItemFromBlock(Blocks.MELON_BLOCK)));
        add(new Type("pumpkin_block").damage(6).reload(15).velocity(.95F).knockback(2F).pitch(.9F).block(placeOnGround(Blocks.PUMPKIN)).items(Item.getItemFromBlock(Blocks.PUMPKIN)));
        add(new Type("pumpkin_pie").damage(7).reload(15).velocity(1.1F).knockback(.05F).sticky().pitch(1.1F).items(Items.PUMPKIN_PIE));
        add(new Type("cake").damage(8).reload(15).velocity(1.1F).knockback(.1F).sticky().items(Items.CAKE));
        add(new Type("blaze_cake").damage(15).reload(20).velocity(1.1F).knockback(.3F).sticky().fire(12).items(ItemInit.INGREDIENT, 31));
        add(new Type("fish").damage(4).reload(10).velocity(1.3F).knockback(.6F).towardMotion().sticky().pitch(1.3F).items(Items.FISH, 0, 1, 2).items(Items.COOKED_FISH));
        add(new Type("pufferfish").damage(4).reload(10).velocity(1.1F).knockback(.4F).towardMotion().sticky().pitch(1.1F).entity(pufferfish()).items(Items.FISH, 3));
    }

    public static Type of(ItemStack stack) {
        if (stack.isEmpty()) return null;
        for (Type t : TYPES)
            for (ItemStack s : t.items)
                if (s.getItem() == stack.getItem() && (s.getMetadata() == Short.MAX_VALUE || s.getMetadata() == stack.getMetadata())) return t;
        return null;
    }

    // ---- Create's AllPotatoProjectileBlockHitActions ----

    /** plants the crop on top of farmland it hits */
    static BlockHit plantCrop(Block crop) {
        return (world, stack, ray) -> {
            if (world.isRemote || ray.sideHit != EnumFacing.UP) return false;
            BlockPos place = ray.getBlockPos().up();
            if (!world.isAirBlock(place) || !crop.canPlaceBlockAt(world, place)) return false;
            world.setBlockState(place, crop.getDefaultState(), 3);
            return true;
        };
    }

    /** sets the block down on the spot it lands (Create's PlaceBlockOnGround) */
    static BlockHit placeOnGround(Block block) {
        return (world, stack, ray) -> {
            if (world.isRemote) return false;
            BlockPos place = ray.getBlockPos().offset(ray.sideHit);
            if (ray.sideHit != EnumFacing.UP) {
                while (place.getY() > 0 && world.getBlockState(place.down()).getBlock().isReplaceable(world, place.down())) place = place.down();
            }
            if (!world.getBlockState(place).getBlock().isReplaceable(world, place)) return false;
            IBlockState state = block.getDefaultState();
            world.setBlockState(place, state, 3);
            world.playSound(null, place, state.getBlock().getSoundType(state, world, place, null).getPlaceSound(),
                    net.minecraft.util.SoundCategory.BLOCKS, 1F, 1F);
            return true;
        };
    }

    // ---- Create's AllPotatoProjectileEntityHitActions ----

    static EntityHit potion(Potion potion, int level, int ticks, boolean recoverable) {
        return (type, stack, target, owner) -> {
            if (target instanceof EntityLivingBase && !target.world.isRemote)
                ((EntityLivingBase) target).addPotionEffect(new PotionEffect(potion, ticks, level - 1));
            return !recoverable;
        };
    }

    static EntityHit chorusTeleport(double radius) {
        return (type, stack, target, owner) -> {
            if (!(target instanceof EntityLivingBase) || target.world.isRemote) return false;
            EntityLivingBase e = (EntityLivingBase) target;
            for (int i = 0; i < 16; i++) {
                double x = e.posX + (e.getRNG().nextDouble() - .5) * radius;
                double y = MathHelper.clamp(e.posY + (e.getRNG().nextInt((int) radius) - (int) radius / 2), 0, e.world.getActualHeight() - 1);
                double z = e.posZ + (e.getRNG().nextDouble() - .5) * radius;
                if (e.isRiding()) e.dismountRidingEntity();
                double px = e.posX, py = e.posY, pz = e.posZ;
                if (e.attemptTeleport(x, y, z)) {
                    e.world.playSound(null, px, py, pz, net.minecraft.init.SoundEvents.ITEM_CHORUS_FRUIT_TELEPORT, net.minecraft.util.SoundCategory.PLAYERS, 1F, 1F);
                    e.playSound(net.minecraft.init.SoundEvents.ITEM_CHORUS_FRUIT_TELEPORT, 1F, 1F);
                    e.motionX = e.motionY = e.motionZ = 0;
                    return true;
                }
            }
            return false;
        };
    }

    /** a weakened zombie villager starts curing, as if fed the apple by the shooter */
    static EntityHit cureZombieVillager() {
        return (type, stack, target, owner) -> {
            if (!(target instanceof EntityZombieVillager) || target.world.isRemote || !(owner instanceof EntityPlayer)) return false;
            EntityZombieVillager zv = (EntityZombieVillager) target;
            if (!zv.isPotionActive(MobEffects.WEAKNESS)) return false;
            EntityPlayer p = (EntityPlayer) owner;
            ItemStack held = p.getHeldItem(EnumHand.OFF_HAND);
            p.setHeldItem(EnumHand.OFF_HAND, new ItemStack(Items.GOLDEN_APPLE, 2));
            try { zv.processInteract(p, EnumHand.OFF_HAND); } finally { p.setHeldItem(EnumHand.OFF_HAND, held); }
            return true;
        };
    }

    /** the enchanted golden apple's food effects on whatever it hits */
    static EntityHit godApple() {
        return (type, stack, target, owner) -> {
            if (!(target instanceof EntityLivingBase) || target.world.isRemote) return false;
            EntityLivingBase e = (EntityLivingBase) target;
            e.addPotionEffect(new PotionEffect(MobEffects.REGENERATION, 400, 1));
            e.addPotionEffect(new PotionEffect(MobEffects.RESISTANCE, 6000, 0));
            e.addPotionEffect(new PotionEffect(MobEffects.FIRE_RESISTANCE, 6000, 0));
            e.addPotionEffect(new PotionEffect(MobEffects.ABSORPTION, 2400, 3));
            return false;
        };
    }

    static EntityHit pufferfish() {
        return (type, stack, target, owner) -> {
            if (!(target instanceof EntityLivingBase) || target.world.isRemote) return false;
            EntityLivingBase e = (EntityLivingBase) target;
            e.addPotionEffect(new PotionEffect(MobEffects.POISON, 1200, 3));
            e.addPotionEffect(new PotionEffect(MobEffects.HUNGER, 300, 2));
            e.addPotionEffect(new PotionEffect(MobEffects.NAUSEA, 300, 1));
            return false;
        };
    }

    private PotatoTypes() { }
}
