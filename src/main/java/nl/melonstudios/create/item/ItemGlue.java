package nl.melonstudios.create.item;

import com.melonstudios.melonlib.misc.Localizer;
import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import nl.melonstudios.create.entity.EntityGlue;
import nl.melonstudios.create.entity.EntityGlueBox;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.text.TextComponentString;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import nl.melonstudios.create.init.ItemInit;
import nl.melonstudios.create.kinetics.contraption.GluedSurface;
import nl.melonstudios.create.util.interfaces.IBypassBlockUse;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.util.List;

@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class ItemGlue extends Item implements IBypassBlockUse {
    public ItemGlue(int durability) {
        this.canRepair = false;
        this.setHasSubtypes(false);
        this.setMaxDamage(durability);
        this.setMaxStackSize(1);

        this.setCreativeTab(ItemInit.TAB_CREATE);
    }

    public static final String FIRST = "GlueFirst";

    @Nullable
    public static BlockPos first(ItemStack s) {
        return s.hasTagCompound() && s.getTagCompound().hasKey(FIRST) ? BlockPos.fromLong(s.getTagCompound().getLong(FIRST)) : null;
    }

    public static void clearFirst(ItemStack s) {
        if (!s.hasTagCompound()) return;
        s.getTagCompound().removeTag(FIRST);
        if (s.getTagCompound().hasNoTags()) s.setTagCompound(null);
    }

    /** null = fine; else why the box from a to b can't be glued */
    @Nullable
    public static String boxError(BlockPos a, BlockPos b) {
        int m = EntityGlueBox.MAX_SIZE;
        if (Math.abs(a.getX() - b.getX()) >= m || Math.abs(a.getY() - b.getY()) >= m || Math.abs(a.getZ() - b.getZ()) >= m)
            return "Selection too large (max " + m + " blocks a side)";
        return null;
    }

    /**
     * Create 6 super glue: right-click a block = first corner, right-click another = glue every block in the box between.
     * Sneak-right-click clears the selection, or removes the glue box (or old single-face glue) at the clicked block.
     */
    @Override
    public EnumActionResult onItemUse(EntityPlayer player, World worldIn, BlockPos pos, EnumHand hand, EnumFacing facing, float hitX, float hitY, float hitZ) {
        ItemStack held = player.getHeldItem(hand);
        BlockPos first = first(held);
        if (player.isSneaking()) {
            if (first != null) {
                clearFirst(held);
                if (!worldIn.isRemote) player.sendStatusMessage(new TextComponentString("Selection cleared"), true);
                return EnumActionResult.SUCCESS;
            }
            if (removeBoxAt(player, worldIn, pos)) return EnumActionResult.SUCCESS;
            GluedSurface surface = new GluedSurface(pos, facing);
            List<EntityGlue> entity = worldIn.getEntities(EntityGlue.class, (glue) -> surface.equals(glue.getSurface()));
            if (!entity.isEmpty()) {
                player.playSound(SoundEvents.BLOCK_SLIME_BREAK, 1.0F, 0.5F);
                if (worldIn.isRemote) entity.forEach(EntityGlue::spawnTheSlimes);
                entity.forEach(worldIn::removeEntity);
                return EnumActionResult.SUCCESS;
            }
            return EnumActionResult.FAIL;
        }
        if (first == null) {
            if (!held.hasTagCompound()) held.setTagCompound(new NBTTagCompound());
            held.getTagCompound().setLong(FIRST, pos.toLong());
            if (!worldIn.isRemote) player.sendStatusMessage(new TextComponentString("\u00a7aFirst corner set - right-click the opposite corner"), true);
            return EnumActionResult.SUCCESS;
        }
        String err = boxError(first, pos);
        if (err != null) {
            if (!worldIn.isRemote) player.sendStatusMessage(new TextComponentString("\u00a7c" + err), true);
            return EnumActionResult.FAIL;
        }
        clearFirst(held);
        player.playSound(SoundEvents.BLOCK_SLIME_PLACE, 1.0F, 1.0F);
        if (!worldIn.isRemote) {
            worldIn.spawnEntity(new EntityGlueBox(worldIn, first, pos));
            EntityGlueBox.invalidate();
            if (!player.isCreative()) held.damageItem(1, player);
            player.sendStatusMessage(new TextComponentString("\u00a7aGlued " + (Math.abs(first.getX() - pos.getX()) + 1) + "x"
                    + (Math.abs(first.getY() - pos.getY()) + 1) + "x" + (Math.abs(first.getZ() - pos.getZ()) + 1)), true);
        }
        return EnumActionResult.SUCCESS;
    }

    /** Create: punching a glue box with super glue removes it (also sneak-right-click) */
    public static boolean removeBoxAt(EntityPlayer player, World w, BlockPos pos) {
        List<EntityGlueBox> boxes = EntityGlueBox.at(w, pos);
        if (boxes.isEmpty()) return false;
        EntityGlueBox smallest = boxes.get(0);
        for (EntityGlueBox b : boxes) if (b.box().getAverageEdgeLength() < smallest.box().getAverageEdgeLength()) smallest = b;
        player.playSound(SoundEvents.BLOCK_SLIME_BREAK, 1.0F, 0.5F);
        if (!w.isRemote) { w.removeEntity(smallest); EntityGlueBox.invalidate(); player.sendStatusMessage(new TextComponentString("Glue removed"), true); }
        return true;
    }

    @Mod.EventBusSubscriber(modid = "create")
    public static final class Events {
        @SubscribeEvent
        public static void onPunch(PlayerInteractEvent.LeftClickBlock e) {
            if (!(e.getItemStack().getItem() instanceof ItemGlue)) return;
            if (removeBoxAt(e.getEntityPlayer(), e.getWorld(), e.getPos())) e.setCanceled(true);
        }
    }

    @Override
    public void addInformation(ItemStack stack, @Nullable World worldIn, List<String> tooltip, ITooltipFlag flagIn) {
        tooltip.add(Localizer.translate("item.create.superglue.desc1"));
        tooltip.add(Localizer.translate("item.create.superglue.desc2"));
    }
}
