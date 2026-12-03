package nl.melonstudios.create.logistics;

import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntitySign;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.world.World;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;
import nl.melonstudios.create.item.ItemPackage;
import nl.melonstudios.create.tileentity.TileEntityPackager;
import nl.melonstudios.create.tileentity.TileEntityStockLink;

import java.util.*;

/**
 * Server-side stock networks (simplified Create 6). Stock Links re-join their network every second; the name is the
 * text of a sign next to the link (or the ticker), "main" if there is none.
 * ponytail: networks live in memory and rebuild within a second after a reload; persist if that delay ever matters.
 */
public final class StockNetworks {
    private static final Map<String, Set<BlockPos>> NETS = new HashMap<>();

    private StockNetworks() {}

    private static String key(World w, String name) { return w.provider.getDimension() + ":" + name.trim().toLowerCase(); }

    public static void join(World w, String name, BlockPos link) { NETS.computeIfAbsent(key(w, name), k -> new HashSet<>()).add(link.toImmutable()); }

    public static String signText(World w, BlockPos pos, String fallback) {
        for (EnumFacing f : EnumFacing.VALUES) {
            TileEntity te = w.getTileEntity(pos.offset(f));
            if (!(te instanceof TileEntitySign)) continue;
            StringBuilder sb = new StringBuilder();
            for (ITextComponent line : ((TileEntitySign) te).signText) {
                String s = line == null ? "" : line.getUnformattedText().trim();
                if (!s.isEmpty()) sb.append(sb.length() > 0 ? " " : "").append(s);
            }
            if (sb.length() > 0) return sb.toString();
        }
        return fallback;
    }

    /** the packagers serving this network (stale links are dropped) */
    public static List<TileEntityPackager> packagers(World w, String name) {
        List<TileEntityPackager> out = new ArrayList<>();
        Set<BlockPos> set = NETS.get(key(w, name));
        if (set == null) return out;
        for (Iterator<BlockPos> it = set.iterator(); it.hasNext(); ) {
            TileEntity te = w.getTileEntity(it.next());
            if (!(te instanceof TileEntityStockLink) || !((TileEntityStockLink) te).network().equalsIgnoreCase(name)) { it.remove(); continue; }
            TileEntityPackager p = ((TileEntityStockLink) te).packager();
            if (p != null && p.back() != null && !out.contains(p)) out.add(p);
        }
        return out;
    }

    /** everything stored on the network, merged by item (counts can exceed 64) */
    public static List<ItemStack> stock(World w, String name) {
        List<ItemStack> out = new ArrayList<>();
        for (TileEntityPackager p : packagers(w, name)) {
            IItemHandler inv = p.back();
            for (int i = 0; i < inv.getSlots(); i++) {
                ItemStack s = inv.getStackInSlot(i);
                if (s.isEmpty() || s.getItem() instanceof ItemPackage) continue;
                ItemStack hit = null;
                for (ItemStack o : out) if (ItemHandlerHelper.canItemStacksStack(o, s)) { hit = o; break; }
                if (hit != null) hit.grow(s.getCount());
                else out.add(s.copy());
            }
        }
        out.sort(Comparator.comparing(ItemStack::getDisplayName));
        return out;
    }

    // ------------------------------------------------------------------ Create 6: summaries + request promises
    /** Create's InventorySummary cache (LogisticsManager.SUMMARIES, 20 ticks) */
    private static final Map<String, long[]> SUMMARY_TIME = new HashMap<>();
    private static final Map<String, List<ItemStack>> SUMMARY = new HashMap<>();
    /** Create's RequestPromiseQueue per network: [item stack (count = promised), created world time] */
    private static final Map<String, List<Object[]>> PROMISES = new HashMap<>();

    /** cached stock (refreshed every second); items that newly entered the network keep their promises, like Create's itemEnteredSystem */
    public static List<ItemStack> summary(World w, String name) {
        String k = key(w, name);
        long now = w.getTotalWorldTime();
        long[] t = SUMMARY_TIME.get(k);
        List<ItemStack> old = SUMMARY.get(k);
        if (old != null && t != null && now - t[0] < 20 && now >= t[0]) return old;
        List<ItemStack> fresh = stock(w, name);
        if (old != null)
            for (ItemStack s : fresh) {
                int delta = s.getCount() - countIn(old, s);
                if (delta > 0) itemEntered(w, name, s, delta);
            }
        SUMMARY.put(k, fresh);
        SUMMARY_TIME.put(k, new long[]{now});
        return fresh;
    }

    public static void invalidate(World w, String name) { SUMMARY_TIME.remove(key(w, name)); }

    public static int countIn(List<ItemStack> list, ItemStack like) {
        int n = 0;
        for (ItemStack s : list) if (ItemHandlerHelper.canItemStacksStack(s, like)) n += s.getCount();
        return n;
    }

    public static int count(World w, String name, ItemStack like) { return like.isEmpty() ? 0 : countIn(summary(w, name), like); }

    public static void promise(World w, String name, ItemStack item, int amount) {
        if (item.isEmpty() || amount <= 0) return;
        PROMISES.computeIfAbsent(key(w, name), x -> new ArrayList<>()).add(new Object[]{ItemHandlerHelper.copyStackWithSize(item, amount), w.getTotalWorldTime()});
    }

