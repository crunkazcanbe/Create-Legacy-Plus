package nl.melonstudios.create.equipment;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.SoundEvents;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.play.server.SPacketTitle;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.ArrayList;
import java.util.List;

/**
 * Create's BacktankUtil (MIT, simibubi/Create): pressurized air stored on worn backtanks ("Air" tag, max 900),
 * drained by the diving helmet (1/s) and by air tools instead of their durability.
 */
public final class AirUtil {
    /** Create's CEquipment.airInBacktank default (no Capacity enchantment in this port) */
    public static final int MAX_AIR = 900;
    /** Create's maxExtendoGripActions / maxPotatoCannonShots defaults */
    public static final int GRIP_USES = 1000, CANNON_USES = 200;
    public static final String AIR = "Air";

    public static int getAir(ItemStack tank) {
        return tank.hasTagCompound() ? Math.min(Math.max(0, tank.getTagCompound().getInteger(AIR)), MAX_AIR) : 0;
    }

    public static void setAir(ItemStack tank, int air) {
        if (!tank.hasTagCompound()) tank.setTagCompound(new NBTTagCompound());
        tank.getTagCompound().setInteger(AIR, MathHelper.clamp(air, 0, MAX_AIR));
    }

    public static boolean hasAirRemaining(ItemStack tank) { return getAir(tank) > 0; }

    /** every worn backtank with air, the emptiest first (so they actually run out) */
    public static List<ItemStack> getAllWithAir(EntityLivingBase entity) {
        List<ItemStack> all = new ArrayList<>();
        for (ItemStack s : entity.getArmorInventoryList())
            if (s.getItem() instanceof ItemBacktank && hasAirRemaining(s)) all.add(s);
        all.sort((a, b) -> Integer.compare(getAir(a), getAir(b)));
        return all;
    }

    public static void consumeAir(EntityLivingBase entity, ItemStack tank, int amount) {
        int air = getAir(tank), next = Math.max(air - amount, 0);
        setAir(tank, next);
        if (!(entity instanceof EntityPlayerMP)) return;
        EntityPlayerMP player = (EntityPlayerMP) entity;
        sendWarning(player, air, next, MAX_AIR / 10F);
        sendWarning(player, air, next, 1);
    }

    private static void sendWarning(EntityPlayerMP player, float air, float next, float threshold) {
        if (next > threshold || air <= threshold) return;
        boolean depleted = threshold == 1;
        player.world.playSound(null, player.getPosition(), SoundEvents.BLOCK_NOTE_BASS, SoundCategory.PLAYERS, 1F, 1.25F);
        player.world.playSound(null, player.getPosition(), SoundEvents.BLOCK_FIRE_EXTINGUISH, SoundCategory.PLAYERS, .5F, .5F);
        TextComponentString warn = new TextComponentString("⚠ ");
        warn.getStyle().setColor(depleted ? TextFormatting.RED : TextFormatting.GOLD);
        TextComponentTranslation msg = new TextComponentTranslation(depleted ? "create.backtank.depleted" : "create.backtank.low");
        msg.getStyle().setColor(TextFormatting.GRAY);
        warn.appendSibling(msg);
        player.connection.sendPacket(new SPacketTitle(10, 40, 10));
        player.connection.sendPacket(new SPacketTitle(SPacketTitle.Type.SUBTITLE, warn));
        player.connection.sendPacket(new SPacketTitle(SPacketTitle.Type.TITLE, new TextComponentString("")));
    }

    /** Create's canAbsorbDamage: pay one tool use from a backtank, false = use the tool's own durability */
    public static boolean canAbsorbDamage(EntityLivingBase entity, int usesPerTank) {
        if (usesPerTank == 0) return true;
        if (entity instanceof EntityPlayer && ((EntityPlayer) entity).capabilities.isCreativeMode) return true;
        List<ItemStack> tanks = getAllWithAir(entity);
        if (tanks.isEmpty()) return false;
        consumeAir(entity, tanks.get(0), Math.max(MAX_AIR / usesPerTank, 1));
        return true;
    }

    public static boolean isWearing(EntityLivingBase e, EntityEquipmentSlot slot, Class<?> type) {
        return type.isInstance(e.getItemStackFromSlot(slot).getItem());
    }

    // ---- durability bar of air tools: shows the backtank's air while one is worn (Create's isBarVisible/getBarWidth) ----

    @SideOnly(Side.CLIENT)
    private static List<ItemStack> clientTanks() {
        EntityPlayer p = net.minecraft.client.Minecraft.getMinecraft().player;
        return p == null ? new ArrayList<>() : getAllWithAir(p);
    }

    @SideOnly(Side.CLIENT)
    public static boolean showBar(ItemStack stack) { return !clientTanks().isEmpty() || stack.isItemDamaged(); }

    /** 0 = full, 1 = empty (vanilla's getDurabilityForDisplay) */
    @SideOnly(Side.CLIENT)
    public static double barFraction(ItemStack stack) {
        List<ItemStack> tanks = clientTanks();
        if (tanks.isEmpty()) return (double) stack.getItemDamage() / stack.getMaxDamage();
        double sum = 0;
        for (ItemStack t : tanks) sum += getAir(t) / (double) MAX_AIR;
        return 1 - sum / tanks.size();
    }

    @SideOnly(Side.CLIENT)
    public static int barColor(ItemStack stack) {
        if (clientTanks().isEmpty())
            return MathHelper.hsvToRGB(Math.max(0F, 1F - (float) stack.getItemDamage() / stack.getMaxDamage()) / 3F, 1F, 1F);
        return 0xEFEFEF;
    }

    private AirUtil() { }
}
