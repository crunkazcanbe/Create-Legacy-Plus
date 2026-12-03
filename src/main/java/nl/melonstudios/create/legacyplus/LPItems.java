package nl.melonstudios.create.legacyplus;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.EnumCreatureType;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Enchantments;
import net.minecraft.init.Items;
import net.minecraft.init.MobEffects;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.EnumAction;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemSword;
import net.minecraft.potion.PotionEffect;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraftforge.common.util.EnumHelper;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import nl.melonstudios.create.block.BlockBlazeBurner;
import nl.melonstudios.create.init.ItemInit;
import nl.melonstudios.create.tileentity.TileEntityBlazeBurner;

import javax.annotation.Nullable;
import java.util.List;

/** The small Create items (MIT logic from simibubi/Create): foods, builder's tea, cardboard sword, creative blaze cake, chromatic compound. */
@Mod.EventBusSubscriber(modid = "create")
public final class LPItems {
    private LPItems() { }

    public static <T extends Item> T named(T item, String name) {
        item.setRegistryName("create", name);
        item.setUnlocalizedName("create." + name);
        item.setCreativeTab(ItemInit.TAB_CREATE);
        return item;
    }

    /** Create's AllItems food values */
    public static Item food(String name, int nutrition, float saturation) { return named(new ItemFood(nutrition, saturation, false), name); }

    /** Create's BuildersTeaItem: drink, Haste for 3 minutes, gives the bottle back */
    public static class BuildersTea extends ItemFood {
        public BuildersTea() { super(1, 0.6F, false); this.setAlwaysEdible(); this.setMaxStackSize(16); }

        @Override
        public EnumAction getItemUseAction(ItemStack stack) { return EnumAction.DRINK; }

        @Override
        public int getMaxItemUseDuration(ItemStack stack) { return 42; }

        @Override
        protected void onFoodEaten(ItemStack stack, World world, EntityPlayer player) {
            if (!world.isRemote) player.addPotionEffect(new PotionEffect(MobEffects.HASTE, 3 * 60 * 20, 0, false, false));
        }

        @Override
        public ItemStack onItemUseFinish(ItemStack stack, World world, EntityLivingBase entity) {
            ItemStack rest = super.onItemUseFinish(stack, world, entity);
            if (entity instanceof EntityPlayer && ((EntityPlayer) entity).capabilities.isCreativeMode) return rest;
            if (rest.isEmpty()) return new ItemStack(Items.GLASS_BOTTLE);
            if (entity instanceof EntityPlayer && !((EntityPlayer) entity).inventory.addItemStackToInventory(new ItemStack(Items.GLASS_BOTTLE)))
                ((EntityPlayer) entity).dropItem(new ItemStack(Items.GLASS_BOTTLE), false);
            return rest;
        }
    }

    public static final Item.ToolMaterial CARDBOARD = EnumHelper.addToolMaterial("CREATE$CARDBOARD", 0, 0, 2.0F, -4.0F, 1);

    /** Create's CardboardSwordItem: never hurts anything (except arthropods), only knocks back; only takes Knockback */
    public static class CardboardSword extends ItemSword {
        public CardboardSword() { super(CARDBOARD); this.setMaxStackSize(1); this.setMaxDamage(0); }

        @Override
        public boolean canApplyAtEnchantingTable(ItemStack stack, Enchantment ench) { return ench == Enchantments.KNOCKBACK; }

        @Override
        public boolean isBookEnchantable(ItemStack stack, ItemStack book) {
            for (Enchantment e : EnchantmentHelper.getEnchantments(book).keySet()) if (e != Enchantments.KNOCKBACK) return false;
            return true;
        }

        @Override
        public int getItemBurnTime(ItemStack stack) { return 1000; }

        @Override
        public boolean isDamageable() { return false; }
    }

    private static boolean isCardboardSword(ItemStack s) { return s.getItem() instanceof CardboardSword; }

