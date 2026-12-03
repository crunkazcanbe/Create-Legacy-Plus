package nl.melonstudios.create.clockwork;

import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.aeronautics.AeroParts;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Clockwork's Gravitron (+ creative): grab a ship by the block you look at - it follows your look at the same
 * distance - right-click again to let go; sneak + right-click while holding it throws it, sneak + right-click a
 * ship shoves it. Runs on the Aeronautics Physics Staff's grab (the ship needs a Physics Assembler: that block
 * applies the force). The survival Gravitron only lifts ships up to Cfg.gravitronMaxTons.
 */
public final class CwTools {
    private CwTools() { }

    public static class Gravitron extends Item {
        final boolean creative;

        public Gravitron(boolean creative) {
            this.creative = creative;
            this.setMaxStackSize(1);
        }

        @Override
        public ActionResult<ItemStack> onItemRightClick(World world, EntityPlayer player, EnumHand hand) {
            if (!world.isRemote) AeroParts.PhysicsStaff.use(player, world,
                    this.creative ? Double.MAX_VALUE : CwContent.Cfg.gravitronMaxTons * 1000, this.creative ? 40 : 25);
            return new ActionResult<>(EnumActionResult.SUCCESS, player.getHeldItem(hand));
        }

        /** the grab follows the look while the gravitron is in hand (the staff's own tick only knows the staff) */
        @Override
        public void onUpdate(ItemStack stack, World world, Entity entity, int slot, boolean selected) {
            AeroParts.PhysicsStaff.follow(stack, world, entity, selected);
        }

        @Override
        @SideOnly(Side.CLIENT)
        public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
            tooltip.add(net.minecraft.client.resources.I18n.format(this.creative ? "create.clockwork.gravitron_tip_creative" : "create.clockwork.gravitron_tip",
                    Math.round(CwContent.Cfg.gravitronMaxTons)));
        }
    }
}
