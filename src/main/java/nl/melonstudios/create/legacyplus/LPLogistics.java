package nl.melonstudios.create.legacyplus;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.items.ItemHandlerHelper;
import net.minecraftforge.items.ItemStackHandler;
import nl.melonstudios.create.block.BlockPackager;
import nl.melonstudios.create.block.BlockStockTicker;
import nl.melonstudios.create.item.ItemPackage;
import nl.melonstudios.create.logistics.StockNetworks;
import nl.melonstudios.create.tileentity.TileEntityPackager;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Create 6's high-logistics extras on top of our simplified stock network ({@link StockNetworks}: network name = text
 * of a sign next to the block, "main" if none): Package Filter, Re-Packager, Redstone Requester (the Factory Gauge is FactoryPanels),
 * Table Cloths and the Shopping List.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
@Mod.EventBusSubscriber(modid = "create")
public final class LPLogistics {
    private LPLogistics() { }

    // ------------------------------------------------------------------ package filter
    /** Create's PackageFilterItem: a filter that lets packages through by address ('*' = anything) */
    public static class PackageFilter extends Item implements LPConfig.ConfigurableItem {
        public PackageFilter() { this.setMaxStackSize(1); }

        public static String address(ItemStack s) { return s.hasTagCompound() ? s.getTagCompound().getString("Address") : ""; }

        public static boolean test(ItemStack filter, ItemStack stack) {
            return stack.getItem() instanceof ItemPackage && ItemPackage.matches(ItemPackage.address(stack), address(filter));
        }

        @Override
        public ActionResult<ItemStack> onItemRightClick(World world, EntityPlayer player, EnumHand hand) {
            if (world.isRemote) LPClient.openTextScreen("Package Filter", new String[]{"Address"}, new String[]{address(player.getHeldItem(hand))}, new int[]{32},
                    v -> { NBTTagCompound t = new NBTTagCompound(); t.setString("Address", v[0]); return LPConfig.PACKET.toItem(hand, t); });
            return ActionResult.newResult(EnumActionResult.SUCCESS, player.getHeldItem(hand));
        }

        @Override
        public void applyConfig(EntityPlayer player, ItemStack stack, NBTTagCompound tag) {
            String a = LPConfig.clip(tag.getString("Address"), 32);
            if (a.isEmpty()) { if (stack.hasTagCompound()) stack.getTagCompound().removeTag("Address"); }
            else { if (!stack.hasTagCompound()) stack.setTagCompound(new NBTTagCompound()); stack.getTagCompound().setString("Address", a); }
        }

