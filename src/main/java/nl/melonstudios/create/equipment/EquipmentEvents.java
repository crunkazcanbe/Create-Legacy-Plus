package nl.melonstudios.create.equipment;

import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingKnockBackEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.Event;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.util.List;
import java.util.UUID;

/**
 * Server/common side of the equipment group (Create's DivingHelmetItem.breatheUnderwater, DivingBootsItem,
 * NetheriteDivingHandler, ExtendoGripItem range + durability, SymmetryHandler place/break, ToolboxHandler ticking,
 * ClipboardValueSettingsHandler). MIT, simibubi/Create.
 */
@Mod.EventBusSubscriber(modid = "create")
public final class EquipmentEvents {
    private static final UUID REACH_ID = UUID.fromString("5e8f6c0e-6a8e-4a8b-9d7e-2c1f0e1a7b01");

    // ---------------- diving helmet / boots / netherite set ----------------

    public static boolean wearsNetheriteSet(EntityLivingBase e) {
        ItemStack head = e.getItemStackFromSlot(EntityEquipmentSlot.HEAD), chest = e.getItemStackFromSlot(EntityEquipmentSlot.CHEST),
                feet = e.getItemStackFromSlot(EntityEquipmentSlot.FEET);
        return head.getItem() instanceof ItemDivingArmor && ((ItemDivingArmor) head.getItem()).netherite
                && chest.getItem() instanceof ItemBacktank && ((ItemBacktank) chest.getItem()).netherite && AirUtil.hasAirRemaining(chest)
                && feet.getItem() instanceof ItemDivingArmor && ((ItemDivingArmor) feet.getItem()).netherite;
    }

    static boolean wearsHelmet(EntityLivingBase e) {
        ItemStack h = e.getItemStackFromSlot(EntityEquipmentSlot.HEAD);
        return h.getItem() instanceof ItemDivingArmor && ((ItemDivingArmor) h.getItem()).isHelmet();
    }

    static boolean wearsBoots(EntityLivingBase e) {
        ItemStack b = e.getItemStackFromSlot(EntityEquipmentSlot.FEET);
        return b.getItem() instanceof ItemDivingArmor && !((ItemDivingArmor) b.getItem()).isHelmet();
    }

    static boolean netheriteBoots(EntityLivingBase e) {
        ItemStack b = e.getItemStackFromSlot(EntityEquipmentSlot.FEET);
        return wearsBoots(e) && ((ItemDivingArmor) b.getItem()).netherite;
    }

    @SubscribeEvent
    public static void livingTick(LivingEvent.LivingUpdateEvent event) {
        EntityLivingBase e = event.getEntityLiving();
        breathe(e);
        // boots: players move client-side (EquipmentClient), everything else here
        if (!(e instanceof EntityPlayer) && !e.world.isRemote) heavyBoots(e, false);
        if (e instanceof EntityPlayer) reach((EntityPlayer) e);
    }

    /** Create's breatheUnderwater: the helmet keeps you at full air, 1 air per second from the emptiest backtank */
    private static void breathe(EntityLivingBase e) {
        if (!wearsHelmet(e)) return;
        boolean lava = e.isInLava();
        boolean netherite = ((ItemDivingArmor) e.getItemStackFromSlot(EntityEquipmentSlot.HEAD).getItem()).netherite;
        if (lava && !netherite) return;
        boolean water = e.isInsideOfMaterial(Material.WATER);
        if (!water && !lava) return;
        if (water && (e instanceof EntityPlayer && ((EntityPlayer) e).capabilities.disableDamage)) return;
        List<ItemStack> tanks = AirUtil.getAllWithAir(e);
        if (tanks.isEmpty()) return;
        if (lava) {
            boolean any = false;
            for (ItemStack t : tanks) any |= ((ItemBacktank) t.getItem()).netherite;
            if (!any) return;
        }
        if (!e.world.isRemote && e.world.getTotalWorldTime() % 20 == 0) AirUtil.consumeAir(e, tanks.get(0), 1);
        if (water) e.setAir(300);
    }

    /** Create's NetheriteDivingHandler: the full netherite set with air makes you immune to fire and lava */
    @SubscribeEvent
    public static void fireImmunity(LivingAttackEvent event) {
        EntityLivingBase e = event.getEntityLiving();
        if (!event.getSource().isFireDamage() || !wearsNetheriteSet(e)) return;
        event.setCanceled(true);
        e.extinguish();
    }

    /**
     * Create's DivingBootsItem.accelerateDescentUnderwater: sink faster, walk and jump on the sea floor
     * (netherite boots: lava too, with Create's faster lava movement).
     */
    static void heavyBoots(EntityLivingBase e, boolean jumping) {
        if (!wearsBoots(e)) return;
        boolean lava = e.isInLava() && netheriteBoots(e);
        if (!e.isInWater() && !lava) return;
        if (e instanceof EntityPlayer && ((EntityPlayer) e).capabilities.isFlying) return;
        e.onGround = e.onGround || e.collidedVertically;
        if (jumping && e.onGround) {
            e.motionY += .5;
            e.onGround = false;
        } else e.motionY -= .05;
        double h = Math.sqrt(e.motionX * e.motionX + e.motionZ * e.motionZ);
        boolean moving = e.moveForward > 0 || e.moveStrafing != 0;
        float mult = lava ? (e.isSprinting() ? 1.85F : 1.75F) : 1.3F;
        if (h < (lava ? .1 : .145) && moving && !e.isSneaking()) {
            e.motionX *= mult;
            e.motionZ *= mult;
        }
    }