    /** Create's getTotalPromisedAndRemoveExpired; expiry in ticks, -1 = never */
    public static int promised(World w, String name, ItemStack item, int expiry) {
        List<Object[]> l = PROMISES.get(key(w, name));
        if (l == null || item.isEmpty()) return 0;
        int n = 0;
        long now = w.getTotalWorldTime();
        for (Iterator<Object[]> it = l.iterator(); it.hasNext(); ) {
            Object[] p = it.next();
            ItemStack s = (ItemStack) p[0];
            if (!ItemHandlerHelper.canItemStacksStack(s, item)) continue;
            if (expiry != -1 && now - (Long) p[1] >= expiry) { it.remove(); continue; }
            n += s.getCount();
        }
        return n;
    }

    public static void clearPromises(World w, String name, ItemStack item) {
        List<Object[]> l = PROMISES.get(key(w, name));
        if (l != null) l.removeIf(p -> ItemHandlerHelper.canItemStacksStack((ItemStack) p[0], item));
    }

    /** Create's RequestPromiseQueue.itemEnteredSystem: oldest promises first */
    public static void itemEntered(World w, String name, ItemStack item, int amount) {
        List<Object[]> l = PROMISES.get(key(w, name));
        if (l == null) return;
        for (Iterator<Object[]> it = l.iterator(); it.hasNext() && amount > 0; ) {
            ItemStack s = (ItemStack) it.next()[0];
            if (!ItemHandlerHelper.canItemStacksStack(s, item)) continue;
            int take = Math.min(amount, s.getCount());
            amount -= take;
            s.shrink(take);
            if (s.isEmpty()) it.remove();
        }
    }

    /**
     * Create's factory-gauge request: everything or nothing. Takes the items out of the network's chests (skipping
     * 'exclude', a restocked inventory) and sends them as ONE package run from the first packager that had any, so
     * a crafting arrangement ('craft', 9 slots, may be empty) travels together like Create's PackageOrderWithCrafts.
     * ponytail: items from other packagers' chests leave through the first packager; Create sends one package per packager.
     */
    public static boolean request(World w, String name, String address, List<ItemStack> wanted, List<ItemStack> craft, @javax.annotation.Nullable IItemHandler exclude) {
        List<TileEntityPackager> ps = packagers(w, name);
        ps.removeIf(p -> p.back() == exclude && exclude != null);
        for (ItemStack want : wanted) {
            int have = 0;
            for (TileEntityPackager p : ps) {
                IItemHandler inv = p.back();
                for (int i = 0; i < inv.getSlots(); i++) if (ItemHandlerHelper.canItemStacksStack(inv.getStackInSlot(i), want)) have += inv.getStackInSlot(i).getCount();
            }
            if (have < want.getCount()) return false;
        }
        List<ItemStack> picked = new ArrayList<>();
        TileEntityPackager first = null;
        for (ItemStack w0 : wanted) {
            ItemStack want = w0.copy();
            for (TileEntityPackager p : ps) {
                IItemHandler inv = p.back();
                for (int i = 0; i < inv.getSlots() && want.getCount() > 0; i++) {
                    ItemStack s = inv.getStackInSlot(i);
                    if (!ItemHandlerHelper.canItemStacksStack(s, want)) continue;
                    ItemStack got = inv.extractItem(i, Math.min(want.getCount(), s.getMaxStackSize()), false);
                    if (got.isEmpty()) continue;
                    if (first == null) first = p;
                    want.shrink(got.getCount());
                    picked.add(got);
                }
            }
        }
        if (first == null) return false;
        invalidate(w, name);
        boolean crafting = craft != null && !craft.isEmpty();
        for (int i = 0; i < picked.size(); i += ItemPackage.SLOTS) {
            List<ItemStack> part = picked.subList(i, Math.min(picked.size(), i + ItemPackage.SLOTS));
            if (crafting && i == 0 && picked.size() <= ItemPackage.SLOTS) first.queueCraft(part, address, craft);
            else first.queue(part, address);
        }
        return true;
    }

    /** pull the order out of the network's chests and queue it as packages to 'address'; returns items sent */
    public static int order(World w, String name, String address, List<ItemStack> wanted) {
        int sent = 0;
        for (TileEntityPackager p : packagers(w, name)) {
            List<ItemStack> picked = new ArrayList<>();
            IItemHandler inv = p.back();
            for (ItemStack want : wanted) {
                for (int i = 0; i < inv.getSlots() && want.getCount() > 0; i++) {
                    ItemStack s = inv.getStackInSlot(i);
                    if (!ItemHandlerHelper.canItemStacksStack(s, want)) continue;
                    ItemStack got = inv.extractItem(i, Math.min(want.getCount(), s.getMaxStackSize()), false);
                    if (got.isEmpty()) continue;
                    want.shrink(got.getCount());
                    sent += got.getCount();
                    picked.add(got);
                }
            }
            for (int i = 0; i < picked.size(); i += ItemPackage.SLOTS)
                p.queue(picked.subList(i, Math.min(picked.size(), i + ItemPackage.SLOTS)), address);
        }
        return sent;
    }
}
