package nl.melonstudios.create.item;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.Entity;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import nl.melonstudios.create.init.ItemInit;

import javax.annotation.Nullable;

public class ItemGoggles extends ItemArmor {
    public ItemGoggles() {
        this("goggles");
    }

    /** goggles under another name (Loconautics conductor's goggles) still show the goggle overlay */
    protected ItemGoggles(String name) {
        super(ArmorMaterial.GOLD, 0, EntityEquipmentSlot.HEAD);
        this.setRegistryName(name);
        this.setUnlocalizedName("create." + name);
        this.setMaxStackSize(1);
        this.setMaxDamage(0);

        this.setCreativeTab(ItemInit.TAB_CREATE);
    }

    @Override
    public boolean isDamageable() {
        return false;
    }

    @Override
    public boolean getIsRepairable(ItemStack toRepair, ItemStack repair) {
        return false;
    }

    @Nullable
    @Override
    public String getArmorTexture(ItemStack stack, Entity entity, EntityEquipmentSlot slot, String type) {
        return "create:textures/armor/goggles.png";
    }

    @Override
    public int getItemEnchantability() {
        return 0;
    }

    @Override
    protected boolean isInCreativeTab(CreativeTabs targetTab) {
        return targetTab == CreativeTabs.SEARCH || targetTab == ItemInit.TAB_CREATE;
    }
}