    /** Create: the diving helmet works like Aqua Affinity */
    @SubscribeEvent
    public static void aquaAffinity(PlayerEvent.BreakSpeed event) {
        EntityPlayer p = event.getEntityPlayer();
        if (!wearsHelmet(p) || !p.isInsideOfMaterial(Material.WATER) || EnchantmentHelper.getAquaAffinityModifier(p)) return;
        event.setNewSpeed(event.getNewSpeed() * 5F);
    }

    // ---------------- extendo grip ----------------

    /** Create's holdingExtendoGripIncreasesRange (+3 one grip, +5 two grips) on both sides */
    private static void reach(EntityPlayer p) {
        IAttributeInstance attr = p.getEntityAttribute(EntityPlayer.REACH_DISTANCE);
        if (attr == null) return;
        double want = ItemExtendoGrip.bonus(p);
        AttributeModifier cur = attr.getModifier(REACH_ID);
        if (cur != null && cur.getAmount() == want) return;
        if (cur != null) attr.removeModifier(REACH_ID);
        if (want > 0) attr.applyModifier(new AttributeModifier(REACH_ID, "Create extendo grip", want, 0).setSaved(false));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void gripOnBreak(BlockEvent.BreakEvent event) {
        if (!event.isCanceled()) ItemExtendoGrip.use(event.getPlayer());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void gripOnPlace(BlockEvent.PlaceEvent event) {
        if (!event.isCanceled() && !ItemSymmetryWand.simulating) ItemExtendoGrip.use(event.getPlayer());
    }

    /** Create: attacks cost a use and knock back harder (+2) */
    @SubscribeEvent
    public static void gripOnAttack(LivingAttackEvent event) {
        if (event.getSource().getImmediateSource() instanceof EntityPlayer && !event.getSource().isProjectile())
            ItemExtendoGrip.use((EntityPlayer) event.getSource().getImmediateSource());
    }

    @SubscribeEvent
    public static void gripKnockback(LivingKnockBackEvent event) {
        if (event.getAttacker() instanceof EntityPlayer && ItemExtendoGrip.isHolding((EntityPlayer) event.getAttacker()))
            event.setStrength(event.getStrength() + 2);
    }

    // ---------------- wand of symmetry ----------------

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void symmetryPlace(BlockEvent.PlaceEvent event) {
        EntityPlayer p = event.getPlayer();
        if (event.isCanceled() || p.world.isRemote || ItemSymmetryWand.simulating || !ItemSymmetryWand.presentInHotbar(p)) return;
        IBlockState state = event.getPlacedBlock();
        for (int i = 0; i < 9; i++) {
            ItemStack s = p.inventory.getStackInSlot(i);
            if (s.getItem() instanceof ItemSymmetryWand) ItemSymmetryWand.apply(p.world, s, p, event.getPos(), state);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void symmetryBreak(BlockEvent.BreakEvent event) {
        EntityPlayer p = event.getPlayer();
        if (event.isCanceled() || p == null || p.world.isRemote || ItemSymmetryWand.simulating || !ItemSymmetryWand.presentInHotbar(p)) return;
        for (int i = 0; i < 9; i++) {
            ItemStack s = p.inventory.getStackInSlot(i);
            if (s.getItem() instanceof ItemSymmetryWand) ItemSymmetryWand.remove(p.world, s, p, event.getPos(), event.getState());
        }
    }

    // ---------------- toolbox ----------------

    @SubscribeEvent
    public static void playerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.player.world.isRemote || event.player.ticksExisted % 20 != 0) return;
        ToolboxHandler.validate(event.player);
    }

    @SubscribeEvent
    public static void login(net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerLoggedInEvent event) {
        if (event.player instanceof EntityPlayerMP && event.player.getEntityData().hasKey(ToolboxHandler.KEY)) ToolboxHandler.syncData(event.player);
    }

    // ---------------- clipboard copy / paste ----------------

    /** R-click a supported block with a clipboard: skip the block's own action so the clipboard copies (onItemUse) */
    @SubscribeEvent
    public static void clipboardCopy(PlayerInteractEvent.RightClickBlock event) {
        ItemStack held = event.getItemStack();
        if (!(held.getItem() instanceof ItemClipboard) || event.getEntityPlayer().isSneaking()) return;
        if (ClipboardCopy.canCopy(event.getWorld().getTileEntity(event.getPos()))) event.setUseBlock(Event.Result.DENY);
    }

    /** L-click a supported block with a clipboard: paste instead of mining */
    @SubscribeEvent
    public static void clipboardPaste(PlayerInteractEvent.LeftClickBlock event) {
        ItemStack held = event.getItemStack();
        if (!(held.getItem() instanceof ItemClipboard) || event.getEntityPlayer().isSneaking()) return;
        if (!ClipboardCopy.canCopy(event.getWorld().getTileEntity(event.getPos()))) return;
        event.setCanceled(true);
        if (!event.getWorld().isRemote) ClipboardCopy.paste(event.getEntityPlayer(), held, event.getWorld(), event.getPos());
    }

    private EquipmentEvents() { }
}
