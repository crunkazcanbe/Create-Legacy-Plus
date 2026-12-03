package nl.melonstudios.create.equipment;

import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.EnumAction;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.util.EnumHandSide;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.init.ItemInit;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Create's PotatoCannonItem (MIT, simibubi/Create): R-click shoots the first suitable item from the off-hand or
 * inventory (see {@link PotatoTypes}). Speed = look * 2 * type velocity, split types spray in a ring, the reload is the
 * item cooldown. Each shot costs 1/200 of a worn backtank's air, or 1 of 100 durability without one.
 */
public class ItemPotatoCannon extends Item {
    public static final int MAX_DAMAGE = 100;

    public ItemPotatoCannon() {
        this.setRegistryName("potato_cannon");
        this.setUnlocalizedName("create.potato_cannon");
        this.setCreativeTab(ItemInit.TAB_CREATE);
        this.setMaxStackSize(1);
        this.setMaxDamage(MAX_DAMAGE);
        this.setFull3D();
    }

    /** Create's findAmmoInInventory: off-hand first, then the inventory */
    public static ItemStack findAmmo(EntityPlayer player) {
        ItemStack off = player.getHeldItemOffhand();
        if (PotatoTypes.of(off) != null) return off;
        for (int i = 0; i < player.inventory.getSizeInventory(); i++) {
            ItemStack s = player.inventory.getStackInSlot(i);
            if (PotatoTypes.of(s) != null) return s;
        }
        return ItemStack.EMPTY;
    }

    @Override
    public ActionResult<ItemStack> onItemRightClick(World world, EntityPlayer player, EnumHand hand) {
        ItemStack cannon = player.getHeldItem(hand);
        ItemStack ammo = findAmmo(player);
        PotatoTypes.Type type = PotatoTypes.of(ammo);
        if (type == null) return new ActionResult<>(EnumActionResult.PASS, cannon);
        if (world.isRemote) return new ActionResult<>(EnumActionResult.SUCCESS, cannon);

        Vec3d look = player.getLookVec();
        // barrel: in front of the hand holding it
        boolean right = (hand == EnumHand.MAIN_HAND) == (player.getPrimaryHand() == EnumHandSide.RIGHT);
        float yaw = (float) Math.toRadians(player.rotationYaw);
        double side = right ? -0.35 : 0.35;
        Vec3d barrel = new Vec3d(player.posX + look.x * 1.2 + Math.cos(yaw) * side, player.posY + player.getEyeHeight() - .2 + look.y * 1.2,
                player.posZ + look.z * 1.2 + Math.sin(yaw) * side);
        Vec3d motion = look.normalize().scale(2 * type.velocity());
        float pitch = type.pitch() + (world.rand.nextFloat() - .5F) / 4F;

        // Create's spray: a ring of offsets around the motion for split types
        for (int i = 0; i < type.split; i++) {
            EntityPotatoProjectile p = new EntityPotatoProjectile(world, player);
            ItemStack one = ammo.copy();
            one.setCount(1);
            p.setItem(one);
            Vec3d m = motion;
            if (type.split > 1) {
                double angle = Math.toRadians(i * 360F / type.split + 40 * (world.rand.nextFloat() - .5F));
                Vec3d up = new Vec3d(0, 1, 0), r = motion.crossProduct(up).normalize();
                if (r.lengthSquared() < 1e-4) r = new Vec3d(1, 0, 0);
                Vec3d u = r.crossProduct(motion).normalize();
                m = m.add(r.scale(Math.cos(angle) * .1)).add(u.scale(Math.sin(angle) * .1));
            }
            p.setPosition(barrel.x, barrel.y, barrel.z);
            p.motionX = m.x; p.motionY = m.y; p.motionZ = m.z;
            world.spawnEntity(p);
        }

        if (!player.capabilities.isCreativeMode) {
            ammo.shrink(1);
            if (!AirUtil.canAbsorbDamage(player, AirUtil.CANNON_USES)) cannon.damageItem(1, player);
        }
        player.getCooldownTracker().setCooldown(this, type.reload());
        world.playSound(null, player.posX, player.posY, player.posZ, SoundEvents.ENTITY_FIREWORK_LAUNCH, SoundCategory.PLAYERS, 1F, pitch);
        world.playSound(null, player.posX, player.posY, player.posZ, SoundEvents.BLOCK_PISTON_EXTEND, SoundCategory.PLAYERS, .5F, pitch * 1.5F);
        return new ActionResult<>(EnumActionResult.SUCCESS, cannon);
    }

    @Override
    public EnumAction getItemUseAction(ItemStack stack) { return EnumAction.NONE; }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || oldStack.getItem() != newStack.getItem();
    }

    @Override
    @SideOnly(Side.CLIENT)
    public boolean showDurabilityBar(ItemStack stack) { return AirUtil.showBar(stack); }

    @Override
    @SideOnly(Side.CLIENT)
    public double getDurabilityForDisplay(ItemStack stack) { return AirUtil.barFraction(stack); }

    @Override
    @SideOnly(Side.CLIENT)
    public int getRGBDurabilityForDisplay(ItemStack stack) { return AirUtil.barColor(stack); }

    /** Create's tooltip: the ammo it would fire next, with its damage / reload / knockback */
    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
        EntityPlayer p = net.minecraft.client.Minecraft.getMinecraft().player;
        ItemStack ammo = p == null ? ItemStack.EMPTY : findAmmo(p);
        PotatoTypes.Type t = PotatoTypes.of(ammo);
        if (t != null) {
            tooltip.add(TextFormatting.GRAY + ammo.getDisplayName() + ":");
            tooltip.add(TextFormatting.DARK_GREEN + " " + (int) t.damage() + TextFormatting.GRAY + " Attack Damage");
            tooltip.add(TextFormatting.DARK_GREEN + " " + t.reload() + TextFormatting.GRAY + " Reload Ticks");
            tooltip.add(TextFormatting.DARK_GREEN + " " + t.knockback() + TextFormatting.GRAY + " Knockback");
        }
        EquipTooltip.add("item.create.potato_cannon", tooltip);
    }
}
