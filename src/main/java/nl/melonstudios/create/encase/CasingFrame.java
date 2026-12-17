package nl.melonstudios.create.encase;

import io.netty.buffer.ByteBuf;
import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.text.translation.I18n;
import net.minecraft.world.World;
import net.minecraft.world.storage.WorldSavedData;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.init.ItemInit;
import nl.melonstudios.create.item.ItemWrench;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Casing Frame: encase ANY block (ours, vanilla or another mod's) without replacing it. The block stays in the world
 * untouched, so it keeps working; the frame and its panels are a per-dimension overlay drawn around it
 * ({@link CasingFrameClient}).
 * <ul>
 * <li>right-click a block with the Casing Frame: an edge frame goes around it (the item is used up)</li>
 * <li>right-click a framed face with a casing, or any full block, copycat-style: a panel of it on that face (not used
 * up, like Create's encasing); the same block again takes the panel off; sneak to place blocks against it instead</li>
 * <li>wrench a panel: takes that panel off; sneak-wrench: takes the frame off and gives it back</li>
 * </ul>
 * Our own design; the "any block gets a casing" idea is from Create: Encased (iglee42, MIT) and Create's copycats.
 */
@Mod.EventBusSubscriber(modid = "create")
public final class CasingFrame {
    private CasingFrame() { }

    public static final Item ITEM = new Item() {
        @SideOnly(Side.CLIENT)
        @Override
        public void addInformation(ItemStack stack, @Nullable World world, List<String> tip, ITooltipFlag flag) {
            tip.add(TextFormatting.GRAY + I18n.translateToLocal("create.casing_frame.tooltip"));
            tip.add(TextFormatting.GRAY + I18n.translateToLocal("create.casing_frame.tooltip2"));
        }
    }.setRegistryName("create", "casing_frame").setUnlocalizedName("create.casing_frame").setCreativeTab(ItemInit.TAB_CREATE);

    /** one framed block: the panel material (null = bare frame) and the faces that have a panel (bit = EnumFacing index) */
    public static final class Entry {
        @Nullable public final IBlockState material;
        public final int faces;

        Entry(@Nullable IBlockState material, int faces) {
            this.material = faces == 0 ? null : material;
            this.faces = material == null ? 0 : faces & 63;
        }

        public boolean panel(EnumFacing f) { return (this.faces >> f.getIndex() & 1) != 0; }
    }

    /** what the client knows about its current dimension */
    public static final Map<BlockPos, Entry> CLIENT = new HashMap<>();

    public static final class Data extends WorldSavedData {
        static final String ID = "create_casing_frames";
        final Map<BlockPos, Entry> frames = new HashMap<>();

        public Data(String name) { super(name); }

        static Data of(World w) {
            Data d = (Data) w.getPerWorldStorage().getOrLoadData(Data.class, ID);
            if (d == null) w.getPerWorldStorage().setData(ID, d = new Data(ID));
            return d;
        }

        @Override
        public void readFromNBT(NBTTagCompound nbt) {
            this.frames.clear();
            NBTTagList list = nbt.getTagList("Frames", 10);
            for (int i = 0; i < list.tagCount(); i++) {
                NBTTagCompound c = list.getCompoundTagAt(i);
                Block b = c.hasKey("block") ? Block.REGISTRY.getObject(new ResourceLocation(c.getString("block"))) : null;
                @SuppressWarnings("deprecation")
                IBlockState m = b == null || b == net.minecraft.init.Blocks.AIR ? null : b.getStateFromMeta(c.getByte("meta"));
                this.frames.put(BlockPos.fromLong(c.getLong("pos")), new Entry(m, c.getByte("faces")));
            }
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
            NBTTagList list = new NBTTagList();
            for (Map.Entry<BlockPos, Entry> e : this.frames.entrySet()) {
                NBTTagCompound c = new NBTTagCompound();
                c.setLong("pos", e.getKey().toLong());
                IBlockState m = e.getValue().material;
                if (m != null) {
                    c.setString("block", String.valueOf(m.getBlock().getRegistryName()));
                    c.setByte("meta", (byte) m.getBlock().getMetaFromState(m));
                    c.setByte("faces", (byte) e.getValue().faces);
                }
                list.appendTag(c);
            }
            nbt.setTag("Frames", list);
            return nbt;
        }
    }

    @Nullable
    public static Entry get(World w, BlockPos pos) {
        return w.isRemote ? CLIENT.get(pos) : Data.of(w).frames.get(pos);
    }

    /** server: set (or with null remove) the frame at pos and tell everyone in the dimension */
    private static void set(World w, BlockPos pos, @Nullable Entry e) {
        Data d = Data.of(w);
        if (e == null) d.frames.remove(pos); else d.frames.put(pos.toImmutable(), e);
        d.markDirty();
        Sync m = new Sync(false);
        m.put(pos, e);
        NET.sendToDimension(m, w.provider.getDimension());
    }

    // ------------------------------------------------------------------ interaction

    /** the panel a held block makes: any full cube without a tile entity */
    @Nullable
    @SuppressWarnings("deprecation")
    static IBlockState material(ItemStack held) {
        if (held.isEmpty() || !(held.getItem() instanceof ItemBlock)) return null;
        Block b = ((ItemBlock) held.getItem()).getBlock();
        IBlockState s = b.getStateFromMeta(held.getItem().getMetadata(held.getMetadata()));
        return s.isFullCube() && !b.hasTileEntity(s) ? s : null;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void click(PlayerInteractEvent.RightClickBlock event) {
        if (event.getHand() != EnumHand.MAIN_HAND) return;
        World w = event.getWorld();
        BlockPos pos = event.getPos();
        EntityPlayer p = event.getEntityPlayer();
        ItemStack held = event.getItemStack();
        EnumFacing face = event.getFace();
        Entry e = get(w, pos);
        Entry to;
        SoundType sound = SoundType.METAL;
        if (e == null) {
            IBlockState s = w.getBlockState(pos);
            if (held.getItem() != ITEM || s.getMaterial().isReplaceable() || s.getBlock().isAir(s, w, pos)) return;
            to = new Entry(null, 0);
            if (!w.isRemote && !p.capabilities.isCreativeMode) held.shrink(1);
        } else if (held.getItem() instanceof ItemWrench) {
            if (p.isSneaking()) {
                to = null;
                if (!w.isRemote && !p.capabilities.isCreativeMode) p.inventory.placeItemBackInInventory(w, new ItemStack(ITEM));
            } else if (face != null && e.panel(face)) to = new Entry(e.material, e.faces & ~(1 << face.getIndex()));
            else return;   // a bare face: the wrench works on the block inside
        } else {
            IBlockState m = p.isSneaking() || face == null ? null : material(held);
            if (m == null) return;   // anything else goes to the block inside
            boolean off = m == e.material && e.panel(face);
            to = new Entry(m, off ? e.faces & ~(1 << face.getIndex()) : e.faces | 1 << face.getIndex());
            sound = m.getBlock().getSoundType(m, w, pos, p);
        }
        if (!w.isRemote) {
            set(w, pos, to);
            w.playSound(null, pos, to == null ? sound.getBreakSound() : sound.getPlaceSound(), SoundCategory.BLOCKS, (sound.getVolume() + 1.0F) / 2.0F, sound.getPitch() * 0.8F);
        }
        event.setCanceled(true);
        event.setCancellationResult(EnumActionResult.SUCCESS);
    }

    private static void drop(World w, BlockPos pos) {
        set(w, pos, null);
        Block.spawnAsEntity(w, pos, new ItemStack(ITEM));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void broken(BlockEvent.BreakEvent event) {
        World w = event.getWorld();
        if (w.isRemote || event.isCanceled() || get(w, event.getPos()) == null) return;
        if (event.getPlayer() != null && event.getPlayer().capabilities.isCreativeMode) set(w, event.getPos(), null);
        else drop(w, event.getPos());
    }

    /** the block inside went away some other way (explosion, piston, contraption, another mod): the frame drops */
    @SubscribeEvent
    public static void tick(TickEvent.WorldTickEvent event) {
        World w = event.world;
        if (w.isRemote || event.phase != TickEvent.Phase.END || w.getTotalWorldTime() % 40 != 0) return;
        Data d = (Data) w.getPerWorldStorage().getOrLoadData(Data.class, Data.ID);
        if (d == null || d.frames.isEmpty()) return;
        // ponytail: scans every frame of the dimension every 2 s; index by chunk if a world ever has tens of thousands
        List<BlockPos> gone = new ArrayList<>();
        for (BlockPos pos : d.frames.keySet()) if (w.isBlockLoaded(pos) && w.isAirBlock(pos)) gone.add(pos);
        for (BlockPos pos : gone) drop(w, pos);
    }

    // ------------------------------------------------------------------ registry + sync

    @SubscribeEvent
    public static void registerItems(RegistryEvent.Register<Item> event) { event.getRegistry().register(ITEM); }

    private static SimpleNetworkWrapper NET;

    /** CreateLegacy#preInit */
    public static void init() {
        NET = NetworkRegistry.INSTANCE.newSimpleChannel("create_encase");
        NET.registerMessage(Sync.Handler.class, Sync.class, 0, Side.CLIENT);
    }

    // ponytail: a player gets the whole dimension's frames at once; send per watched chunk if that ever gets big
    private static void sendAll(EntityPlayer p) {
        if (!(p instanceof EntityPlayerMP)) return;
        Sync m = new Sync(true);
        m.pos.addAll(Data.of(p.world).frames.keySet());
        m.entries.addAll(Data.of(p.world).frames.values());
        NET.sendTo(m, (EntityPlayerMP) p);
    }

    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent e) { sendAll(e.player); }
    @SubscribeEvent public static void dimension(PlayerEvent.PlayerChangedDimensionEvent e) { sendAll(e.player); }
    @SubscribeEvent public static void respawn(PlayerEvent.PlayerRespawnEvent e) { sendAll(e.player); }

    /** server -> client: all frames of the dimension (full) or changed ones; a null entry = removed */
    public static final class Sync implements IMessage {
        boolean full;
        final List<BlockPos> pos = new ArrayList<>();
        final List<Entry> entries = new ArrayList<>();

        public Sync() { }
        Sync(boolean full) { this.full = full; }

        void put(BlockPos p, @Nullable Entry e) { this.pos.add(p); this.entries.add(e); }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeBoolean(this.full);
            buf.writeInt(this.pos.size());
            for (int i = 0; i < this.pos.size(); i++) {
                Entry e = this.entries.get(i);
                buf.writeLong(this.pos.get(i).toLong());
                buf.writeByte(e == null ? -1 : e.faces);
                if (e != null && e.faces != 0) buf.writeInt(Block.getStateId(e.material));
            }
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            this.full = buf.readBoolean();
            int n = buf.readInt();
            for (int i = 0; i < n; i++) {
                BlockPos p = BlockPos.fromLong(buf.readLong());
                int faces = buf.readByte();
                this.put(p, faces < 0 ? null : new Entry(faces == 0 ? null : Block.getStateById(buf.readInt()), faces));
            }
        }

        public static final class Handler implements IMessageHandler<Sync, IMessage> {
            @Override
            public IMessage onMessage(Sync m, MessageContext ctx) {
                FMLCommonHandler.instance().getWorldThread(ctx.netHandler).addScheduledTask(() -> {
                    if (m.full) CLIENT.clear();
                    for (int i = 0; i < m.pos.size(); i++) {
                        if (m.entries.get(i) == null) CLIENT.remove(m.pos.get(i)); else CLIENT.put(m.pos.get(i), m.entries.get(i));
                    }
                });
                return null;
            }
        }
    }
}
