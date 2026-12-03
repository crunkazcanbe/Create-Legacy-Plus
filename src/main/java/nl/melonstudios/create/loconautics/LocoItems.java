package nl.melonstudios.create.loconautics;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.Entity;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraft.util.NonNullList;
import net.minecraftforge.common.util.EnumHelper;
import nl.melonstudios.create.init.ItemInit;
import nl.melonstudios.create.item.ItemGoggles;

import javax.annotation.Nullable;

/**
 * Conductor's Hat and Conductor's Goggles in 16 colours (ConductorsHatItem / ConductorsGogglesItem from Create:
 * Loconautics by Lycoris, MIT). One item each, the colour is the metadata. The goggles work as Engineer's Goggles.
 */
public final class LocoItems {
    private LocoItems() { }

    static final ItemArmor.ArmorMaterial CLOTH = EnumHelper.addArmorMaterial("create:conductor", "create:conductor", 5,
            new int[]{1, 1, 1, 1}, 15, net.minecraft.init.SoundEvents.ITEM_ARMOR_EQUIP_LEATHER, 0F);

    static String color(ItemStack s) { return EnumDyeColor.byMetadata(s.getMetadata()).getName(); }

    public static class Hat extends ItemArmor {
        public Hat() {
            super(CLOTH, 0, EntityEquipmentSlot.HEAD);
            this.setRegistryName("create", "conductors_hat");
            this.setUnlocalizedName("create.conductors_hat");
            this.setHasSubtypes(true);
            this.setMaxDamage(0);
            this.setMaxStackSize(1);
            this.setCreativeTab(ItemInit.TAB_CREATE);
        }

        @Override
        public boolean isDamageable() { return false; }

        @Override
        public String getUnlocalizedName(ItemStack s) { return "item.create." + color(s) + "_conductors_hat"; }

        @Nullable
        @Override
        public String getArmorTexture(ItemStack s, Entity e, EntityEquipmentSlot slot, String type) { return "create:textures/armor/conductors_hat_" + color(s) + ".png"; }

        @Override
        public void getSubItems(CreativeTabs tab, NonNullList<ItemStack> items) {
            if (this.isInCreativeTab(tab)) for (EnumDyeColor c : EnumDyeColor.values()) items.add(new ItemStack(this, 1, c.getMetadata()));
        }
    }

    public static class Goggles extends ItemGoggles {
        public Goggles() {
            super("conductors_goggles");
            this.setHasSubtypes(true);
        }

        @Override
        public String getUnlocalizedName(ItemStack s) { return "item.create." + color(s) + "_conductors_goggles"; }

        @Nullable
        @Override
        public String getArmorTexture(ItemStack s, Entity e, EntityEquipmentSlot slot, String type) { return "create:textures/armor/conductors_goggles_" + color(s) + ".png"; }

        @Override
        public void getSubItems(CreativeTabs tab, NonNullList<ItemStack> items) {
            if (this.isInCreativeTab(tab)) for (EnumDyeColor c : EnumDyeColor.values()) items.add(new ItemStack(this, 1, c.getMetadata()));
        }
    }
}