    @SubscribeEvent
    public static void cardboardNoise(PlayerInteractEvent.LeftClickBlock event) {
        if (isCardboardSword(event.getItemStack()))
            event.getWorld().playSound(event.getEntityPlayer(), event.getPos(), SoundEvents.BLOCK_CLOTH_HIT, SoundCategory.PLAYERS, 0.5F, 1.85F);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void cardboardCannotHurt(AttackEntityEvent event) {
        EntityPlayer attacker = event.getEntityPlayer();
        if (!(event.getTarget() instanceof EntityLivingBase)) return;
        EntityLivingBase target = (EntityLivingBase) event.getTarget();
        if (target.getCreatureAttribute() == net.minecraft.entity.EnumCreatureAttribute.ARTHROPOD) return;
        ItemStack stack = attacker.getHeldItemMainhand();
        if (!isCardboardSword(stack)) return;
        attacker.world.playSound(null, attacker.posX, attacker.posY, attacker.posZ, SoundEvents.BLOCK_CLOTH_HIT, SoundCategory.PLAYERS, 0.75F, 1.85F);
        event.setCanceled(true);
        float strength = 2 + EnchantmentHelper.getKnockbackModifier(attacker);
        if (attacker.isSprinting() && attacker.getCooledAttackStrength(0.5F) > 0.9F) strength++;
        target.dismountRidingEntity();
        target.knockBack(attacker, strength * 0.5F, MathHelper.sin(attacker.rotationYaw * 0.017453292F), -MathHelper.cos(attacker.rotationYaw * 0.017453292F));
        if (!(target instanceof EntityPlayer) && (target.isCreatureType(EnumCreatureType.CREATURE, false) || target.isCreatureType(EnumCreatureType.AMBIENT, false)))
            target.addPotionEffect(new PotionEffect(MobEffects.SLOWNESS, 60, 9, true, false));
        attacker.motionX *= 0.6D;
        attacker.motionZ *= 0.6D;
        attacker.setSprinting(false);
    }

    /** Create's CreativeBlazeCakeItem: right-click a blaze burner to make it burn forever, again to cycle the heat */
    public static class CreativeBlazeCake extends Item {
        public CreativeBlazeCake() { this.setMaxStackSize(64); }

        @Override
        public EnumRarity getRarity(ItemStack stack) { return EnumRarity.EPIC; }

        @Override
        public EnumActionResult onItemUse(EntityPlayer player, World world, BlockPos pos, EnumHand hand, EnumFacing facing, float hx, float hy, float hz) {
            IBlockState state = world.getBlockState(pos);
            TileEntity te = world.getTileEntity(pos);
            if (!(state.getBlock() instanceof BlockBlazeBurner) || !(te instanceof TileEntityBlazeBurner)) return EnumActionResult.PASS;
            if (!state.getValue(BlockBlazeBurner.VARIANT).hasBlaze()) return EnumActionResult.PASS;   // needs a blaze in it
            if (world.isRemote) return EnumActionResult.SUCCESS;
            TileEntityBlazeBurner b = (TileEntityBlazeBurner) te;
            b.creative = b.creative >= 3 || b.creative == 0 ? (b.creative == 0 ? 2 : 1) : b.creative + 1;
            b.markDirty();
            b.sync();
            world.playSound(null, pos, SoundEvents.ENTITY_BLAZE_SHOOT, SoundCategory.BLOCKS, 0.5F, 1.25F);
            String[] names = {"", "smouldering", "kindled", "seething"};
            player.sendStatusMessage(new TextComponentTranslation("create.legacyplus.blaze_heat." + names[b.creative]), true);
            return EnumActionResult.SUCCESS;
        }
    }

    /** Create's chromatic compound (kept as a crafting curiosity, Create 0.5+ dropped its uses too) */
    public static class ChromaticCompound extends Item {
        @Override
        public EnumRarity getRarity(ItemStack stack) { return EnumRarity.UNCOMMON; }

        @Override
        public boolean hasEffect(ItemStack stack) { return true; }

        @Override
        public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
            tooltip.add(net.minecraft.util.text.translation.I18n.translateToLocal("item.create.chromatic_compound.desc"));
        }
    }
}
