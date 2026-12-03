package nl.melonstudios.create.clockwork;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemAxe;
import net.minecraft.item.ItemPickaxe;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.common.util.EnumHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.equipment.AirUtil;
import nl.melonstudios.create.tileentity.actor.TileEntitySaw;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.util.List;

/**
 * Clockwork's hand tools (curiosities/tools, Apache-2.0): the Screwdriver (sets sensors: range, predictiveness,
 * reference axis, altimeter sensitivity - see CwSensors) and the two backtank tools. Clockwork makes both on the
 * netherite tier; 1.12 has none, so: diamond harvest level, 2048 uses, a worn Backtank with air takes the wear
 * (1000 uses a tank, like Clockwork).
 * - Handheld Drill: a pickaxe + shovel that digs a 3 x 3 face one deep where you look (up / down past 55 degrees);
 *   sneaking digs a 1 x 1 tunnel three deep instead.
 * - Handheld Saw: an axe that fells the whole tree (Create's saw tree cutter) unless you sneak.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public final class CwHandTools {
    private CwHandTools() { }

    static final Item.ToolMaterial MATERIAL = EnumHelper.addToolMaterial("CREATE_CLOCKWORK_HANDHELD", 3, 2048, 9.0F, 4.0F, 15);
    static final int BACKTANK_USES = 1000;

    public static class Screwdriver extends Item {
        public Screwdriver() { this.setMaxStackSize(1); }

        @Override
        @SideOnly(Side.CLIENT)
        public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
            tooltip.add(net.minecraft.client.resources.I18n.format("item.create.screwdriver.tooltip"));
        }
    }

    /** pickaxe + shovel; wear goes to a worn backtank first */
    public static class Drill extends ItemPickaxe {
        public Drill() { super(MATERIAL); }

        @Override
        public boolean canHarvestBlock(IBlockState s) {
            Material m = s.getMaterial();
            return super.canHarvestBlock(s) || m == Material.GROUND || m == Material.GRASS || m == Material.SAND || m == Material.CLAY
                    || m == Material.SNOW || m == Material.CRAFTED_SNOW;
        }

        @Override
        public float getDestroySpeed(ItemStack stack, IBlockState s) {
            return this.canHarvestBlock(s) || super.getDestroySpeed(stack, s) > 1.0F ? this.efficiency : 1.0F;
        }

        @Override
        public boolean onBlockDestroyed(ItemStack stack, World world, IBlockState state, BlockPos pos, EntityLivingBase who) {
            if (!world.isRemote && this.canHarvestBlock(state) && who instanceof EntityPlayerMP && !BUSY.get()) {
                EntityPlayerMP player = (EntityPlayerMP) who;
                EnumFacing dir = player.rotationPitch <= -55 ? EnumFacing.UP : player.rotationPitch >= 55 ? EnumFacing.DOWN : player.getHorizontalFacing();
                boolean tunnel = player.isSneaking();
                int r = tunnel ? 0 : 1, depth = tunnel ? 3 : 1;
                EnumFacing u = dir.getAxis() == EnumFacing.Axis.Y ? EnumFacing.NORTH : EnumFacing.UP;
                EnumFacing v = dir.getAxis() == EnumFacing.Axis.Y ? EnumFacing.EAST : dir.rotateY();
                BUSY.set(true);
                try {
                    for (int d = 0; d < depth; d++)
                        for (int a = -r; a <= r; a++)
                            for (int b = -r; b <= r; b++) {
                                BlockPos p = pos.offset(dir, d).offset(u, a).offset(v, b);
                                if (p.equals(pos)) continue;
                                IBlockState s = world.getBlockState(p);
                                if (s.getBlockHardness(world, p) < 0 || !this.canHarvestBlock(s) || s.getBlock().isAir(s, world, p)) continue;
                                player.interactionManager.tryHarvestBlock(p);      // drops, events, protection, wear
                            }
                } finally {
                    BUSY.set(false);
                }
            }
            return wear(stack, who);
        }
    }

    /** the drill's extra blocks go through tryHarvestBlock, which calls onBlockDestroyed again: no recursion */
    static final ThreadLocal<Boolean> BUSY = ThreadLocal.withInitial(() -> false);

    public static class Saw extends ItemAxe {
        public Saw() { super(MATERIAL, 9.0F, -3.0F); }

        @Override
        public boolean onBlockDestroyed(ItemStack stack, World world, IBlockState state, BlockPos pos, EntityLivingBase who) {
            if (!world.isRemote && !who.isSneaking() && state.getMaterial() == Material.WOOD && isLog(state))
                TileEntitySaw.cutDownTree(world, pos);
            return wear(stack, who);
        }

        static boolean isLog(IBlockState s) {
            Block b = s.getBlock();
            return b instanceof net.minecraft.block.BlockLog || net.minecraftforge.oredict.OreDictionary.getOres("logWood").stream()
                    .anyMatch(o -> o.getItem() == Item.getItemFromBlock(b));
        }
    }

    static boolean wear(ItemStack stack, EntityLivingBase who) {
        if (!(who instanceof EntityPlayer && ((EntityPlayer) who).capabilities.isCreativeMode) && !AirUtil.canAbsorbDamage(who, BACKTANK_USES))
            stack.damageItem(1, who);
        return true;
    }
}
