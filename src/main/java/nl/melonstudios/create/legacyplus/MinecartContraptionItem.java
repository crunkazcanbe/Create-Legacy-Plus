package nl.melonstudios.create.legacyplus;

import net.minecraft.block.BlockRailBase;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.item.EntityMinecart;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.*;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import nl.melonstudios.create.entity.EntityContraptionCart;
import nl.melonstudios.create.item.ItemWrench;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Create's Minecart Contraption item (MinecartContraptionItem, MIT): sneak + right-click a minecart contraption with
 * a wrench to pick the whole thing up (cart included, chest / furnace contents kept); right-click a rail to put it
 * back down exactly as it was.
 */
@Mod.EventBusSubscriber(modid = "create")
public class MinecartContraptionItem extends Item {
    public static final MinecartContraptionItem ITEM = LPItems.named(new MinecartContraptionItem(), "minecart_contraption");

    MinecartContraptionItem() { this.setMaxStackSize(1); }

    /** strip what must not travel with the item (identity, place, motion, riders) */
    static NBTTagCompound clean(NBTTagCompound t) {
        for (String k : new String[]{"UUIDMost", "UUIDLeast", "Pos", "Motion", "Passengers", "Dimension", "PortalCooldown"}) t.removeTag(k);
        return t;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void pickUp(PlayerInteractEvent.EntityInteract e) {
        EntityPlayer p = e.getEntityPlayer();
        if (!p.isSneaking() || !(e.getItemStack().getItem() instanceof ItemWrench)) return;
        Entity t = e.getTarget();
        EntityMinecart cart = t instanceof EntityMinecart ? (EntityMinecart) t : t.getRidingEntity() instanceof EntityMinecart ? (EntityMinecart) t.getRidingEntity() : null;
        if (cart == null || cart.getPassengers().isEmpty() || !(cart.getPassengers().get(0) instanceof EntityContraptionCart)) return;
        EntityContraptionCart c = (EntityContraptionCart) cart.getPassengers().get(0);
        e.setCanceled(true);
        e.setCancellationResult(EnumActionResult.SUCCESS);
        if (p.world.isRemote || c.contraption == null) return;
        ResourceLocation type = EntityList.getKey(cart);
        if (type == null) return;
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("CartType", type.toString());
        tag.setTag("Cart", clean(cart.writeToNBT(new NBTTagCompound())));
        tag.setTag("Contraption", clean(c.writeToNBT(new NBTTagCompound())));
        tag.setInteger("Blocks", c.contraption.blocks.size());
        ItemStack stack = new ItemStack(ITEM);
        stack.setTagCompound(tag);
        c.removePassengers();
        c.dismountRidingEntity();
        c.setDead();
        cart.removePassengers();
        cart.setDead();
        if (!p.inventory.addItemStackToInventory(stack)) p.dropItem(stack, false);
        p.world.playSound(null, cart.posX, cart.posY, cart.posZ, SoundEvents.ENTITY_ITEM_PICKUP, SoundCategory.PLAYERS, 0.6F, 0.8F);
    }

    @Override
    public EnumActionResult onItemUse(EntityPlayer p, World w, BlockPos pos, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
        IBlockState s = w.getBlockState(pos);
        if (!BlockRailBase.isRailBlock(s)) return EnumActionResult.FAIL;
        ItemStack held = p.getHeldItem(hand);
        if (!held.hasTagCompound()) return EnumActionResult.FAIL;
        if (w.isRemote) return EnumActionResult.SUCCESS;
        NBTTagCompound tag = held.getTagCompound();
        Entity cartE = EntityList.createEntityByIDFromName(new ResourceLocation(tag.getString("CartType")), w);
        if (!(cartE instanceof EntityMinecart)) return EnumActionResult.FAIL;
        EntityMinecart cart = (EntityMinecart) cartE;
        cart.readFromNBT(tag.getCompoundTag("Cart"));
        BlockRailBase.EnumRailDirection dir = s.getBlock() instanceof BlockRailBase ? ((BlockRailBase) s.getBlock()).getRailDirection(w, pos, s, cart) : null;
        double y = pos.getY() + 0.0625 + (dir != null && dir.isAscending() ? 0.5 : 0);
        cart.setLocationAndAngles(pos.getX() + 0.5, y, pos.getZ() + 0.5, cart.rotationYaw, 0);
        cart.motionX = cart.motionY = cart.motionZ = 0;
        EntityContraptionCart c = new EntityContraptionCart(w);
        c.readFromNBT(tag.getCompoundTag("Contraption"));
        if (c.contraption == null) return EnumActionResult.FAIL;
        c.setLocationAndAngles(cart.posX, cart.posY + 1.5, cart.posZ, 0, 0);
        w.spawnEntity(cart);
        w.spawnEntity(c);
        c.startRiding(cart, true);
        w.playSound(null, pos, SoundEvents.ENTITY_MINECART_RIDING, SoundCategory.BLOCKS, 0.4F, 1.2F);
        if (!p.capabilities.isCreativeMode) held.shrink(1);
        return EnumActionResult.SUCCESS;
    }

    @Override
    public void addInformation(ItemStack s, @Nullable World w, List<String> tip, ITooltipFlag f) {
        if (!s.hasTagCompound()) return;
        tip.add(TextFormatting.GRAY + "" + s.getTagCompound().getInteger("Blocks") + " blocks on a " + s.getTagCompound().getString("CartType").replace("minecraft:", ""));
        tip.add(TextFormatting.GRAY + "Right-click a rail to put it down");
    }
}
