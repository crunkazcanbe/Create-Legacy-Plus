package nl.melonstudios.create.schematics;

import net.minecraft.client.resources.I18n;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTUtil;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.Mirror;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.init.ItemInit;

import javax.annotation.Nullable;
import java.io.File;
import java.util.List;

/**
 * Create's SchematicItem (MIT, simibubi/Create): a written schematic. NBT: File, Owner, Deployed, Anchor, Rotation,
 * Mirror, Bounds. Held: the client SchematicHandler shows the hologram + tools; Shift-R-Click opens the edit screen.
 */
public class ItemSchematic extends Item {
    public static final String FILE = "File", OWNER = "Owner", DEPLOYED = "Deployed", ANCHOR = "Anchor",
            ROTATION = "Rotation", MIRROR = "Mirror", BOUNDS = "Bounds";

    public ItemSchematic() {
        this.setMaxStackSize(1);
        this.setCreativeTab(ItemInit.TAB_CREATE);
        this.setRegistryName("schematic");
        this.setUnlocalizedName("create.schematic");
    }

    /** Clockwork Ship Schematic (VDex blueprint): a schematic item under its own name */
    protected ItemSchematic(String name) {
        this.setMaxStackSize(1);
        this.setRegistryName("create", name);
    }

    public static ItemStack create(String file, String owner, BlockPos bounds) { return create(ItemInit.SCHEMATIC, file, owner, bounds); }

    public static ItemStack create(Item item, String file, String owner, BlockPos bounds) {
        ItemStack s = new ItemStack(item);
        NBTTagCompound t = new NBTTagCompound();
        t.setBoolean(DEPLOYED, false);
        t.setString(OWNER, owner);
        t.setString(FILE, file);
        t.setTag(ANCHOR, NBTUtil.createPosTag(BlockPos.ORIGIN));
        t.setString(ROTATION, Rotation.NONE.name());
        t.setString(MIRROR, Mirror.NONE.name());
        t.setTag(BOUNDS, NBTUtil.createPosTag(bounds));
        s.setTagCompound(t);
        return s;
    }

    private static NBTTagCompound tag(ItemStack s) { return s.hasTagCompound() ? s.getTagCompound() : new NBTTagCompound(); }
    public static boolean hasFile(ItemStack s) { return s.getItem() instanceof ItemSchematic && tag(s).hasKey(FILE, 8); }
    public static String file(ItemStack s) { return tag(s).getString(FILE); }
    public static String owner(ItemStack s) { return tag(s).getString(OWNER); }
    public static boolean deployed(ItemStack s) { return tag(s).getBoolean(DEPLOYED); }
    public static BlockPos anchor(ItemStack s) { return tag(s).hasKey(ANCHOR) ? NBTUtil.getPosFromTag(tag(s).getCompoundTag(ANCHOR)) : BlockPos.ORIGIN; }
    public static boolean hasAnchor(ItemStack s) { return tag(s).hasKey(ANCHOR); }
    @Nullable public static BlockPos bounds(ItemStack s) { return tag(s).hasKey(BOUNDS) ? NBTUtil.getPosFromTag(tag(s).getCompoundTag(BOUNDS)) : null; }

    public static Rotation rotation(ItemStack s) {
        try { return Rotation.valueOf(tag(s).getString(ROTATION)); } catch (IllegalArgumentException e) { return Rotation.NONE; }
    }

    public static Mirror mirror(ItemStack s) {
        try { return Mirror.valueOf(tag(s).getString(MIRROR)); } catch (IllegalArgumentException e) { return Mirror.NONE; }
    }

    public static void write(ItemStack s, boolean deployed, BlockPos anchor, Rotation rot, Mirror mirror) {
        NBTTagCompound t = tag(s);
        t.setBoolean(DEPLOYED, deployed);
        t.setTag(ANCHOR, NBTUtil.createPosTag(anchor));
        t.setString(ROTATION, rot.name());
        t.setString(MIRROR, mirror.name());
        s.setTagCompound(t);
    }

    /** server copy: schematics/uploaded/[owner]/[file]; client copy: schematics/[file] (Create's loadSchematic) */
    public static Schematic load(ItemStack s, boolean client) {
        if (!hasFile(s) || !file(s).endsWith(".nbt")) return Schematic.EMPTY;
        File f = client ? Schematic.resolve(Schematic.SCHEMATICS_DIR, file(s))
                : Schematic.resolve(Schematic.UPLOADED_DIR, owner(s) + File.separator + file(s));
        return f == null ? Schematic.EMPTY : Schematic.load(f);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
        if (hasFile(stack)) tooltip.add(TextFormatting.GOLD + file(stack));
        else tooltip.add(TextFormatting.RED + I18n.format("create.schematic.invalid"));
        tooltip.add(TextFormatting.GRAY + I18n.format("item.create.schematic.tooltip"));
    }

    @Override
    public EnumActionResult onItemUse(EntityPlayer player, World world, BlockPos pos, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
        return this.use(player, hand) ? EnumActionResult.SUCCESS : EnumActionResult.PASS;
    }

    @Override
    public ActionResult<ItemStack> onItemRightClick(World world, EntityPlayer player, EnumHand hand) {
        ItemStack s = player.getHeldItem(hand);
        return new ActionResult<>(this.use(player, hand) ? EnumActionResult.SUCCESS : EnumActionResult.PASS, s);
    }

    private boolean use(EntityPlayer player, EnumHand hand) {
        if (!player.isSneaking() || hand != EnumHand.MAIN_HAND || !hasFile(player.getHeldItem(hand))) return false;
        if (player.world.isRemote) nl.melonstudios.create.schematics.client.GuiSchematicEdit.open();
        return true;
    }
}
