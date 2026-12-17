package nl.melonstudios.create.aeronautics;

import com.google.common.collect.ImmutableList;
import com.melonstudios.melonlib.network.TrackedByteBuf;
import io.netty.buffer.ByteBuf;
import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Items;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemDye;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityFurnace;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.IStringSerializable;
import net.minecraft.util.NonNullList;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.text.translation.I18n;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.network.internal.FMLProxyPacket;
import net.minecraftforge.fml.common.registry.GameRegistry;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.ItemStackHandler;
import nl.melonstudios.create.block.BlockKineticHorizontalBase;
import nl.melonstudios.create.init.BlockInit;
import nl.melonstudios.create.init.ItemInit;
import nl.melonstudios.create.legacyplus.LPTileBase;
import nl.melonstudios.create.network.SPacketBase;
import nl.melonstudios.create.recipe.sequence.SequenceResult;
import nl.melonstudios.create.recipe.sequence.SequenceStep;
import nl.melonstudios.create.recipe.sequence.SequencedRecipes;
import com.melonstudios.melonlib.recipe.Ingredient;
import nl.melonstudios.create.tileentity.TileEntityKineticGeneratorBase;
import nl.melonstudios.create.util.ShipSpace;

import javax.annotation.Nullable;
import java.io.IOException;
import java.util.Random;

/**
 * Create Simulated parity: Nameplates (16 dyes), Portable Engines (16 dyes), the Gyroscopic Mechanism (+ its incomplete
 * sequenced-assembly item) and the incomplete Engine Assembly. Based on Create Simulated by the Simulated Team (code
 * MIT): NameplateBlock(+Entity, Renderer, Screen), PortableEngineBlock(+Entity). Their art is All Rights Reserved: ours
 * comes from tools/gen_parity_core.py. 1.12: the dye colour lives in the tile entity (one block, 16 item subtypes),
 * like our Bits 'n' Bobs nixie boards, instead of 16 blocks.
 */
@Mod.EventBusSubscriber(modid = "create")
public final class SimParity {
    private SimParity() { }

    public static final PropertyDirection FACING = PropertyDirection.create("facing", EnumFacing.Plane.HORIZONTAL);
    public static final PropertyEnum<Position> POSITION = PropertyEnum.create("position", Position.class);
    public static final PropertyBool LIT = PropertyBool.create("lit");

    static final CreativeTabs TAB = ItemInit.TAB_CREATE;

    public static final Nameplate NAMEPLATE = named(new Nameplate(), "nameplate");
    public static final PortableEngine PORTABLE_ENGINE = named(new PortableEngine(), "portable_engine");
    public static final Item GYROSCOPIC_MECHANISM = item(new Item(), "gyroscopic_mechanism");
    public static final Item INCOMPLETE_GYROSCOPIC_MECHANISM = item(new Item().setMaxStackSize(1), "incomplete_gyroscopic_mechanism");
    public static final Item INCOMPLETE_ENGINE_ASSEMBLY = item(new Item().setMaxStackSize(1), "incomplete_engine_assembly");

    private static <T extends Block> T named(T b, String name) {
        b.setRegistryName("create", name).setUnlocalizedName("create." + name).setCreativeTab(TAB);
        return b;
    }

    private static Item item(Item i, String name) { return i.setRegistryName("create", name).setUnlocalizedName("create." + name).setCreativeTab(TAB); }

    @SubscribeEvent
    public static void registerBlocks(RegistryEvent.Register<Block> event) {
        if (!AeroInit.enabled()) return;
        event.getRegistry().registerAll(NAMEPLATE, PORTABLE_ENGINE);
        GameRegistry.registerTileEntity(NameplateTE.class, new net.minecraft.util.ResourceLocation("create", "sim_nameplate"));
        GameRegistry.registerTileEntity(EngineTE.class, new net.minecraft.util.ResourceLocation("create", "sim_portable_engine"));
    }

