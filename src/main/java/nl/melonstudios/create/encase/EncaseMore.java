package nl.melonstudios.create.encase;

import com.melonstudios.melonlib.blockdict.BlockDictionary;
import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.world.World;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import nl.melonstudios.create.block.BlockCasing;
import nl.melonstudios.create.block.BlockChainDrive;
import nl.melonstudios.create.block.BlockChainGearshift;
import nl.melonstudios.create.block.BlockClutch;
import nl.melonstudios.create.block.BlockCogwheel;
import nl.melonstudios.create.block.BlockEncasedCogwheel;
import nl.melonstudios.create.block.BlockEncasedShaft;
import nl.melonstudios.create.block.BlockGearbox;
import nl.melonstudios.create.block.BlockGearshift;
import nl.melonstudios.create.block.fluid.BlockEncasedFluidPipe;
import nl.melonstudios.create.init.BlockInit;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/**
 * Casings on more blocks (feature idea: Create: Encased by iglee42, MIT; our own code and art, tools/gen_encase_more.py):
 * <ul>
 * <li>shafts, cogwheels and large cogwheels in copper, railway, refined radiance and shadow steel casing</li>
 * <li>fluid pipes in andesite, brass, railway, refined radiance and shadow steel casing</li>
 * <li>gearbox, gearshift, clutch, encased chain drive and adjustable chain gearshift re-cased in brass, copper or
 * railway casing: right-click with the casing (andesite casing puts the normal one back)</li>
 * </ul>
 * Like Create the casing is not used up; sneak-wrench takes it off again.
 */
@Mod.EventBusSubscriber(modid = "create")
public final class EncaseMore {
    private EncaseMore() { }

    public enum Casing {
        ANDESITE, BRASS, COPPER, RAILWAY, REFINED_RADIANCE, SHADOW_STEEL;

        final String id = this.name().toLowerCase(Locale.ROOT);

        ItemStack stack() {
            switch (this) {
                case REFINED_RADIANCE: return new ItemStack(BlockInit.REFINED_RADIANCE_CASING);
                case SHADOW_STEEL: return new ItemStack(BlockInit.SHADOW_STEEL_CASING);
                case BRASS: return new ItemStack(BlockInit.CASING, 1, BlockCasing.Variant.BRASS.getID());
                case COPPER: return new ItemStack(BlockInit.CASING, 1, BlockCasing.Variant.COPPER.getID());
                case RAILWAY: return new ItemStack(BlockInit.CASING, 1, BlockCasing.Variant.TRAIN.getID());
                default: return new ItemStack(BlockInit.CASING, 1, BlockCasing.Variant.ANDESITE.getID());
            }
        }

        @Nullable
        static Casing of(ItemStack held) {
            if (held.isEmpty() || !(held.getItem() instanceof ItemBlock)) return null;
            Block b = ((ItemBlock) held.getItem()).getBlock();
            if (b == BlockInit.REFINED_RADIANCE_CASING) return REFINED_RADIANCE;
            if (b == BlockInit.SHADOW_STEEL_CASING) return SHADOW_STEEL;
            if (b != BlockInit.CASING) return null;
            switch (BlockCasing.Variant.byID(held.getMetadata())) {
                case BRASS: return BRASS;
                case COPPER: return COPPER;
                case TRAIN: return RAILWAY;
                default: return ANDESITE;
            }
        }

        SoundType sound() { return this == ANDESITE || this == BRASS ? SoundType.WOOD : SoundType.METAL; }
    }

    private static final Casing[] KINETIC = {Casing.COPPER, Casing.RAILWAY, Casing.REFINED_RADIANCE, Casing.SHADOW_STEEL};
    private static final Casing[] PIPE = {Casing.ANDESITE, Casing.BRASS, Casing.RAILWAY, Casing.REFINED_RADIANCE, Casing.SHADOW_STEEL};
    private static final Casing[] RELAY = {Casing.BRASS, Casing.COPPER, Casing.RAILWAY};

    private static final List<Block> ALL = new ArrayList<>();
    private static final Map<Casing, Block> SHAFTS = new EnumMap<>(Casing.class), COGS = new EnumMap<>(Casing.class),
            LARGE_COGS = new EnumMap<>(Casing.class), PIPES = new EnumMap<>(Casing.class);
    /** re-cased relay -> the normal (andesite) block */
    private static final Map<Block, Block> BASE = new HashMap<>();
    /** normal relay -> its re-cased versions; filled at block registration (needs BlockInit) */
    private static final Map<Block, Map<Casing, Block>> RELAYS = new HashMap<>();

    static {
        for (Casing c : KINETIC) {
            SHAFTS.put(c, add(new Shaft(c)));
            COGS.put(c, add(new Cog(c, false)));
            LARGE_COGS.put(c, add(new Cog(c, true)));
        }
        for (Casing c : PIPE) PIPES.put(c, add(new Pipe(c)));
    }

