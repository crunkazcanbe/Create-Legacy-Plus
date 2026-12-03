package nl.melonstudios.create.legacyplus;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTUtil;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Create's Handheld Worldshaper (WorldshaperItem / TerrainBrushes / TerrainTools / PlacementOptions, MIT). Creative
 * only. Sneak-right-click a block to pick the material, right-click (reach 128) to shape, right-click the air to open
 * the settings. Brushes: Cuboid, Sphere, Cylinder, Surface, Cluster; tools: Fill, Place, Replace, Clear, Overlay,
 * Flatten; placement: Merged, Attached, Inserted.
 */
public class Worldshaper extends Item implements LPConfig.ConfigurableItem {
    public static final String[] BRUSHES = {"Cuboid", "Sphere", "Cylinder", "Surface", "Cluster"};
    public static final String[] TOOLS = {"Fill", "Place", "Replace", "Clear", "Overlay", "Flatten"};
    public static final String[] PLACEMENT = {"Merged", "Attached", "Inserted"};
    /** Create's brush parameter names per brush */
    public static final String[][] PARAMS = {{"Size X", "Size Y", "Size Z"}, {"Radius"}, {"Radius", "Height"}, {"Radius", "Depth"}, {"Radius"}};
    public static final int MAX = 32;

    public Worldshaper() { this.setMaxStackSize(1); }

    @Override
    public EnumRarity getRarity(ItemStack stack) { return EnumRarity.EPIC; }

    public static NBTTagCompound cfg(ItemStack s) {
        NBTTagCompound t = s.getSubCompound("Shaper");
        if (t == null) {
            t = s.getOrCreateSubCompound("Shaper");
            t.setInteger("Brush", 1); t.setInteger("Tool", 0); t.setInteger("Placement", 0);
            t.setIntArray("Params", new int[]{4, 4, 4});
        }
        return t;
    }

    @Override
    public void applyConfig(EntityPlayer player, ItemStack stack, NBTTagCompound tag) {
        NBTTagCompound t = cfg(stack);
        t.setInteger("Brush", MathHelper.clamp(tag.getInteger("Brush"), 0, BRUSHES.length - 1));
        t.setInteger("Tool", MathHelper.clamp(tag.getInteger("Tool"), 0, TOOLS.length - 1));
        t.setInteger("Placement", MathHelper.clamp(tag.getInteger("Placement"), 0, PLACEMENT.length - 1));
        int[] p = tag.getIntArray("Params");
        int[] out = {4, 4, 4};
        for (int i = 0; i < Math.min(3, p.length); i++) out[i] = MathHelper.clamp(p[i], i == 1 && tag.getInteger("Brush") == 3 ? 0 : 1, MAX);
        t.setIntArray("Params", out);
    }

    @Override
    public ActionResult<ItemStack> onItemRightClick(World world, EntityPlayer player, EnumHand hand) {
        ItemStack stack = player.getHeldItem(hand);
        RayTraceResult hit = ray(world, player);
        if (hit == null || hit.typeOfHit != RayTraceResult.Type.BLOCK) {
            if (world.isRemote) LPClient.openWorldshaper(hand, cfg(stack));
            return ActionResult.newResult(EnumActionResult.SUCCESS, stack);
        }
        if (!player.capabilities.isCreativeMode) {
            if (!world.isRemote) player.sendStatusMessage(new TextComponentString(TextFormatting.RED + "The Worldshaper is a creative-mode tool"), true);
            return ActionResult.newResult(EnumActionResult.FAIL, stack);
        }
        if (world.isRemote) return ActionResult.newResult(EnumActionResult.SUCCESS, stack);
        NBTTagCompound t = cfg(stack);
        if (player.isSneaking()) {
            IBlockState s = world.getBlockState(hit.getBlockPos()).getActualState(world, hit.getBlockPos());
            t.setTag("Material", NBTUtil.writeBlockState(new NBTTagCompound(), s));
            player.sendStatusMessage(new TextComponentString(TextFormatting.GOLD + "Material: " + s.getBlock().getLocalizedName()), true);
            return ActionResult.newResult(EnumActionResult.SUCCESS, stack);
        }
        IBlockState material = t.hasKey("Material") ? NBTUtil.readBlockState(t.getCompoundTag("Material")) : Blocks.AIR.getDefaultState();
        int tool = t.getInteger("Tool");
        if (material.getBlock() == Blocks.AIR && tool != 3) {
            player.sendStatusMessage(new TextComponentString(TextFormatting.RED + "Sneak-right-click a block to pick a material first"), true);
            return ActionResult.newResult(EnumActionResult.FAIL, stack);
        }
        int n = apply(world, hit.getBlockPos(), hit.sideHit, t.getInteger("Brush"), t.getIntArray("Params"), tool, t.getInteger("Placement"), material);
        world.playSound(null, player.posX, player.posY, player.posZ, SoundEvents.ENTITY_ENDERMEN_TELEPORT, SoundCategory.PLAYERS, 0.25F, 1.6F);
        player.getCooldownTracker().setCooldown(this, 4);
        if (n > 0) player.sendStatusMessage(new TextComponentString(TextFormatting.GRAY + "" + n + " blocks shaped"), true);
        return ActionResult.newResult(EnumActionResult.SUCCESS, stack);
    }

    @Nullable
    static RayTraceResult ray(World world, EntityPlayer player) {
        Vec3d eye = player.getPositionEyes(1F);
        Vec3d end = eye.add(player.getLook(1F).scale(128));
        return world.rayTraceBlocks(eye, end, false, true, false);
    }