        @Override
        public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
            String a = address(stack);
            tooltip.add(TextFormatting.GRAY + (a.isEmpty() ? "No address set" : "Address: " + TextFormatting.GOLD + a));
        }
    }

    // ------------------------------------------------------------------ re-packager
    /** Create's RepackagerBlock: a packager that merges packages for the same address back into full packages */
    public static class Repackager extends BlockPackager {
        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new RepackagerTE(); }
    }

    public static class RepackagerTE extends TileEntityPackager {
        /** redstone pulse (or every 2 s): take every package behind, merge contents per address, box them up again */
        @Override
        public void pack() {
            net.minecraftforge.items.IItemHandler inv = this.back();
            if (inv == null) return;
            Map<String, List<ItemStack>> byAddress = new LinkedHashMap<>();
            Map<String, Integer> boxes = new LinkedHashMap<>();
            for (int i = 0; i < inv.getSlots(); i++) {
                ItemStack s = inv.getStackInSlot(i);
                if (!(s.getItem() instanceof ItemPackage)) continue;
                String a = ItemPackage.address(s);
                boxes.merge(a, s.getCount(), Integer::sum);
            }
            for (Map.Entry<String, Integer> b : boxes.entrySet()) {
                if (b.getValue() < 2) continue;                          // nothing to merge
                for (int i = 0; i < inv.getSlots(); i++) {
                    ItemStack s = inv.getStackInSlot(i);
                    if (!(s.getItem() instanceof ItemPackage) || !ItemPackage.address(s).equals(b.getKey())) continue;
                    ItemStack got = inv.extractItem(i, s.getCount(), false);
                    for (int k = 0; k < got.getCount(); k++)
                        for (ItemStack c : ItemPackage.contents(got)) merge(byAddress.computeIfAbsent(b.getKey(), x -> new ArrayList<>()), c);
                }
            }
            for (Map.Entry<String, List<ItemStack>> e : byAddress.entrySet()) {
                List<ItemStack> l = e.getValue();
                for (int i = 0; i < l.size(); i += ItemPackage.SLOTS) this.queue(l.subList(i, Math.min(l.size(), i + ItemPackage.SLOTS)), e.getKey());
            }
            if (!byAddress.isEmpty()) this.world.playSound(null, this.pos, SoundEvents.BLOCK_CLOTH_PLACE, SoundCategory.BLOCKS, 1, 0.9F);
        }

        private static void merge(List<ItemStack> into, ItemStack s) {
            ItemStack left = s.copy();
            for (ItemStack o : into) {
                if (!ItemHandlerHelper.canItemStacksStack(o, left)) continue;
                int move = Math.min(left.getCount(), o.getMaxStackSize() - o.getCount());
                o.grow(move); left.shrink(move);
                if (left.isEmpty()) return;
            }
            into.add(left);
        }

        @Override
        public void update() {
            super.update();
            if (!this.world.isRemote && this.world.getTotalWorldTime() % 40 == 0) this.pack();
        }
    }

    // ------------------------------------------------------------------ requester ghost screen
    /** ghost list of up to 9 items with amounts and an address, edited on the Legacy+ ghost screen */
    public abstract static class OrderTE extends LPTileBase implements LPConfig.Configurable {
        public final ItemStackHandler ghost = new ItemStackHandler(10);
        public final int[] counts = {1, 1, 1, 1, 1, 1, 1, 1, 1, 1};
        public String address = "";

        public abstract boolean hasTarget();

        public String network() { return StockNetworks.signText(this.world, this.pos, "main"); }

        public List<ItemStack> order() {
            List<ItemStack> l = new ArrayList<>();
            for (int i = 0; i < 9; i++) {
                ItemStack g = this.ghost.getStackInSlot(i);
                if (!g.isEmpty()) l.add(ItemHandlerHelper.copyStackWithSize(g, this.counts[i]));
            }
            return l;
        }

        @Override
        protected void save(NBTTagCompound t) {
            t.setTag("Ghost", this.ghost.serializeNBT());
            t.setIntArray("Counts", this.counts);
            t.setString("Address", this.address);
        }

        @Override
        protected void load(NBTTagCompound t) {
            if (t.hasKey("Ghost")) this.ghost.deserializeNBT(t.getCompoundTag("Ghost"));
            if (this.ghost.getSlots() != 10) this.ghost.setSize(10);
            int[] c = t.getIntArray("Counts");
            for (int i = 0; i < Math.min(c.length, 10); i++) this.counts[i] = c[i];
            this.address = t.getString("Address");
        }

        /** from the ghost screen: counts + address (the ghost items travel through the container) */
        @Override
        public void applyConfig(EntityPlayer player, NBTTagCompound tag) {
            int[] c = tag.getIntArray("Counts");
            for (int i = 0; i < Math.min(c.length, 10); i++) this.counts[i] = Math.max(1, Math.min(c[i], 9999));
            this.address = LPConfig.clip(tag.getString("Address"), 32);
            this.sync();
        }
    }

    /** blocks that open the ghost screen on right-click */
    public abstract static class OrderBlock extends Block implements ITileEntityProvider {
        OrderBlock() {
            super(Material.IRON, MapColor.BROWN);
            this.setSoundType(SoundType.METAL);
            this.setHardness(1.5F);
        }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND) return false;
            if (!world.isRemote) player.openGui("create", LPGhost.GUI_ID, world, pos.getX(), pos.getY(), pos.getZ());
            return true;
        }
    }

    /** Create's RedstoneRequesterBlock: on a redstone pulse, orders its list from the network to its address */
    public static class Requester extends OrderBlock {
        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new RequesterTE(); }

        @Override
        public void neighborChanged(IBlockState state, World world, BlockPos pos, Block block, BlockPos from) {
            if (world.isRemote) return;
            TileEntity te = world.getTileEntity(pos);
            if (!(te instanceof RequesterTE)) return;
            RequesterTE r = (RequesterTE) te;
            boolean p = world.isBlockPowered(pos);
            if (p && !r.powered) r.request();
            r.powered = p;
        }
    }

    public static class RequesterTE extends OrderTE {
        public boolean powered;

        @Override public boolean hasTarget() { return false; }

        void request() {
            List<ItemStack> o = this.order();
            if (o.isEmpty()) return;
            int sent = StockNetworks.order(this.world, this.network(), this.address, o);
            this.world.playSound(null, this.pos, SoundEvents.BLOCK_NOTE_PLING, SoundCategory.BLOCKS, 0.5F, sent > 0 ? 1.5F : 0.6F);
        }

        @Override protected void save(NBTTagCompound t) { super.save(t); t.setBoolean("Powered", this.powered); }
        @Override protected void load(NBTTagCompound t) { super.load(t); this.powered = t.getBoolean("Powered"); }
    }

    // ------------------------------------------------------------------ table cloths + shopping list
    /**
     * Create's TableClothBlock: a cloth over a table that shows up to 4 items. Sneak-right-click with an item to set the
     * price (the whole held stack); then it is a shop - others right-click it to add its items to their Shopping List,
     * and pay for the list at a Stock Ticker of the shop's network, which sends the goods (addressed to the buyer).
     */
    public static class TableCloth extends Block implements ITileEntityProvider {
        @Nullable public final EnumDyeColor color;
        public final String metal;

        public TableCloth(@Nullable EnumDyeColor color, String metal) {
            super(metal.isEmpty() ? Material.CLOTH : Material.IRON, MapColor.WOOD);
            this.color = color;
            this.metal = metal;
            this.setSoundType(metal.isEmpty() ? SoundType.CLOTH : SoundType.METAL);
            this.setHardness(0.5F);
        }

        private static final AxisAlignedBB SHAPE = new AxisAlignedBB(0, 0, 0, 1, 1 / 16.0, 1);
        @Override public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return SHAPE; }
        @Override public boolean isFullCube(IBlockState state) { return false; }
        @Override public boolean isOpaqueCube(IBlockState state) { return false; }
        @Override public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return f == EnumFacing.DOWN ? BlockFaceShape.SOLID : BlockFaceShape.UNDEFINED; }

        @Override
        public boolean canPlaceBlockAt(World w, BlockPos p) { return super.canPlaceBlockAt(w, p) && !w.isAirBlock(p.down()); }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new ClothTE(); }

        @Override
        public void breakBlock(World world, BlockPos pos, IBlockState state) {
            TileEntity te = world.getTileEntity(pos);
            if (te instanceof ClothTE) for (ItemStack s : ((ClothTE) te).items) if (!s.isEmpty()) spawnAsEntity(world, pos, s);
            super.breakBlock(world, pos, state);
        }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND) return false;
            TileEntity te = world.getTileEntity(pos);
            if (!(te instanceof ClothTE)) return false;
            if (world.isRemote) return true;
            ClothTE c = (ClothTE) te;
            ItemStack held = player.getHeldItemMainhand();
            boolean shop = !c.price.isEmpty() && c.hasItems();
            if (player.isSneaking() && !held.isEmpty() && !(held.getItem() instanceof ShoppingList)) {
                c.price = held.copy();
                c.owner = player.getName();
                player.sendStatusMessage(new TextComponentString(TextFormatting.GOLD + "Price: " + c.price.getCount() + "x " + c.price.getDisplayName()), true);
            } else if (shop && !player.getName().equals(c.owner) && (held.isEmpty() || held.getItem() instanceof ShoppingList)) {
                ShoppingList.add(player, pos, c);
                return true;
            } else if (!held.isEmpty() && !(held.getItem() instanceof ShoppingList)) {
                for (int i = 0; i < 4; i++) if (c.items[i].isEmpty()) { c.items[i] = held.splitStack(held.getCount()); break; }
            } else if (held.isEmpty()) {
                if (player.isSneaking()) { c.price = ItemStack.EMPTY; player.sendStatusMessage(new TextComponentString(TextFormatting.GOLD + "Not for sale"), true); }
                else for (int i = 3; i >= 0; i--) if (!c.items[i].isEmpty()) { ItemHandlerHelper.giveItemToPlayer(player, c.items[i]); c.items[i] = ItemStack.EMPTY; break; }
            }
            c.sync();
            return true;
        }
    }

    public static class ClothTE extends LPTileBase {
        public final ItemStack[] items = {ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY};
        public ItemStack price = ItemStack.EMPTY;
        public String owner = "";

        boolean hasItems() { for (ItemStack s : this.items) if (!s.isEmpty()) return true; return false; }

        @Override
        protected void save(NBTTagCompound t) {
            NBTTagList l = new NBTTagList();
            for (ItemStack s : this.items) l.appendTag(s.writeToNBT(new NBTTagCompound()));
            t.setTag("Items", l);
            t.setTag("Price", this.price.writeToNBT(new NBTTagCompound()));
            t.setString("Owner", this.owner);
        }

        @Override
        protected void load(NBTTagCompound t) {
            NBTTagList l = t.getTagList("Items", 10);
            for (int i = 0; i < 4; i++) this.items[i] = i < l.tagCount() ? new ItemStack(l.getCompoundTagAt(i)) : ItemStack.EMPTY;
            this.price = new ItemStack(t.getCompoundTag("Price"));
            this.owner = t.getString("Owner");
        }
    }

    /** Create's ShoppingListItem: the purchases collected at table cloths, paid at the shop's Stock Ticker */
    public static class ShoppingList extends Item {
        public ShoppingList() { this.setMaxStackSize(1); }

        static void add(EntityPlayer player, BlockPos cloth, ClothTE c) {
            ItemStack list = player.getHeldItemMainhand();
            if (!(list.getItem() instanceof ShoppingList)) {
                list = new ItemStack(LPInit.SHOPPING_LIST);
                player.setHeldItem(EnumHand.MAIN_HAND, list);
            }
            NBTTagCompound tag = list.hasTagCompound() ? list.getTagCompound() : new NBTTagCompound();
            NBTTagList entries = tag.getTagList("Entries", 10);
            boolean found = false;
            for (int i = 0; i < entries.tagCount(); i++) {
                NBTTagCompound e = entries.getCompoundTagAt(i);
                if (e.getLong("Cloth") == cloth.toLong()) { e.setInteger("Amount", e.getInteger("Amount") + 1); found = true; break; }
            }
            if (!found) {
                NBTTagCompound e = new NBTTagCompound();
                e.setLong("Cloth", cloth.toLong());
                e.setInteger("Amount", 1);
                entries.appendTag(e);
            }
            tag.setTag("Entries", entries);
            list.setTagCompound(tag);
            player.world.playSound(null, cloth, SoundEvents.ENTITY_ITEM_PICKUP, SoundCategory.PLAYERS, 1F, 1.2F);
            player.sendStatusMessage(new TextComponentString(TextFormatting.GREEN + "Added to your shopping list"), true);
        }

        @Override
        public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
            if (!stack.hasTagCompound() || world == null) { tooltip.add(TextFormatting.GRAY + "Empty"); return; }
            NBTTagList entries = stack.getTagCompound().getTagList("Entries", 10);
            for (int i = 0; i < entries.tagCount(); i++) {
                NBTTagCompound e = entries.getCompoundTagAt(i);
                TileEntity te = world.getTileEntity(BlockPos.fromLong(e.getLong("Cloth")));
                if (!(te instanceof ClothTE)) continue;
                ClothTE c = (ClothTE) te;
                for (ItemStack s : c.items) if (!s.isEmpty()) tooltip.add(TextFormatting.GRAY + "" + (s.getCount() * e.getInteger("Amount")) + "x " + s.getDisplayName());
                tooltip.add(TextFormatting.GOLD + "  for " + (c.price.getCount() * e.getInteger("Amount")) + "x " + c.price.getDisplayName());
            }
            tooltip.add(TextFormatting.DARK_GRAY + "Hand it to the shop's Stock Ticker to pay");
        }
    }

    /** paying a shopping list at a Stock Ticker (right-click it with the list) */
    @SubscribeEvent
    public static void payAtTicker(PlayerInteractEvent.RightClickBlock event) {
        ItemStack list = event.getItemStack();
        if (!(list.getItem() instanceof ShoppingList) || !(event.getWorld().getBlockState(event.getPos()).getBlock() instanceof BlockStockTicker)) return;
        event.setCanceled(true);
        event.setCancellationResult(EnumActionResult.SUCCESS);
        World world = event.getWorld();
        if (world.isRemote || !list.hasTagCompound()) return;
        EntityPlayer player = event.getEntityPlayer();
        String net = StockNetworks.signText(world, event.getPos(), "main");
        NBTTagList entries = list.getTagCompound().getTagList("Entries", 10);
        List<ItemStack> goods = new ArrayList<>(), cost = new ArrayList<>();
        for (int i = 0; i < entries.tagCount(); i++) {
            NBTTagCompound e = entries.getCompoundTagAt(i);
            BlockPos cp = BlockPos.fromLong(e.getLong("Cloth"));
            TileEntity te = world.getTileEntity(cp);
            if (!(te instanceof ClothTE) || cp.distanceSq(event.getPos()) > 32 * 32) continue;
            ClothTE c = (ClothTE) te;
            int n = e.getInteger("Amount");
            for (ItemStack s : c.items) if (!s.isEmpty()) goods.add(ItemHandlerHelper.copyStackWithSize(s, s.getCount() * n));
            if (!c.price.isEmpty()) cost.add(ItemHandlerHelper.copyStackWithSize(c.price, c.price.getCount() * n));
        }
        if (goods.isEmpty()) { player.sendStatusMessage(new TextComponentString(TextFormatting.RED + "Nothing on this list is sold here"), true); return; }
        // check stock, then payment, then order
        List<ItemStack> stock = StockNetworks.stock(world, net);
        for (ItemStack g : goods) {
            int have = 0;
            for (ItemStack s : stock) if (ItemHandlerHelper.canItemStacksStack(s, g)) have += s.getCount();
            if (have < g.getCount()) { player.sendStatusMessage(new TextComponentString(TextFormatting.RED + "Out of stock: " + g.getDisplayName()), true); return; }
        }
        for (ItemStack c : cost) if (count(player, c) < c.getCount()) {
            player.sendStatusMessage(new TextComponentString(TextFormatting.RED + "You need " + c.getCount() + "x " + c.getDisplayName()), true);
            return;
        }
        List<TileEntityPackager> packagers = StockNetworks.packagers(world, net);
        for (ItemStack c : cost) {
            take(player, c);
            ItemStack left = c.copy();
            for (TileEntityPackager p : packagers) if (!left.isEmpty() && p.back() != null) left = ItemHandlerHelper.insertItemStacked(p.back(), left, false);
            if (!left.isEmpty()) ItemHandlerHelper.giveItemToPlayer(player, left);   // shop storage full: keep it
        }
        StockNetworks.order(world, net, player.getName(), goods);
        player.setHeldItem(event.getHand(), ItemStack.EMPTY);
        world.playSound(null, event.getPos(), SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.BLOCKS, 0.5F, 1.4F);
        player.sendStatusMessage(new TextComponentString(TextFormatting.GREEN + "Purchase complete - your order is packaged for \"" + player.getName() + "\""), true);
    }

    private static int count(EntityPlayer p, ItemStack want) {
        int n = 0;
        for (ItemStack s : p.inventory.mainInventory) if (ItemHandlerHelper.canItemStacksStack(s, want)) n += s.getCount();
        return n;
    }

    private static void take(EntityPlayer p, ItemStack want) {
        int need = want.getCount();
        for (ItemStack s : p.inventory.mainInventory) {
            if (need <= 0) break;
            if (!ItemHandlerHelper.canItemStacksStack(s, want)) continue;
            int t = Math.min(need, s.getCount());
            s.shrink(t);
            need -= t;
        }
    }
}