    private static <T extends Block> T add(T b) { ALL.add(b); return b; }

    private static <T extends Block> T named(T b, String name) {
        b.setRegistryName("create", name);
        b.setUnlocalizedName("create." + name);
        return b;
    }

    private static void relay(Block base, Casing c, Block cased) {
        BASE.put(cased, base);
        RELAYS.computeIfAbsent(base, k -> new EnumMap<>(Casing.class)).put(c, add(cased));
    }

    @SubscribeEvent
    public static void registerBlocks(RegistryEvent.Register<Block> event) {
        for (Casing c : RELAY) {
            relay(BlockInit.GEARBOX, c, new Gearbox(c));
            relay(BlockInit.GEARSHIFT, c, named(new Gearshift(), c.id + "_gearshift"));
            relay(BlockInit.CLUTCH, c, named(new Clutch(), c.id + "_clutch"));
            relay(BlockInit.ENCASED_CHAIN_DRIVE, c, named(new ChainDrive(), c.id + "_encased_chain_drive"));
            relay(BlockInit.ADJUSTABLE_CHAIN_GEARSHIFT, c, named(new ChainGearshift(), c.id + "_adjustable_chain_gearshift"));
        }
        for (Block b : ALL) event.getRegistry().register(b);
    }

    @SubscribeEvent
    public static void registerRecipes(RegistryEvent.Register<net.minecraft.item.crafting.IRecipe> event) {
        for (Block b : BASE.keySet()) BlockDictionary.registerOre("create:wrenchPickup", b, true);
    }

    // ------------------------------------------------------------------ encasing hooks

    /** BlockEncasedShaft.tryEncase hook: a shaft / cogwheel clicked with one of the extra casings */
    @Nullable
    public static IBlockState encased(World w, BlockPos pos, IBlockState s, ItemStack held) {
        Casing c = Casing.of(held);
        if (c == null || !SHAFTS.containsKey(c)) return null;
        if (s.getBlock() == BlockInit.SHAFT)
            return SHAFTS.get(c).getDefaultState().withProperty(BlockEncasedShaft.AXIS, s.getValue(BlockEncasedShaft.AXIS));
        if (s.getBlock() instanceof BlockCogwheel && !(s.getBlock() instanceof nl.melonstudios.create.bitsnbobs.IFlangedCog))
            return copyAll(BlockEncasedCogwheel.getEncasedState(w, pos, s, false),
                    (((BlockCogwheel) s.getBlock()).isLarge ? LARGE_COGS : COGS).get(c).getDefaultState());
        return null;
    }

    /** BlockFluidPipe hook: the encased pipe for this casing (copper is Create's own) */
    @Nullable
    public static Block pipeFor(ItemStack held) {
        Casing c = Casing.of(held);
        return c == null ? null : PIPES.get(c);
    }