    @SubscribeEvent
    public static void registerItems(RegistryEvent.Register<Item> event) {
        if (!AeroInit.enabled()) return;
        event.getRegistry().registerAll(new DyedItem(NAMEPLATE).setRegistryName(NAMEPLATE.getRegistryName()),
                new DyedItem(PORTABLE_ENGINE).setRegistryName(PORTABLE_ENGINE.getRegistryName()),
                GYROSCOPIC_MECHANISM, INCOMPLETE_GYROSCOPIC_MECHANISM, INCOMPLETE_ENGINE_ASSEMBLY);
        // Simulated's sequenced assemblies (iron plate base)
        SequencedRecipes.instance.addRecipe("create:gyroscopic_mechanism", Ingredient.of("plateIron"), new ItemStack(INCOMPLETE_GYROSCOPIC_MECHANISM),
                ImmutableList.of(SequenceStep.deploying(new ItemStack(BlockInit.COG_SMALL)), SequenceStep.deploying(new ItemStack(BlockInit.SHAFT)),
                        SequenceStep.deploying(Ingredient.of("nuggetBrass"))), 5,
                new SequenceResult(new ItemStack(GYROSCOPIC_MECHANISM), 90F, new ItemStack(ItemInit.INGREDIENT, 1, 24), 4F, new ItemStack(Items.COMPASS), 1F));
        SequencedRecipes.instance.addRecipe("create:engine_assembly", Ingredient.of("plateIron"), new ItemStack(INCOMPLETE_ENGINE_ASSEMBLY),
                ImmutableList.of(SequenceStep.cutting(), SequenceStep.pressing()), 8,
                new SequenceResult(new ItemStack(AeroContent.ENGINE_ASSEMBLY), 50F, new ItemStack(Items.IRON_NUGGET), 15F, new ItemStack(Items.IRON_HELMET), 1F));
    }

    /** one item per block, 16 subtypes: the dye colour */
    public static class DyedItem extends ItemBlock {
        public DyedItem(Block b) {
            super(b);
            this.setHasSubtypes(true);
        }

        @Override
        public String getItemStackDisplayName(ItemStack s) {
            return I18n.translateToLocalFormatted("create.simulated.dyed", I18n.translateToLocal("create.simulated.color." + EnumDyeColor.byMetadata(s.getMetadata()).getName()),
                    I18n.translateToLocal(this.block.getUnlocalizedName() + ".name"));
        }

        @Override
        public void getSubItems(CreativeTabs tab, NonNullList<ItemStack> items) {
            if (this.isInCreativeTab(tab)) for (int c = 0; c < 16; c++) items.add(new ItemStack(this, 1, c));
        }

        @Override
        public boolean placeBlockAt(ItemStack stack, EntityPlayer player, World w, BlockPos pos, EnumFacing side, float hx, float hy, float hz, IBlockState state) {
            if (!super.placeBlockAt(stack, player, w, pos, side, hx, hy, hz, state)) return false;
            TileEntity te = w.getTileEntity(pos);
            if (te instanceof Dyed) ((Dyed) te).setColor(stack.getMetadata() & 15);
            return true;
        }
    }

    /** tile entities that carry the block's dye colour */
    public interface Dyed {
        int color();

        void setColor(int c);
    }

    @Nullable
    static Integer dyeOf(ItemStack s) {
        if (s.getItem() == Items.DYE) return EnumDyeColor.byDyeDamage(s.getMetadata()).getMetadata();
        for (EnumDyeColor c : EnumDyeColor.values())
            for (int id : net.minecraftforge.oredict.OreDictionary.getOreIDs(s))
                if (net.minecraftforge.oredict.OreDictionary.getOreName(id).equals("dye" + upper(c.getUnlocalizedName()))) return c.getMetadata();
        return null;
    }

    private static String upper(String s) { return Character.toUpperCase(s.charAt(0)) + s.substring(1); }

    static int colorAt(IBlockAccess w, BlockPos p) {
        TileEntity te = w.getTileEntity(p);
        return te instanceof Dyed ? ((Dyed) te).color() : 0;
    }

    // =================================================================== Nameplate
    public enum Position implements IStringSerializable {
        SINGLE, LEFT, MIDDLE, RIGHT;

        @Override
        public String getName() { return this.name().toLowerCase(java.util.Locale.ROOT); }
    }


