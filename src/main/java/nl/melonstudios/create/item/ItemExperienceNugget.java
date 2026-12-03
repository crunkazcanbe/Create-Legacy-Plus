package nl.melonstudios.create.item;

import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import nl.melonstudios.create.init.ItemInit;

/**
 * Nugget of Experience (port of Create's ExperienceNuggetItem, MIT, simibubi): glints; use it to throw out the
 * experience it holds (3 XP per nugget, the whole stack at once, or one nugget while sneaking).
 */
public class ItemExperienceNugget extends Item {
    public ItemExperienceNugget() {
        this.setRegistryName("experience_nugget");
        this.setUnlocalizedName("create.experience_nugget");
        this.setCreativeTab(ItemInit.TAB_CREATE);
    }

    @Override
    public boolean hasEffect(ItemStack stack) { return true; }

    @Override
    public ActionResult<ItemStack> onItemRightClick(World world, EntityPlayer player, EnumHand hand) {
        ItemStack stack = player.getHeldItem(hand);
        if (world.isRemote) {
            world.playSound(player, player.getPosition(), SoundEvents.BLOCK_GLASS_BREAK, SoundCategory.PLAYERS, 0.5F, 1.6F);
            return new ActionResult<>(EnumActionResult.SUCCESS, stack);
        }
        int used = player.isSneaking() ? 1 : stack.getCount();
        int total = MathHelper.ceil(3F * used);
        int maxOrbs = used == 1 ? 1 : 5;
        int per = Math.max(1, 1 + total / maxOrbs);
        Vec3d look = player.getLookVec();
        for (int i = 0; i < maxOrbs; i++) {
            int value = Math.min(per, total - i * per);
            if (value <= 0) continue;
            EntityXPOrb orb = new EntityXPOrb(world, player.posX + look.x * 0.5, player.posY + player.getEyeHeight() + look.y * 0.5 - 0.2,
                    player.posZ + look.z * 0.5, value);
            orb.motionX = look.x * 0.2 + (world.rand.nextDouble() - 0.5) * 0.1;
            orb.motionY = look.y * 0.2 + 0.2;
            orb.motionZ = look.z * 0.2 + (world.rand.nextDouble() - 0.5) * 0.1;
            world.spawnEntity(orb);
        }
        stack.shrink(used);
        return new ActionResult<>(EnumActionResult.SUCCESS, stack);
    }
}
