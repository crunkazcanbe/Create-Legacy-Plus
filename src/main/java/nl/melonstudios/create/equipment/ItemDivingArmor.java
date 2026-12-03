package nl.melonstudios.create.equipment;

import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.Entity;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.init.ItemInit;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Create's DivingHelmetItem / DivingBootsItem (MIT). The helmet breathes from a worn backtank (and has built-in Aqua
 * Affinity); the boots sink and walk on the sea floor. Netherite pieces add lava diving, see {@link EquipmentEvents}.
 */
public class ItemDivingArmor extends ItemArmor {
    public final String material;
    public final boolean netherite;

    public ItemDivingArmor(String material, ArmorMaterial mat, EntityEquipmentSlot slot, boolean netherite) {
        super(mat, 0, slot);
        this.material = material;
        this.netherite = netherite;
        String name = material + (slot == EntityEquipmentSlot.HEAD ? "_diving_helmet" : "_diving_boots");
        this.setRegistryName(name);
        this.setUnlocalizedName("create." + name);
        this.setCreativeTab(ItemInit.TAB_CREATE);
    }

    public boolean isHelmet() { return this.armorType == EntityEquipmentSlot.HEAD; }

    @Nullable
    @Override
    public String getArmorTexture(ItemStack stack, Entity entity, EntityEquipmentSlot slot, String type) {
        return "create:textures/armor/" + this.material + "_diving.png";
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
        EquipTooltip.add(this.getUnlocalizedName(), tooltip);
    }
}