    private static IBlockState copyAll(IBlockState from, IBlockState to) {
        for (IProperty<?> p : from.getPropertyKeys()) to = copy(to, from, p);
        return to;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static IBlockState copy(IBlockState to, IBlockState from, IProperty p) {
        return to.getPropertyKeys().contains(p) ? to.withProperty(p, from.getValue(p)) : to;
    }

    /** right-click a gearbox / gearshift / clutch / chain drive with a casing: swap its casing */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void recase(PlayerInteractEvent.RightClickBlock event) {
        EntityPlayer p = event.getEntityPlayer();
        if (p.isSneaking() || event.getHand() != EnumHand.MAIN_HAND) return;
        Casing c = Casing.of(event.getItemStack());
        if (c == null) return;
        World w = event.getWorld();
        BlockPos pos = event.getPos();
        IBlockState s = w.getBlockState(pos);
        Block base = BASE.getOrDefault(s.getBlock(), s.getBlock());
        Map<Casing, Block> cased = RELAYS.get(base);
        if (cased == null) return;
        Block to = c == Casing.ANDESITE ? base : cased.get(c);
        if (to == null || to == s.getBlock()) return;
        if (!w.isRemote) swap(w, pos, s, to);
        event.setCanceled(true);
        event.setCancellationResult(EnumActionResult.SUCCESS);
    }

    private static void swap(World w, BlockPos pos, IBlockState s, Block to) {
        IBlockState n = copyAll(s, to.getDefaultState());
        w.setBlockState(pos, n, 3);
        SoundType sound = to.getSoundType(n, w, pos, null);
        w.playSound(null, pos, sound.getPlaceSound(), SoundCategory.BLOCKS, (sound.getVolume() + 1.0F) / 2.0F, sound.getPitch() * 0.8F);
    }

    /** sneak-wrench on a re-cased relay: back to the normal casing (a second sneak-wrench picks it up, like Create) */
    private static boolean uncase(World w, BlockPos pos, IBlockState s) {
        if (!w.isRemote) {
            w.playEvent(2001, pos, Block.getStateId(s));
            swap(w, pos, s, BASE.get(s.getBlock()));
        }
        return true;
    }

    private static Item baseItem(Block b) { return Item.getItemFromBlock(BASE.get(b)); }

    // ------------------------------------------------------------------ blocks

    public static class Shaft extends BlockEncasedShaft {
        final Casing casing;

        Shaft(Casing c) {
            super(false, c.id + "_encased_shaft");
            this.casing = c;
            this.setSoundType(c.sound());
        }

        @Override
        public ItemStack getPickBlock(IBlockState s, RayTraceResult t, World w, BlockPos p, EntityPlayer pl) {
            return t != null && t.sideHit != null && t.sideHit.getAxis() == s.getValue(AXIS) ? new ItemStack(BlockInit.SHAFT) : this.casing.stack();
        }
    }

    public static class Cog extends BlockEncasedCogwheel {
        final Casing casing;

        Cog(Casing c, boolean large) {
            super(false, large, c.id + "_encased_" + (large ? "large_" : "") + "cogwheel");
            this.casing = c;
            this.blockSoundType = c.sound();
        }

        @Override
        public ItemStack getPickBlock(IBlockState s, RayTraceResult t, World w, BlockPos p, EntityPlayer pl) {
            if (t != null && t.sideHit != null && t.sideHit.getAxis() != s.getValue(AXIS)) return super.getPickBlock(s, t, w, p, pl);
            return this.casing.stack();
        }
    }

    public static class Pipe extends BlockEncasedFluidPipe {
        final Casing casing;

        Pipe(Casing c) {
            this.casing = c;
            named(this, c.id + "_encased_fluid_pipe");
            this.setSoundType(c.sound());
        }

        @Override
        public ItemStack getPickBlock(IBlockState s, RayTraceResult t, World w, BlockPos p, EntityPlayer pl) {
            return t != null && t.sideHit != null && this.connectsTowards(w, p, s, t.sideHit) ? new ItemStack(BlockInit.FLUID_PIPE) : this.casing.stack();
        }
    }

    public static class Gearbox extends BlockGearbox {
        Gearbox(Casing c) { super(MapColor.WOOD, SoundType.WOOD, c.id + "_gearbox"); }
        @Override public Item getItemDropped(IBlockState s, Random r, int f) { return baseItem(this); }
        @Override public ItemStack getPickBlock(IBlockState s, RayTraceResult t, World w, BlockPos p, EntityPlayer pl) { return new ItemStack(baseItem(this), 1, this.damageDropped(s)); }
        @Override public boolean onSneakWrenched(World w, BlockPos p, IBlockState s, EntityPlayer pl) { return uncase(w, p, s); }
    }

    public static class Gearshift extends BlockGearshift {
        Gearshift() { super(MapColor.WOOD, SoundType.WOOD); }
        @Override public Item getItemDropped(IBlockState s, Random r, int f) { return baseItem(this); }
        @Override public ItemStack getPickBlock(IBlockState s, RayTraceResult t, World w, BlockPos p, EntityPlayer pl) { return new ItemStack(baseItem(this)); }
        @Override public boolean onSneakWrenched(World w, BlockPos p, IBlockState s, EntityPlayer pl) { return uncase(w, p, s); }
    }

    public static class Clutch extends BlockClutch {
        Clutch() { super(MapColor.WOOD, SoundType.WOOD); }
        @Override public Item getItemDropped(IBlockState s, Random r, int f) { return baseItem(this); }
        @Override public ItemStack getPickBlock(IBlockState s, RayTraceResult t, World w, BlockPos p, EntityPlayer pl) { return new ItemStack(baseItem(this)); }
        @Override public boolean onSneakWrenched(World w, BlockPos p, IBlockState s, EntityPlayer pl) { return uncase(w, p, s); }
    }

    public static class ChainDrive extends BlockChainDrive {
        @Override public Item getItemDropped(IBlockState s, Random r, int f) { return baseItem(this); }
        @Override public ItemStack getPickBlock(IBlockState s, RayTraceResult t, World w, BlockPos p, EntityPlayer pl) { return new ItemStack(baseItem(this)); }
        @Override public boolean onSneakWrenched(World w, BlockPos p, IBlockState s, EntityPlayer pl) { return uncase(w, p, s); }
    }

    public static class ChainGearshift extends BlockChainGearshift {
        @Override public Item getItemDropped(IBlockState s, Random r, int f) { return baseItem(this); }
        @Override public ItemStack getPickBlock(IBlockState s, RayTraceResult t, World w, BlockPos p, EntityPlayer pl) { return new ItemStack(baseItem(this)); }
        @Override public boolean onSneakWrenched(World w, BlockPos p, IBlockState s, EntityPlayer pl) { return uncase(w, p, s); }
    }
}