    /**
     * A thin name plate on a wall (or on top of a block, facing the player). Plates of one colour side by side join into
     * one row and show one name across it; right-click to edit the name, a dye recolours the text, glowstone dust makes it
     * glow. Needs a block behind it or a plate of the row beside it (Simulated's canSurvive).
     */
    public static class Nameplate extends Block implements ITileEntityProvider {
        public Nameplate() {
            super(Material.WOOD, MapColor.WOOD);
            this.setHardness(0.8F);
            this.setSoundType(SoundType.WOOD);
            this.setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH).withProperty(POSITION, Position.SINGLE));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING, POSITION); }

        @Override
        public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(FACING, EnumFacing.getHorizontal(meta & 3)); }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(FACING).getHorizontalIndex(); }

        static boolean sameRow(IBlockAccess w, BlockPos p, EnumFacing f, int color) {
            IBlockState s = w.getBlockState(p);
            return s.getBlock() instanceof Nameplate && s.getValue(FACING) == f && colorAt(w, p) == color;
        }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getActualState(IBlockState s, IBlockAccess w, BlockPos p) {
            EnumFacing f = s.getValue(FACING);
            int c = colorAt(w, p);
            boolean l = sameRow(w, p.offset(f.rotateY()), f, c), r = sameRow(w, p.offset(f.rotateYCCW()), f, c);
            return s.withProperty(POSITION, l && r ? Position.MIDDLE : l ? Position.RIGHT : r ? Position.LEFT : Position.SINGLE);
        }

        @Override
        public IBlockState getStateForPlacement(World w, BlockPos pos, EnumFacing side, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(FACING, side.getAxis() == EnumFacing.Axis.Y ? placer.getHorizontalFacing().getOpposite() : side);
        }

        boolean supported(World w, BlockPos p, IBlockState s) {
            EnumFacing f = s.getValue(FACING);
            if (!w.isAirBlock(p.offset(f.getOpposite()))) return true;
            int c = colorAt(w, p);
            return sameRow(w, p.offset(f.rotateY()), f, c) || sameRow(w, p.offset(f.rotateYCCW()), f, c);
        }

        @Override
        @SuppressWarnings("deprecation")
        public void neighborChanged(IBlockState s, World w, BlockPos p, Block b, BlockPos from) {
            if (!w.isRemote && !this.supported(w, p, s)) { this.dropBlockAsItem(w, p, s, 0); w.setBlockToAir(p); }
        }

        @Override
        @SuppressWarnings("deprecation")
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) {
            switch (s.getValue(FACING)) {
                case NORTH: return new AxisAlignedBB(0, 4 / 16D, 14 / 16D, 1, 12 / 16D, 1);
                case SOUTH: return new AxisAlignedBB(0, 4 / 16D, 0, 1, 12 / 16D, 2 / 16D);
                case WEST: return new AxisAlignedBB(14 / 16D, 4 / 16D, 0, 1, 12 / 16D, 1);
                default: return new AxisAlignedBB(0, 4 / 16D, 0, 2 / 16D, 12 / 16D, 1);
            }
        }

        @Override
        @SuppressWarnings("deprecation")
        public boolean isOpaqueCube(IBlockState s) { return false; }

        @Override
        @SuppressWarnings("deprecation")
        public boolean isFullCube(IBlockState s) { return false; }

        @Override
        @SuppressWarnings("deprecation")
        public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return BlockFaceShape.UNDEFINED; }

        @Override
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World w, int meta) { return new NameplateTE(); }

        @Override
        public boolean onBlockActivated(World w, BlockPos pos, IBlockState s, EntityPlayer pl, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (pl.isSneaking()) return false;
            ItemStack held = pl.getHeldItem(hand);
            TileEntity te = w.getTileEntity(pos);
            if (!(te instanceof NameplateTE)) return false;
            NameplateTE n = (NameplateTE) te;
            Integer dye = held.isEmpty() ? null : dyeOf(held);
            if (dye != null || held.getItem() == Items.GLOWSTONE_DUST || held.getItem() == Items.NAME_TAG && held.hasDisplayName()) {
                if (!w.isRemote) {
                    for (NameplateTE t : row(w, pos)) {
                        if (dye != null) t.textColor = dye;
                        else if (held.getItem() == Items.GLOWSTONE_DUST) t.glowing = true;
                        else t.name = held.getDisplayName();
                        t.sync();
                    }
                    w.playSound(null, pos, dye != null ? SoundEvents.ENTITY_ITEMFRAME_ADD_ITEM : SoundEvents.BLOCK_NOTE_CHIME, SoundCategory.BLOCKS, 1, 1.1F);
                    if (!pl.capabilities.isCreativeMode && held.getItem() != Items.NAME_TAG) held.shrink(1);
                }
                return true;
            }
            if (!held.isEmpty() && held.getItem() == Item.getItemFromBlock(this)) return false;    // keep placing along the row
            if (w.isRemote) nl.melonstudios.create.CreateLegacy.proxy.openNameplateEditor(pos, n.name);
            return true;
        }

        /** every plate of this plate's row, left to right */
        static java.util.List<NameplateTE> row(World w, BlockPos pos) {
            IBlockState s = w.getBlockState(pos);
            EnumFacing f = s.getValue(FACING);
            int c = colorAt(w, pos);
            BlockPos start = pos;
            for (int i = 0; i < 64 && sameRow(w, start.offset(f.rotateY()), f, c); i++) start = start.offset(f.rotateY());
            java.util.List<NameplateTE> out = new java.util.ArrayList<>();
            for (BlockPos p = start; out.size() < 64 && sameRow(w, p, f, c); p = p.offset(f.rotateYCCW())) {
                TileEntity te = w.getTileEntity(p);
                if (te instanceof NameplateTE) out.add((NameplateTE) te);
            }
            return out;
        }

        @Override
        public void onBlockAdded(World w, BlockPos pos, IBlockState s) {
            // a new plate takes on its row's name
            if (w.isRemote) return;
            w.getMinecraftServer().addScheduledTask(() -> {
                java.util.List<NameplateTE> r = row(w, pos);
                for (NameplateTE t : r) if (!t.name.isEmpty() && t.getPos() != pos) {
                    TileEntity mine = w.getTileEntity(pos);
                    if (mine instanceof NameplateTE) { NameplateTE m = (NameplateTE) mine; m.name = t.name; m.textColor = t.textColor; m.glowing = t.glowing; m.sync(); }
                    break;
                }
            });
        }

        @Override
        public void getDrops(NonNullList<ItemStack> drops, IBlockAccess w, BlockPos pos, IBlockState s, int fortune) {
            drops.add(new ItemStack(this, 1, colorAt(w, pos)));
        }

        @Override
        public boolean removedByPlayer(IBlockState s, World w, BlockPos p, EntityPlayer pl, boolean willHarvest) {
            if (willHarvest) return true;            // keep the tile entity for getDrops (harvestBlock removes the block)
            return super.removedByPlayer(s, w, p, pl, false);
        }

        @Override
        public void harvestBlock(World w, EntityPlayer pl, BlockPos p, IBlockState s, @Nullable TileEntity te, ItemStack tool) {
            super.harvestBlock(w, pl, p, s, te, tool);
            w.setBlockToAir(p);
        }

        @Override
        public ItemStack getPickBlock(IBlockState s, RayTraceResult t, World w, BlockPos p, EntityPlayer pl) { return new ItemStack(this, 1, colorAt(w, p)); }
    }

    public static class NameplateTE extends LPTileBase implements Dyed {
        public String name = "";
        public int color, textColor = 15;
        public boolean glowing;

        @Override
        protected void save(NBTTagCompound t) {
            t.setString("Name", this.name);
            t.setByte("Color", (byte) this.color);
            t.setByte("TextColor", (byte) this.textColor);
            t.setBoolean("Glowing", this.glowing);
        }

        @Override
        protected void load(NBTTagCompound t) {
            this.name = t.getString("Name");
            this.color = t.getByte("Color") & 15;
            this.textColor = t.hasKey("TextColor") ? t.getByte("TextColor") & 15 : 15;
            this.glowing = t.getBoolean("Glowing");
            if (this.world != null && this.world.isRemote) this.world.markBlockRangeForRenderUpdate(this.pos.add(-1, 0, -1), this.pos.add(1, 0, 1));
        }

        @Override
        public int color() { return this.color; }

        @Override
        public void setColor(int c) { this.color = c; this.textColor = c == 15 ? 0 : 15; this.sync(); }

        @Override
        public net.minecraft.util.math.AxisAlignedBB getRenderBoundingBox() { return new AxisAlignedBB(this.pos).grow(32, 1, 32); }
    }

    /** client -> server: a new name for the row of plates at pos */
    public static final class Packet extends SPacketBase {
        public static final Packet INSTANCE = new Packet();

        public FMLProxyPacket name(BlockPos pos, String name) {
            PacketBuffer b = this.buf();
            b.writeBlockPos(pos);
            b.writeString(name.length() > 64 ? name.substring(0, 64) : name);
            return new FMLProxyPacket(b, nl.melonstudios.create.network.CreateLegacyPacketManager.CHANNEL);
        }

        @Nullable
        @Override
        public FMLProxyPacket handle(PacketBuffer data, EntityPlayerMP player) {
            BlockPos pos = data.readBlockPos();
            String name = data.readString(64).replaceAll("§.?", "");
            player.getServerWorld().addScheduledTask(() -> {
                if (!player.world.isBlockLoaded(pos) || ShipSpace.distSq(player, pos) > 12 * 12) return;
                if (!(player.world.getBlockState(pos).getBlock() instanceof Nameplate)) return;
                for (NameplateTE t : Nameplate.row(player.world, pos)) { t.name = name; t.sync(); }
            });
            return null;
        }
    }

    // =================================================================== Portable Engine

    /**
     * Simulated's Portable Engine: a small furnace engine. Right-click fuel in (any furnace fuel; hoppers too), empty hand
     * takes it back out; it burns one at a time and turns its shaft (the facing side) at 32 RPM with 64 SU per RPM of
     * capacity (2048 SU). A dye repaints it. Comparator: how much burn time is left (1 per 10 s, like Simulated).
     */
    public static class PortableEngine extends BlockKineticHorizontalBase implements ITileEntityProvider {
        public PortableEngine() {
            super(Material.IRON, MapColor.IRON);
            this.setHardness(2.5F);
            this.setSoundType(SoundType.METAL);
            this.setDefaultState(this.getDefaultState().withProperty(LIT, false));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING, LIT); }

        @Override
        public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(FACING, EnumFacing.getHorizontal(meta & 3)); }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(FACING).getHorizontalIndex(); }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getActualState(IBlockState s, IBlockAccess w, BlockPos p) {
            TileEntity te = w.getTileEntity(p);
            return s.withProperty(LIT, te instanceof EngineTE && ((EngineTE) te).lit);
        }

        @Override
        public boolean hasShaftTowards(World world, BlockPos pos, IBlockState state, EnumFacing side) { return side == state.getValue(FACING); }

        @Override
        public EnumFacing.Axis getRotationAxis(IBlockState state) { return state.getValue(FACING).getAxis(); }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World w, int meta) { return new EngineTE(); }

        @Override
        @SuppressWarnings("deprecation")
        public boolean isOpaqueCube(IBlockState s) { return false; }

        @Override
        @SuppressWarnings("deprecation")
        public boolean isFullCube(IBlockState s) { return false; }

        @Override
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

        @Override
        public boolean onBlockActivated(World w, BlockPos pos, IBlockState s, EntityPlayer pl, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            TileEntity te0 = w.getTileEntity(pos);
            if (!(te0 instanceof EngineTE) || pl.isSneaking()) return false;
            EngineTE te = (EngineTE) te0;
            ItemStack held = pl.getHeldItem(hand);
            Integer dye = held.isEmpty() ? null : dyeOf(held);
            if (dye != null) {
                if (!w.isRemote && te.color != dye) {
                    te.setColor(dye);
                    w.playSound(null, pos, SoundEvents.ENTITY_ITEMFRAME_ADD_ITEM, SoundCategory.BLOCKS, 1, 1.1F - w.rand.nextFloat() * 0.2F);
                }
                return true;
            }
            ItemStack in = te.fuel.getStackInSlot(0);
            if (held.isEmpty()) {
                if (in.isEmpty()) return false;
                if (!w.isRemote) {
                    pl.inventory.placeItemBackInInventory(w, te.fuel.extractItem(0, 64, false));
                    w.playSound(null, pos, SoundEvents.ENTITY_ITEM_PICKUP, SoundCategory.PLAYERS, 0.2F, 1 + w.rand.nextFloat());
                }
                return true;
            }
            if (EngineTE.burnTime(held) <= 0) return false;
            if (!w.isRemote) {
                ItemStack rest = te.fuel.insertItem(0, held.copy(), false);
                if (!pl.capabilities.isCreativeMode) pl.setHeldItem(hand, rest);
            }
            return true;
        }

        @Override
        @SuppressWarnings("deprecation")
        public boolean hasComparatorInputOverride(IBlockState s) { return true; }

        @Override
        @SuppressWarnings("deprecation")
        public int getComparatorInputOverride(IBlockState s, World w, BlockPos p) {
            TileEntity te = w.getTileEntity(p);
            return te instanceof EngineTE ? ((EngineTE) te).analog() : 0;
        }

        @Override
        public void breakBlock(World w, BlockPos pos, IBlockState s) {
            TileEntity te = w.getTileEntity(pos);
            if (te instanceof EngineTE) {
                ItemStack f = ((EngineTE) te).fuel.getStackInSlot(0);
                if (!f.isEmpty()) net.minecraft.inventory.InventoryHelper.spawnItemStack(w, pos.getX(), pos.getY(), pos.getZ(), f);
            }
            super.breakBlock(w, pos, s);
        }

        @Override
        public void getDrops(NonNullList<ItemStack> drops, IBlockAccess w, BlockPos pos, IBlockState s, int fortune) {
            drops.add(new ItemStack(this, 1, colorAt(w, pos)));
        }

        @Override
        public boolean removedByPlayer(IBlockState s, World w, BlockPos p, EntityPlayer pl, boolean willHarvest) {
            if (willHarvest) return true;
            return super.removedByPlayer(s, w, p, pl, false);
        }

        @Override
        public void harvestBlock(World w, EntityPlayer pl, BlockPos p, IBlockState s, @Nullable TileEntity te, ItemStack tool) {
            super.harvestBlock(w, pl, p, s, te, tool);
            w.setBlockToAir(p);
        }

        @Override
        public ItemStack getPickBlock(IBlockState s, RayTraceResult t, World w, BlockPos p, EntityPlayer pl) { return new ItemStack(this, 1, colorAt(w, p)); }

        @Override
        public void randomDisplayTick(IBlockState s, World w, BlockPos p, Random r) {
            TileEntity te = w.getTileEntity(p);
            if (!(te instanceof EngineTE) || !((EngineTE) te).lit) return;
            w.spawnParticle(net.minecraft.util.EnumParticleTypes.SMOKE_LARGE, p.getX() + 0.5, p.getY() + 1.05, p.getZ() + 0.5, 0, 0.04, 0);
            if (r.nextInt(10) == 0) w.playSound(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, SoundEvents.BLOCK_FURNACE_FIRE_CRACKLE, SoundCategory.BLOCKS, 0.6F, 0.8F, false);
        }
    }

    public static class EngineTE extends TileEntityKineticGeneratorBase implements Dyed {
        static final int RPM = 32, CAPACITY_PER_RPM = 64, THRESHOLD = 10 * 20;
        int burn, color = 14;
        boolean lit, superHeated, wasSuper;
        final ItemStackHandler fuel = new ItemStackHandler(1) {
            @Override
            public boolean isItemValid(int slot, ItemStack s) { return EngineTE.burnTime(s) > 0; }

            @Override
            protected void onContentsChanged(int slot) { EngineTE.this.markDirty(); }
        };

        /** furnace burn time; a blaze cake (not a furnace fuel) burns 4000 ticks superheated */
        static int burnTime(ItemStack s) {
            if (s.getItem() == ItemInit.INGREDIENT && s.getMetadata() == 31) return 4000;
            return TileEntityFurnace.getItemBurnTime(s);
        }

        int analog() {
            int total = this.burn;
            ItemStack f = this.fuel.getStackInSlot(0);
            if (!f.isEmpty()) total += EngineTE.burnTime(f) * f.getCount();
            return total > 0 ? Math.min(total / THRESHOLD, 14) + 1 : 0;
        }

        @Override
        public void tick() {
            super.tick();
            if (this.world == null || this.world.isRemote || this.isVirtual()) return;
            int before = this.analog();
            if (this.burn > 0) this.burn--;
            if (this.burn <= 0) {
                ItemStack f = this.fuel.getStackInSlot(0);
                int t = f.isEmpty() ? 0 : EngineTE.burnTime(f);
                if (t > 0) {
                    this.burn = t;
                    this.superHeated = f.getItem() == ItemInit.INGREDIENT && f.getMetadata() == 31;   // a blaze cake: Simulated's superheated burn, double speed
                    ItemStack cont = f.getItem().getContainerItem(f);
                    if (f.getCount() == 1 && !cont.isEmpty()) this.fuel.setStackInSlot(0, cont);
                    else this.fuel.extractItem(0, 1, false);
                }
            }
            boolean on = this.burn > 0;
            if (!on) this.superHeated = false;
            if (on != this.lit || on && this.superHeated != this.wasSuper) {
                this.lit = on;
                this.wasSuper = this.superHeated;
                this.updateGeneratedRotation();
                this.sync();
            }
            if (before != this.analog()) this.world.updateComparatorOutputLevel(this.pos, this.getBlockType());
        }

        EnumFacing facing() {
            IBlockState s = this.getState();
            return s.getBlock() instanceof PortableEngine ? s.getValue(BlockKineticHorizontalBase.FACING) : EnumFacing.NORTH;
        }

        @Override
        public float getGeneratedSpeed() {
            if (!this.lit) return 0;
            int rpm = this.superHeated ? RPM * 2 : RPM;
            return this.facing().getAxisDirection() == EnumFacing.AxisDirection.POSITIVE ? rpm : -rpm;
        }

        @Override
        public float calculateCapacity() { return this.lastCapacityProvided = this.lit ? CAPACITY_PER_RPM : 0; }

        @Override
        public int color() { return this.color; }

        @Override
        public void setColor(int c) { this.color = c & 15; this.sync(); }

        @Override
        public boolean hasCapability(Capability<?> cap, @Nullable EnumFacing f) {
            return cap == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY || super.hasCapability(cap, f);
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T> T getCapability(Capability<T> cap, @Nullable EnumFacing f) {
            return cap == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY ? (T) this.fuel : super.getCapability(cap, f);
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound t) {
            super.writeToNBT(t);
            t.setInteger("BurnTime", this.burn);
            t.setByte("Color", (byte) this.color);
            t.setBoolean("Lit", this.lit);
            t.setBoolean("SuperHeated", this.superHeated);
            t.setTag("Fuel", this.fuel.serializeNBT());
            return t;
        }

        @Override
        public void readFromNBT(NBTTagCompound t) {
            super.readFromNBT(t);
            this.burn = t.getInteger("BurnTime");
            this.color = t.hasKey("Color") ? t.getByte("Color") & 15 : 14;
            this.lit = t.getBoolean("Lit");
            this.superHeated = this.wasSuper = t.getBoolean("SuperHeated");
            this.fuel.deserializeNBT(t.getCompoundTag("Fuel"));
        }

        @Override
        public void writePacket(TrackedByteBuf buf) throws IOException {
            super.writePacket(buf);
            buf.writeByte(this.color);
            buf.writeBoolean(this.lit);
        }

        @Override
        public void readPacket(ByteBuf buf) throws IOException {
            super.readPacket(buf);
            int c = buf.readByte();
            boolean l = buf.readBoolean();
            if ((c != this.color || l != this.lit) && this.world != null) this.world.markBlockRangeForRenderUpdate(this.pos, this.pos);
            this.color = c;
            this.lit = l;
        }
    }
}
