package nl.melonstudios.create.init;

import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;

public final class FluidInit {
    private static Fluid milk = new Fluid("milk",
            new ResourceLocation("create:fluid/milk_still"),
            new ResourceLocation("create:fluid/milk_flowing"))
            .setUnlocalizedName("create.milk");
    private static Fluid chocolate = new Fluid("chocolate",
            new ResourceLocation("create:fluid/chocolate_still"),
            new ResourceLocation("create:fluid/chocolate_flowing"))
            .setUnlocalizedName("create.chocolate");
    private static Fluid tea = new Fluid("builders_tea",
            new ResourceLocation("create:fluid/tea_still"),
            new ResourceLocation("create:fluid/tea_flowing"))
            .setUnlocalizedName("create.builders_tea");
    // Create's honey (Create Legacy+): thick like Create's (viscosity / density), universal bucket
    private static Fluid honey = new Fluid("honey",
            new ResourceLocation("create:fluid/honey_still"),
            new ResourceLocation("create:fluid/honey_flowing"))
            .setUnlocalizedName("create.honey").setDensity(1500).setViscosity(4000);

    /**
     * Create's potion fluid: any vanilla potion as a fluid (250 mB a bottle). The FluidStack tag holds the potion and
     * the bottle kind; tanks / pipes keep different potions apart (FluidStack equality includes the tag).
     */
    public static final class PotionFluid extends Fluid {
        PotionFluid() {
            super("create_potion", new ResourceLocation("create:fluid/potion_still"), new ResourceLocation("create:fluid/potion_flowing"));
            this.setUnlocalizedName("create.potion");
        }

        @Override
        public int getColor(net.minecraftforge.fluids.FluidStack stack) {
            return 0xFF000000 | net.minecraft.potion.PotionUtils.getPotionColor(type(stack));
        }

        @Override
        public String getLocalizedName(net.minecraftforge.fluids.FluidStack stack) {
            return net.minecraft.util.text.translation.I18n.translateToLocal(type(stack).getNamePrefixed("potion.effect."));
        }

        public static net.minecraft.potion.PotionType type(@javax.annotation.Nullable net.minecraftforge.fluids.FluidStack stack) {
            if (stack == null || stack.tag == null) return net.minecraft.init.PotionTypes.EMPTY;
            return net.minecraft.potion.PotionType.getPotionTypeForName(stack.tag.getString("Potion"));
        }

        /** 0 = drinkable, 1 = splash, 2 = lingering */
        public static int bottle(net.minecraftforge.fluids.FluidStack stack) { return stack.tag == null ? 0 : stack.tag.getInteger("Bottle"); }

        /** the fluid a potion item drains into (water bottles give water), or null */
        @javax.annotation.Nullable
        public static net.minecraftforge.fluids.FluidStack of(net.minecraft.item.ItemStack item) {
            net.minecraft.item.Item i = item.getItem();
            int bottle = i == net.minecraft.init.Items.POTIONITEM ? 0 : i == net.minecraft.init.Items.SPLASH_POTION ? 1 : i == net.minecraft.init.Items.LINGERING_POTION ? 2 : -1;
            if (bottle < 0) return null;
            net.minecraft.potion.PotionType t = net.minecraft.potion.PotionUtils.getPotionFromItem(item);
            if (t == net.minecraft.init.PotionTypes.EMPTY) return null;
            if (t == net.minecraft.init.PotionTypes.WATER && bottle == 0) return new net.minecraftforge.fluids.FluidStack(FluidRegistry.WATER, 250);
            net.minecraft.nbt.NBTTagCompound tag = new net.minecraft.nbt.NBTTagCompound();
            tag.setString("Potion", String.valueOf(net.minecraft.potion.PotionType.REGISTRY.getNameForObject(t)));
            tag.setInteger("Bottle", bottle);
            return new net.minecraftforge.fluids.FluidStack(potion, 250, tag);
        }

        /** a glass bottle filled from this potion fluid */
        public static net.minecraft.item.ItemStack bottleOf(net.minecraftforge.fluids.FluidStack stack) {
            int b = bottle(stack);
            net.minecraft.item.Item i = b == 1 ? net.minecraft.init.Items.SPLASH_POTION : b == 2 ? net.minecraft.init.Items.LINGERING_POTION : net.minecraft.init.Items.POTIONITEM;
            return net.minecraft.potion.PotionUtils.addPotionToItemStack(new net.minecraft.item.ItemStack(i), type(stack));
        }
    }

    private static Fluid potion = new PotionFluid();

    public static Fluid potion() {
        return potion;
    }

    public static void init() {
        FluidRegistry.enableUniversalBucket();
    }
    public static void register() {
        if (!FluidRegistry.registerFluid(milk))
            milk = FluidRegistry.getFluid("milk");
        if (!FluidRegistry.registerFluid(chocolate))
            chocolate = FluidRegistry.getFluid("chocolate");
        FluidRegistry.addBucketForFluid(chocolate);
        if (!FluidRegistry.registerFluid(tea))
            tea = FluidRegistry.getFluid("builders_tea");
        FluidRegistry.addBucketForFluid(tea);
        if (!FluidRegistry.registerFluid(honey))
            honey = FluidRegistry.getFluid("honey");
        FluidRegistry.addBucketForFluid(honey);
        FluidRegistry.registerFluid(potion);       // no bucket: a bucket would lose the potion (Create has none either)
    }

    public static Fluid milk() {
        return milk;
    }
    public static Fluid chocolate() {
        return chocolate;
    }
    public static Fluid tea() {
        return tea;
    }
    public static Fluid honey() {
        return honey;
    }
}