    /** the positions of a brush centred on 0,0,0 (Create's TerrainBrushes) */
    static List<BlockPos> brush(int brush, int[] p) {
        List<BlockPos> out = new ArrayList<>();
        int a = Math.max(1, p[0]), b = p.length > 1 ? p[1] : 1, c = p.length > 2 ? Math.max(1, p[2]) : 1;
        switch (brush) {
            case 0: {                                                     // cuboid
                int bb = Math.max(1, b);
                for (int x = 0; x < a; x++) for (int y = 0; y < bb; y++) for (int z = 0; z < c; z++)
                    out.add(new BlockPos(x - (a - 1) / 2, y - (bb - 1) / 2, z - (c - 1) / 2));
                break;
            }
            case 2: {                                                     // cylinder (radius, height)
                int h = Math.max(1, b);
                for (int x = -a; x <= a; x++) for (int z = -a; z <= a; z++)
                    if (x * x + z * z < (a + .5) * (a + .5)) for (int y = 0; y < h; y++) out.add(new BlockPos(x, y - (h - 1) / 2, z));
                break;
            }
            default: {                                                    // sphere / surface / cluster bounds
                for (int x = -a; x <= a; x++) for (int y = -a; y <= a; y++) for (int z = -a; z <= a; z++)
                    if (x * x + y * y + z * z < (a + .5) * (a + .5)) out.add(new BlockPos(x, y, z));
            }
        }
        return out;
    }

    static int apply(World world, BlockPos target, EnumFacing face, int brush, int[] params, int tool, int placement, IBlockState material) {
        List<BlockPos> shape = brush(brush, params);
        int ext = brush == 0 ? (face.getAxis() == EnumFacing.Axis.X ? params[0] : face.getAxis() == EnumFacing.Axis.Y ? params[1] : params[2]) : params[0] * 2 + 1;
        BlockPos centre = target;
        if (placement == 1) centre = target.offset(face, (ext + 1) / 2);              // attached: sits on the face
        else if (placement == 2) centre = target.offset(face.getOpposite(), (ext - 1) / 2);   // inserted: sunk in
        Set<BlockPos> positions = new LinkedHashSet<>();
        for (BlockPos o : shape) positions.add(centre.add(o));
        if (brush == 3) {                                                  // surface: only exposed blocks, depth deep
            int depth = Math.max(0, params[1]);
            Set<BlockPos> surf = new LinkedHashSet<>();
            for (BlockPos p : positions) {
                if (world.isAirBlock(p)) continue;
                for (int d = 0; d <= depth; d++) {
                    BlockPos up = p.offset(face, d + 1);
                    if (world.isAirBlock(up)) { surf.add(p); break; }
                }
            }
            positions = surf;
        } else if (brush == 4) {                                           // cluster: blocks connected to the target like it
            IBlockState like = world.getBlockState(target);
            Set<BlockPos> seen = new HashSet<>(), keep = new LinkedHashSet<>();
            ArrayDeque<BlockPos> q = new ArrayDeque<>();
            q.add(target);
            while (!q.isEmpty() && keep.size() < 32768) {
                BlockPos p = q.poll();
                if (!seen.add(p) || !positions.contains(p) || world.getBlockState(p) != like) continue;
                keep.add(p);
                for (EnumFacing f : EnumFacing.VALUES) q.add(p.offset(f));
            }
            positions = keep;
        }
        int n = 0;
        for (BlockPos p : positions) {
            if (p.getY() < 0 || p.getY() > 255 || !world.isBlockLoaded(p)) continue;
            IBlockState s = world.getBlockState(p);
            boolean air = s.getBlock().isAir(s, world, p) || s.getBlock().isReplaceable(world, p);
            if (s.getBlockHardness(world, p) < 0 && !air) continue;            // never touch bedrock & co
            IBlockState set = null;
            switch (tool) {
                case 0: if (air) set = material; break;                        // fill
                case 1: set = material; break;                                 // place
                case 2: if (!air) set = material; break;                       // replace
                case 3: if (!air) set = Blocks.AIR.getDefaultState(); break;   // clear
                case 4: {                                                      // overlay
                    BlockPos up = p.up();
                    if (!air && world.isAirBlock(up) && !positions.contains(up)) { world.setBlockState(up, material, 2); n++; }
                    break;
                }
                default: {                                                     // flatten
                    if (p.getY() > centre.getY()) { if (!air) set = Blocks.AIR.getDefaultState(); }
                    else if (air) set = material;
                }
            }
            if (set != null && s != set) { world.setBlockState(p, set, 2); n++; }
        }
        return n;
    }

    @Override
    public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
        NBTTagCompound t = stack.getSubCompound("Shaper");
        if (t == null) { tooltip.add(TextFormatting.GRAY + "Right-click the air to configure"); return; }
        int b = t.getInteger("Brush");
        int[] p = t.getIntArray("Params");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < PARAMS[b].length && i < p.length; i++) sb.append(i > 0 ? " x " : "").append(p[i]);
        tooltip.add(TextFormatting.GRAY + BRUSHES[b] + " " + sb + ", " + TOOLS[t.getInteger("Tool")] + ", " + PLACEMENT[t.getInteger("Placement")]);
        if (t.hasKey("Material")) tooltip.add(TextFormatting.GOLD + NBTUtil.readBlockState(t.getCompoundTag("Material")).getBlock().getLocalizedName());
    }
}
