package nl.melonstudios.create.aeronautics;

import com.melonstudios.melonlib.network.TrackedByteBuf;
import io.netty.buffer.ByteBuf;
import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.PacketBuffer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ITickable;
import net.minecraft.util.Rotation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.network.internal.FMLProxyPacket;
import nl.melonstudios.create.block.BlockKineticDirectionalBase;
import nl.melonstudios.create.block.redstone.BlockRedstoneLinker;
import nl.melonstudios.create.init.ItemInit;
import nl.melonstudios.create.item.ItemLinkedController;
import nl.melonstudios.create.legacyplus.LPTileBase;
import nl.melonstudios.create.network.CreateLegacyPacketManager;
import nl.melonstudios.create.network.SPacketBase;
import nl.melonstudios.create.savedata.WorldRedstoneSignals;
import nl.melonstudios.create.savedata.WorldRedstoneSignals.LinkFrequency;
import nl.melonstudios.create.tileentity.TileEntityKinetic;
import nl.melonstudios.create.tileentity.TileEntityKineticGeneratorBase;
import nl.melonstudios.create.tileentity.marker.ITileEntityWithSubInteractions;
import nl.melonstudios.create.tileentity.redstone.TileEntityRedstoneLinker;
import nl.melonstudios.create.util.ShipSpace;
import nl.melonstudios.create.util.SubInteractionBox;
import nl.melonstudios.create.util.interfaces.IRotate;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;

/**
 * Aeronautics finishing pass (Simulated: TorsionSpringBlock(Entity), LinkedTypewriterBlock(Entity),
 * Directional / ModulatingLinkedReceiverBlockEntity - code MIT, our own 1.12 rewrite). Nothing here touches Valkyrien
 * Skies: these blocks work on ships because ship blocks are ordinary blocks in the shipyard and the redstone-link
 * ranges are ship-aware ({@link ShipSpace}).
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public final class AeroFinish {
    private AeroFinish() { }

    // ================================================================== Torsion Spring
    /**
     * A shaft spring: the shaft BEHIND it (input) winds the front shaft (output) round by the set angle (1-360 deg,
     * wrench-scroll the sides) in the input's direction, then the output stops. When the input stops the spring turns
     * the output back to 0 - unless the spring gets redstone, then it holds where it is. Put a Mechanical Bearing on the
     * output and the bearing's contraption swings out and springs back: flaps, rudders, doors, gates. Comparators read
     * how far it is wound (0-15).
     */
    public static class TorsionSpring extends BlockKineticDirectionalBase implements ITileEntityProvider {
        public TorsionSpring() {
            super(Material.ROCK, MapColor.STONE);
            this.setHardness(2.0F);
            this.setSoundType(SoundType.WOOD);
        }

        @Override
        public boolean hasShaftTowards(World world, BlockPos pos, IBlockState state, EnumFacing side) { return side == state.getValue(FACING); }

        @Override
        public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, net.minecraft.client.util.ITooltipFlag flag) {
            for (String k : new String[]{"create.aeronautics.torsion_tip", "create.aeronautics.torsion_tip2"}) tooltip.add(net.minecraft.client.resources.I18n.format(k));
        }

        @Override
        public EnumFacing.Axis getRotationAxis(IBlockState state) { return state.getValue(FACING).getAxis(); }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new SpringTE(); }

        /** like a gearbox in a line: the output points away from the shaft you place it against */
        @Override
        public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing facing, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            EnumFacing f = placer.isSneaking() ? facing.getOpposite() : facing;
            return this.getDefaultState().withProperty(FACING, f);
        }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND || !player.getHeldItem(hand).isEmpty()) return false;
            TileEntity te = world.getTileEntity(pos);
            if (!(te instanceof SpringTE)) return false;
            if (!world.isRemote) {
                SpringTE s = (SpringTE) te;
                AeroBlocks.say(player, "create.aeronautics.torsion_status", Math.round(s.angle), s.limit, Math.round(s.getSpeed()),
                        world.isBlockPowered(pos) ? "holding (redstone)" : "springs back");
            }
            return true;
        }

        @Override
        @SuppressWarnings("deprecation")
        public boolean hasComparatorInputOverride(IBlockState state) { return true; }

        @Override
        @SuppressWarnings("deprecation")
        public int getComparatorInputOverride(IBlockState state, World world, BlockPos pos) {
            TileEntity te = world.getTileEntity(pos);
            if (!(te instanceof SpringTE)) return 0;
            SpringTE s = (SpringTE) te;
            return s.comparator();
        }
    }

    public static class SpringTE extends TileEntityKineticGeneratorBase implements ITileEntityWithSubInteractions {
        /** degrees the output is wound round (+ = turned with a positive axis speed) */
        public double angle, prevAngle;
        public int limit = 90;
        /** last non-zero input speed, the speed it unwinds at */
        float lastSpeed = 16;
        float generated;
        private int lastComparator = -1;
        private final List<SubInteractionBox> boxes = new ArrayList<>();

        public SpringTE() {
            SubInteractionBox.ScrollInteraction scroll = (player, sneaking, held, direction) -> {
                if (!SubInteractionBox.Helper.basicScrollRequirements(held, sneaking)) return false;
                int step = this.limit < 15 || (direction < 0 && this.limit <= 15) ? 1 : this.limit < 90 || (direction < 0 && this.limit <= 90) ? 5 : 15;
                this.limit = MathHelper.clamp(this.limit + (direction > 0 ? step : -step), 1, 360);
                if (player != null && !this.world.isRemote) player.sendStatusMessage(new net.minecraft.util.text.TextComponentTranslation("create.aeronautics.torsion_limit", this.limit), true);
                this.sync();
                return true;
            };
            for (EnumFacing side : EnumFacing.VALUES) this.boxes.add(SubInteractionBox.Helper.createCenteredSide(side, 0.25F, scroll));
        }

        @Override
        public List<SubInteractionBox> getSubInteractionBoxes() {
            List<SubInteractionBox> out = new ArrayList<>();
            EnumFacing f = this.facing();
            for (EnumFacing side : EnumFacing.VALUES) if (side.getAxis() != f.getAxis()) out.add(this.boxes.get(side.getIndex()));
            return out;
        }

        EnumFacing facing() {
            IBlockState s = this.getState();
            return s.getBlock() instanceof TorsionSpring ? s.getValue(BlockKineticDirectionalBase.FACING) : EnumFacing.UP;
        }

        /** speed of the shaft behind (same axis convention as ours), 0 when nothing turns there */
        float input() {
            EnumFacing f = this.facing();
            BlockPos back = this.pos.offset(f.getOpposite());
            TileEntity te = this.world.getTileEntity(back);
            if (!(te instanceof TileEntityKinetic)) return 0;
            IBlockState s = this.world.getBlockState(back);
            IRotate r = IRotate.is(s);
            if (r == null || !r.hasShaftTowards(this.world, back, s, f)) return 0;
            float sp = ((TileEntityKinetic) te).getSpeed();
            // a clutch / gearshift / transmission behind: only what its side facing us turns
            if (te instanceof nl.melonstudios.create.tileentity.TileEntitySplitShaftBase) sp *= ((nl.melonstudios.create.tileentity.TileEntitySplitShaftBase) te).getRotationSpeedModifier(f);
            return sp;
        }

        @Override
        public float getGeneratedSpeed() { return this.generated; }

        /** 0-15 by how far it is wound; "at rest" = within the half step it may stop short of 0 */
        int comparator() {
            double a = Math.abs(this.angle);
            if (a < Math.max(0.99, this.lastSpeed * 0.15 + 0.01)) return 0;
            return MathHelper.clamp((int) Math.ceil(a / this.limit * 15), 1, 15);
        }

        @Override
        public void tick() {
            super.tick();
            this.prevAngle = this.angle;
            if (this.world.isRemote) {          // follow the synced speed between packets (render only)
                this.angle += this.getSpeed() * 0.3;
                return;
            }
            float in = this.input();
            boolean powered = this.world.isBlockPowered(this.pos);
            double target;
            float rate;
            if (in != 0) { this.lastSpeed = Math.abs(in); target = this.limit * Math.signum(in); rate = Math.abs(in); }
            else if (!powered) { target = 0; rate = this.lastSpeed; }
            else { target = this.angle; rate = 0; }
            double remaining = target - this.angle;
            float want = 0;
            // run at the input's speed until less than half a step is left (a speed change mid-turn makes the
            // network re-link, which dropped the bearing's turned angle in test); the error is under half a step and
            // the way back takes the same number of steps, so a bearing on it always returns exactly to 0
            if (rate > 0 && Math.abs(remaining) > rate * 0.3 / 2) want = (float) (Math.signum(remaining) * rate);
            if (want != this.generated) {
                this.generated = want;
                this.updateGeneratedRotation();
            }
            this.angle += this.getSpeed() * 0.3;
            int c = this.comparator();
            if (c != this.lastComparator) {
                this.lastComparator = c;
                this.world.updateComparatorOutputLevel(this.pos, this.getBlockType());
            }
            if (this.getSpeed() != 0) this.markDirty();
        }

        @Override
        public void tickLazy() { }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
            super.writeToNBT(nbt);
            nbt.setDouble("SpringAngle", this.angle);
            nbt.setInteger("SpringLimit", this.limit);
            nbt.setFloat("SpringLastSpeed", this.lastSpeed);
            nbt.setFloat("SpringGenerated", this.generated);
            return nbt;
        }

        @Override
        public void readFromNBT(NBTTagCompound nbt) {
            super.readFromNBT(nbt);
            this.angle = this.prevAngle = nbt.getDouble("SpringAngle");
            this.limit = nbt.hasKey("SpringLimit") ? MathHelper.clamp(nbt.getInteger("SpringLimit"), 1, 360) : 90;
            this.lastSpeed = nbt.hasKey("SpringLastSpeed") ? nbt.getFloat("SpringLastSpeed") : 16;
            this.generated = nbt.getFloat("SpringGenerated");
        }

        @Override
        public void writePacket(TrackedByteBuf buf) throws IOException {
            super.writePacket(buf);
            buf.writeDouble(this.angle);
            buf.writeShort(this.limit);
        }

        @Override
        public void readPacket(ByteBuf buf) throws IOException {
            super.readPacket(buf);
            this.angle = buf.readDouble();
            this.limit = buf.readShort();
        }
    }

    // ================================================================== Linked Typewriter
    public static final PropertyDirection HFACING = BlockHorizontal.FACING;
    /** GLFW-free LWJGL2 key codes (Keyboard.KEY_*) used server side */
    public static final int KEY_CAPS = 58, KEY_W = 17, KEY_A = 30, KEY_S = 31, KEY_D = 32, KEY_SPACE = 57, KEY_LSHIFT = 42;

    /**
     * A keyboard on a desk: every key can carry its own Redstone Link frequency. Right-click it (empty hand) to sit at
     * it: the keys you press send their frequencies while held (your other controls are blocked; Esc leaves). Caps
     * Lock switches it to latch mode: a key press then flips that key on / off and it stays on after you leave (lamp
     * switches, burners, gear). Binding: sneak-right-click it, right-click a Redstone Link (or the typewriter itself to
     * clear), then press the key. Right-click it with a Linked Controller to copy that controller's six buttons onto
     * W A S D Space Shift.
     */
    public static class Typewriter extends Block implements ITileEntityProvider {
        private static final AxisAlignedBB BOX = new AxisAlignedBB(0, 0, 0, 1, 11 / 16.0, 1);

        public Typewriter() {
            super(Material.WOOD, MapColor.BROWN);
            this.setHardness(1.5F);
            this.setSoundType(SoundType.WOOD);
            this.setDefaultState(this.blockState.getBaseState().withProperty(HFACING, EnumFacing.NORTH));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, HFACING); }

        @Override
        public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, net.minecraft.client.util.ITooltipFlag flag) {
            for (String k : new String[]{"create.aeronautics.typewriter_tip", "create.aeronautics.typewriter_tip2", "create.aeronautics.typewriter_tip3"}) tooltip.add(net.minecraft.client.resources.I18n.format(k));
            NBTTagCompound be = stack.getSubCompound("BlockEntityTag");
            if (be != null) tooltip.add(net.minecraft.util.text.TextFormatting.GOLD + net.minecraft.client.resources.I18n.format("create.aeronautics.typewriter_key_count", be.getTagList("TypewriterKeys", 10).tagCount()));
        }

        /** like upstream: the typewriter keeps its bound keys when broken (placing it back restores them) */
        @Override
        public void harvestBlock(World world, EntityPlayer player, BlockPos pos, IBlockState state, @Nullable TileEntity te, ItemStack tool) {
            if (!(te instanceof TypewriterTE) || ((TypewriterTE) te).keys.isEmpty()) { super.harvestBlock(world, player, pos, state, te, tool); return; }
            player.addStat(net.minecraft.stats.StatList.getBlockStats(this));
            player.addExhaustion(0.005F);
            spawnAsEntity(world, pos, ((TypewriterTE) te).asItem());
        }

        /** creative breaking drops it too when it has keys (nothing is lost) */
        @Override
        public void onBlockHarvested(World world, BlockPos pos, IBlockState state, EntityPlayer player) {
            TileEntity te = world.getTileEntity(pos);
            if (!world.isRemote && player.capabilities.isCreativeMode && te instanceof TypewriterTE && !((TypewriterTE) te).keys.isEmpty())
                spawnAsEntity(world, pos, ((TypewriterTE) te).asItem());
            super.onBlockHarvested(world, pos, state, player);
        }

        /** a comparator reads 15 while someone types at it (upstream) */
        @Override
        public boolean hasComparatorInputOverride(IBlockState state) { return true; }

        @Override
        public int getComparatorInputOverride(IBlockState state, World world, BlockPos pos) {
            TileEntity te = world.getTileEntity(pos);
            return te instanceof TypewriterTE && ((TypewriterTE) te).inUse ? 15 : 0;
        }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(HFACING).getHorizontalIndex(); }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(HFACING, EnumFacing.getHorizontal(meta & 3)); }

        @Override
        public IBlockState getStateForPlacement(World w, BlockPos p, EnumFacing side, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(HFACING, placer.getHorizontalFacing().getOpposite());
        }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState withRotation(IBlockState s, Rotation r) { return s.withProperty(HFACING, r.rotate(s.getValue(HFACING))); }

        @Override
        @SuppressWarnings("deprecation")
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return BOX; }

        @Override
        public boolean isOpaqueCube(IBlockState state) { return false; }

        @Override
        public boolean isFullCube(IBlockState state) { return false; }

        @Override
        public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return f == EnumFacing.DOWN ? BlockFaceShape.SOLID : BlockFaceShape.UNDEFINED; }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new TypewriterTE(); }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND) return false;
            TileEntity te = world.getTileEntity(pos);
            if (!(te instanceof TypewriterTE)) return false;
            TypewriterTE t = (TypewriterTE) te;
            ItemStack held = player.getHeldItem(hand);
            if (held.getItem() instanceof ItemLinkedController) {
                if (!world.isRemote) AeroBlocks.say(player, "create.aeronautics.typewriter_copied", t.copyController(held));
                return true;
            }
            if (!held.isEmpty()) return false;
            if (player.isSneaking()) {
                if (world.isRemote) AeroFinishClient.startBind(pos);
                return true;
            }
            if (world.isRemote) { AeroFinishClient.startTyping(pos); return true; }
            t.startUsing(player);
            return true;
        }

        @Override
        public void breakBlock(World world, BlockPos pos, IBlockState state) {
            TileEntity te = world.getTileEntity(pos);
            if (te instanceof TypewriterTE) ((TypewriterTE) te).release();
            super.breakBlock(world, pos, state);
        }
    }

    public static class TypewriterTE extends LPTileBase implements ITickable {
        /** key code -> frequency */
        public final Map<Integer, LinkFrequency> keys = new TreeMap<>();
        public final Set<Integer> latched = new TreeSet<>();
        public boolean capsMode;
        public boolean inUse;
        @Nullable
        UUID user;
        final Set<Integer> held = new TreeSet<>();
        long lastInput;
        private final Set<LinkFrequency> applied = new HashSet<>();
        private boolean reapply = true;

        @Override
        public void update() {
            if (this.world.isRemote) return;
            if (this.reapply) { this.reapply = false; this.apply(); }
            if (this.user == null) return;
            EntityPlayer p = this.world.getPlayerEntityByUUID(this.user);
            if (p == null || ShipSpace.distSq(p, this.pos) > 8 * 8) { this.stopUsing(); return; }
            if (!this.held.isEmpty() && this.world.getTotalWorldTime() - this.lastInput > 30) { this.held.clear(); this.apply(); }
        }

        void startUsing(EntityPlayer player) {
            if (this.user != null && !this.user.equals(player.getUniqueID()) && this.world.getPlayerEntityByUUID(this.user) != null) {
                AeroBlocks.say(player, "create.aeronautics.typewriter_taken");
                return;
            }
            this.user = player.getUniqueID();
            this.inUse = true;
            this.lastInput = this.world.getTotalWorldTime();
            this.world.playSound(null, this.pos, SoundEvents.ENTITY_ITEMFRAME_ADD_ITEM, SoundCategory.BLOCKS, 0.6F, 1.2F);
            AeroBlocks.say(player, "create.aeronautics.typewriter_start", this.keys.size(), this.capsMode ? "ON" : "off");
            this.sync();
            this.world.updateComparatorOutputLevel(this.pos, this.getBlockType());
        }

        void stopUsing() {
            EntityPlayer p = this.user == null ? null : this.world.getPlayerEntityByUUID(this.user);
            this.user = null;
            this.inUse = false;
            this.held.clear();
            this.apply();
            this.world.playSound(null, this.pos, SoundEvents.BLOCK_NOTE_BELL, SoundCategory.BLOCKS, 0.5F, 1.6F);   // the carriage-return ding
            if (p != null) AeroBlocks.say(p, "create.aeronautics.typewriter_stop");
            this.sync();
            this.world.updateComparatorOutputLevel(this.pos, this.getBlockType());
        }

        /** server: the user's held keys right now (from the client) */
        void input(EntityPlayer player, Set<Integer> now) {
            if (this.user == null || !this.user.equals(player.getUniqueID())) return;
            this.lastInput = this.world.getTotalWorldTime();
            boolean dirty = false;
            for (int k : now) {
                if (this.held.contains(k)) continue;
                if (k == KEY_CAPS) {
                    this.capsMode = !this.capsMode;
                    AeroBlocks.say(player, this.capsMode ? "create.aeronautics.typewriter_caps_on" : "create.aeronautics.typewriter_caps_off");
                    dirty = true;
                } else if (this.capsMode && this.keys.containsKey(k)) {
                    if (!this.latched.remove(k)) this.latched.add(k);
                    dirty = true;
                }
            }
            this.held.clear();
            this.held.addAll(now);
            this.apply();
            if (dirty) this.sync();
        }

        /** send exactly the frequencies of held (not in latch mode) + latched keys */
        void apply() {
            if (this.world == null || this.world.isRemote) return;
            Set<LinkFrequency> want = new HashSet<>();
            for (Map.Entry<Integer, LinkFrequency> e : this.keys.entrySet())
                if (this.latched.contains(e.getKey()) || (!this.capsMode && this.held.contains(e.getKey()))) want.add(e.getValue());
            WorldRedstoneSignals signals = WorldRedstoneSignals.get(this.world);
            for (LinkFrequency f : new ArrayList<>(this.applied)) if (!want.contains(f)) {
                signals.setHeldSignal(f, this.pos, 0);
                WorldRedstoneSignals.updateAllLinksOfFreq(this.world, signals, f);
            }
            for (LinkFrequency f : want) if (!this.applied.contains(f)) {
                signals.setHeldSignal(f, this.pos, 15);
                WorldRedstoneSignals.updateAllLinksOfFreq(this.world, signals, f);
            }
            this.applied.clear();
            this.applied.addAll(want);
        }

        /** drop every signal (broken / unloaded); latches stay saved and come back on load */
        void release() {
            if (this.world == null || this.world.isRemote || this.applied.isEmpty()) return;
            WorldRedstoneSignals signals = WorldRedstoneSignals.get(this.world);
            for (LinkFrequency f : this.applied) {
                signals.setHeldSignal(f, this.pos, 0);
                WorldRedstoneSignals.updateAllLinksOfFreq(this.world, signals, f);
            }
            this.applied.clear();
        }

        @Override
        public void invalidate() {
            this.release();
            super.invalidate();
        }

        @Override
        public void onChunkUnload() {
            this.release();
            super.onChunkUnload();
        }

        ItemStack asItem() {
            ItemStack st = new ItemStack(this.getBlockType());
            NBTTagCompound tag = new NBTTagCompound();
            this.save(tag);
            tag.removeTag("InUse");
            st.setTagInfo("BlockEntityTag", tag);
            return st;
        }

        int copyController(ItemStack controller) {
            int[] codes = {KEY_W, KEY_A, KEY_S, KEY_D, KEY_SPACE, KEY_LSHIFT};      // Create's button order
            int n = 0;
            for (int i = 0; i < 6; i++) {
                LinkFrequency f = ItemLinkedController.frequency(controller, i);
                if (f == LinkFrequency.EMPTY) continue;
                this.keys.put(codes[i], f);
                n++;
            }
            this.apply();
            this.sync();
            return n;
        }

        void bind(int key, @Nullable LinkFrequency f) {
            if (f == null) { this.keys.remove(key); this.latched.remove(key); }
            else this.keys.put(key, f);
            this.apply();
            this.sync();
        }

        @Override
        protected void save(NBTTagCompound tag) {
            NBTTagList l = new NBTTagList();
            for (Map.Entry<Integer, LinkFrequency> e : this.keys.entrySet()) {
                if (e.getValue() == LinkFrequency.EMPTY) continue;
                NBTTagCompound c = e.getValue().write(new NBTTagCompound());
                c.setInteger("Key", e.getKey());
                c.setBoolean("Latched", this.latched.contains(e.getKey()));
                l.appendTag(c);
            }
            tag.setTag("TypewriterKeys", l);
            tag.setBoolean("Caps", this.capsMode);
            tag.setBoolean("InUse", this.inUse);
        }

        @Override
        protected void load(NBTTagCompound tag) {
            this.keys.clear();
            this.latched.clear();
            NBTTagList l = tag.getTagList("TypewriterKeys", 10);
            for (int i = 0; i < l.tagCount(); i++) {
                NBTTagCompound c = l.getCompoundTagAt(i);
                LinkFrequency f = LinkFrequency.read(c);
                if (f == LinkFrequency.EMPTY) continue;
                this.keys.put(c.getInteger("Key"), f);
                if (c.getBoolean("Latched")) this.latched.add(c.getInteger("Key"));
            }
            this.capsMode = tag.getBoolean("Caps");
            this.inUse = tag.getBoolean("InUse");
            this.reapply = true;
        }

        /** a reload never brings back a user (the session is gone) */
        @Override
        public void onLoad() {
            if (!this.world.isRemote) this.inUse = false;
        }
    }

    /** client -> server packets of the typewriter (ids in CreateLegacyPacketManager: 160) */
    public static final class Packets extends SPacketBase {
        public static final Packets INSTANCE = new Packets();
        private static final int INPUT = 0, BIND = 1, STOP = 2;

        @Nullable
        @Override
        public FMLProxyPacket handle(PacketBuffer data, EntityPlayerMP player) {
            int kind = data.readByte();
            BlockPos pos = data.readBlockPos();
            if (kind == INPUT) {
                int n = Math.min(64, data.readUnsignedByte());
                Set<Integer> keys = new TreeSet<>();
                for (int i = 0; i < n; i++) keys.add((int) data.readUnsignedByte());
                player.getServerWorld().addScheduledTask(() -> {
                    TypewriterTE t = at(player, pos, 8);
                    if (t != null) t.input(player, keys);
                });
            } else if (kind == BIND) {
                int key = data.readUnsignedByte() & 255;
                BlockPos target = data.readBlockPos();
                player.getServerWorld().addScheduledTask(() -> {
                    TypewriterTE t = at(player, pos, 16);
                    if (t == null || !player.world.isBlockLoaded(target) || ShipSpace.distSq(player, target) > 16 * 16) return;
                    if (target.equals(pos)) { t.bind(key, null); return; }
                    TileEntity link = player.world.getTileEntity(target);
                    if (link instanceof TileEntityRedstoneLinker) t.bind(key, ((TileEntityRedstoneLinker) link).frequency);
                });
            } else if (kind == STOP) {
                player.getServerWorld().addScheduledTask(() -> {
                    TypewriterTE t = at(player, pos, 64);
                    if (t != null && player.getUniqueID().equals(t.user)) t.stopUsing();
                });
            }
            return null;
        }

        /** trust boundary: a loaded typewriter near this player */
        @Nullable
        private static TypewriterTE at(EntityPlayerMP player, BlockPos pos, double reach) {
            if (player.isSpectator() || !player.world.isBlockLoaded(pos) || ShipSpace.distSq(player, pos) > reach * reach) return null;
            TileEntity te = player.world.getTileEntity(pos);
            return te instanceof TypewriterTE ? (TypewriterTE) te : null;
        }

        public FMLProxyPacket input(BlockPos pos, Set<Integer> keys) {
            PacketBuffer b = this.buf();
            b.writeByte(INPUT);
            b.writeBlockPos(pos);
            b.writeByte(Math.min(64, keys.size()));
            int i = 0;
            for (int k : keys) if (i++ < 64) b.writeByte(k);
            return new FMLProxyPacket(b, CreateLegacyPacketManager.CHANNEL);
        }

        public FMLProxyPacket bind(BlockPos pos, int key, BlockPos target) {
            PacketBuffer b = this.buf();
            b.writeByte(BIND);
            b.writeBlockPos(pos);
            b.writeByte(key);
            b.writeBlockPos(target);
            return new FMLProxyPacket(b, CreateLegacyPacketManager.CHANNEL);
        }

        public FMLProxyPacket stop(BlockPos pos) {
            PacketBuffer b = this.buf();
            b.writeByte(STOP);
            b.writeBlockPos(pos);
            return new FMLProxyPacket(b, CreateLegacyPacketManager.CHANNEL);
        }
    }

    // ================================================================== Directional / Modulating Linked Receiver
    /**
     * Redstone Link receivers that weigh WHERE the transmitter is. Directional: full strength when the transmitter is
     * straight out of its face, nothing behind it (asin of the angle) - point it at a beacon to steer to it.
     * Modulating: full strength within its min range, fading to 0 at its max range - a proximity sensor for docking or
     * landing. Frequency: click its face with an item (top / left half = first slot, other half = second), sneak with
     * an empty hand clears. Modulating: empty-hand click cycles the max range, wrench... see tooltip in lang.
     */
    public static class Receiver extends Block implements ITileEntityProvider {
        public final boolean modulating;
        public static final PropertyDirection FACING = BlockKineticDirectionalBase.FACING;
        private static final AxisAlignedBB[] BOXES = {
                new AxisAlignedBB(0, 10 / 16.0, 0, 1, 1, 1), new AxisAlignedBB(0, 0, 0, 1, 6 / 16.0, 1),
                new AxisAlignedBB(0, 0, 10 / 16.0, 1, 1, 1), new AxisAlignedBB(0, 0, 0, 1, 1, 6 / 16.0),
                new AxisAlignedBB(10 / 16.0, 0, 0, 1, 1, 1), new AxisAlignedBB(0, 0, 0, 6 / 16.0, 1, 1)};

        public Receiver(boolean modulating) {
            super(Material.IRON, MapColor.GOLD);
            this.modulating = modulating;
            this.setHardness(1.5F);
            this.setSoundType(SoundType.METAL);
            this.setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.UP));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING); }

        @Override
        public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, net.minecraft.client.util.ITooltipFlag flag) {
            tooltip.add(net.minecraft.client.resources.I18n.format(this.modulating ? "create.aeronautics.modulating_tip" : "create.aeronautics.directional_tip"));
            tooltip.add(net.minecraft.client.resources.I18n.format("create.aeronautics.receiver_tip"));
        }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(FACING).getIndex(); }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(FACING, EnumFacing.VALUES[(meta & 7) % 6]); }

        @Override
        public IBlockState getStateForPlacement(World w, BlockPos p, EnumFacing side, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(FACING, side);
        }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState withRotation(IBlockState s, Rotation r) { return s.withProperty(FACING, r.rotate(s.getValue(FACING))); }

        @Override
        @SuppressWarnings("deprecation")
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return box(s.getValue(FACING)); }

        /** world direction of the renderer's local +z for a receiver facing f (first slot = the minus half) */
        public static Vec3d slotAxis(EnumFacing f) {
            switch (f) {
                case DOWN: return new Vec3d(0, 0, -1);
                case NORTH: return new Vec3d(0, 1, 0);
                case SOUTH: return new Vec3d(0, -1, 0);
                default: return new Vec3d(0, 0, 1);
            }
        }

        static AxisAlignedBB box(EnumFacing f) {
            switch (f) {
                case DOWN: return BOXES[0];
                case UP: return BOXES[1];
                case NORTH: return BOXES[2];
                case SOUTH: return BOXES[3];
                case WEST: return BOXES[4];
                default: return BOXES[5];
            }
        }

        @Override
        public boolean isOpaqueCube(IBlockState state) { return false; }

        @Override
        public boolean isFullCube(IBlockState state) { return false; }

        @Override
        public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return f == s.getValue(FACING).getOpposite() ? BlockFaceShape.SOLID : BlockFaceShape.UNDEFINED; }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new ReceiverTE(); }

        @Override
        @SuppressWarnings("deprecation")
        public boolean canProvidePower(IBlockState state) { return true; }

        @Override
        @SuppressWarnings("deprecation")
        public int getWeakPower(IBlockState s, IBlockAccess w, BlockPos pos, EnumFacing side) {
            TileEntity te = w.getTileEntity(pos);
            return te instanceof ReceiverTE ? ((ReceiverTE) te).signal : 0;
        }

        @Override
        @SuppressWarnings("deprecation")
        public int getStrongPower(IBlockState s, IBlockAccess w, BlockPos pos, EnumFacing side) {
            return side == s.getValue(FACING) ? this.getWeakPower(s, w, pos, side) : 0;     // into the block it sits on
        }

        @Override
        public boolean canConnectRedstone(IBlockState state, IBlockAccess world, BlockPos pos, @Nullable EnumFacing side) { return true; }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND) return false;
            TileEntity te = world.getTileEntity(pos);
            if (!(te instanceof ReceiverTE)) return false;
            ReceiverTE r = (ReceiverTE) te;
            ItemStack held = player.getHeldItem(hand);
            EnumFacing f = state.getValue(FACING);
            if (!held.isEmpty() && held.getItem() != ItemInit.WRENCH) {
                if (side != f) return false;
                // the face splits in two halves like a Redstone Link's two slots (same halves the renderer draws)
                Vec3d d = slotAxis(f);
                boolean first = (hx - 0.5) * d.x + (hy - 0.5) * d.y + (hz - 0.5) * d.z < 0;
                if (!world.isRemote) r.setSlot(first, held);
                return true;
            }
            if (!held.isEmpty()) return false;
            if (world.isRemote) return true;
            if (player.isSneaking()) {
                if (this.modulating) r.cycleMin(); else r.clear();
            } else if (this.modulating) r.cycleMax();
            if (this.modulating) AeroBlocks.say(player, "create.aeronautics.modulating_status", r.signal, r.minRange, r.maxRange, r.lastValue < 0 ? "-" : Math.round(r.lastValue));
            else AeroBlocks.say(player, "create.aeronautics.directional_status", r.signal, r.lastValue < 0 ? "-" : Math.round(r.lastValue));
            return true;
        }
    }

    public static class ReceiverTE extends LPTileBase implements ITickable {
        public ItemStack slot1 = ItemStack.EMPTY, slot2 = ItemStack.EMPTY;
        public int signal;
        public int minRange = 8, maxRange = 64;
        /** deg off the face (directional) or distance (modulating) of the best transmitter, -1 = none */
        public double lastValue = -1;
        static final int[] MAX = {16, 32, 64, 128, 256}, MIN = {0, 2, 4, 8, 16, 32};

        LinkFrequency frequency() { return LinkFrequency.get(this.slot1, this.slot2); }

        boolean modulating() { return this.getBlockType() instanceof Receiver && ((Receiver) this.getBlockType()).modulating; }

        void setSlot(boolean first, ItemStack held) {
            ItemStack c = held.copy();
            c.setCount(1);
            if (first) this.slot1 = c; else this.slot2 = c;
            this.sync();
        }

        void clear() { this.slot1 = ItemStack.EMPTY; this.slot2 = ItemStack.EMPTY; this.sync(); }

        void cycleMax() {
            int i = 0;
            while (i < MAX.length && MAX[i] <= this.maxRange) i++;
            this.maxRange = MAX[i % MAX.length];
            if (this.minRange > this.maxRange) this.minRange = this.maxRange;
            this.sync();
        }

        void cycleMin() {
            int i = 0;
            while (i < MIN.length && MIN[i] <= this.minRange) i++;
            this.minRange = Math.min(MIN[i % MIN.length], this.maxRange);
            this.sync();
        }

        @Override
        public void update() {
            if (this.world.isRemote || (this.world.getTotalWorldTime() + this.pos.hashCode()) % 2 != 0) return;
            LinkFrequency f = this.frequency();
            int best = 0;
            double bestValue = -1;
            if (f != LinkFrequency.EMPTY) {
                IBlockState s = this.world.getBlockState(this.pos);
                EnumFacing face = s.getBlock() instanceof Receiver ? s.getValue(Receiver.FACING) : EnumFacing.UP;
                Vec3d me = ShipSpace.center(this.world, this.pos);
                Vec3d normal = ShipSpace.center(this.world, this.pos.offset(face)).subtract(me).normalize();   // turns with a ship
                boolean mod = this.modulating();
                double range = Math.sqrt(WorldRedstoneSignals.RANGE);
                int[] out = {0};
                double[] val = {-1};
                WorldRedstoneSignals.get(this.world).forEachSource(f, (p, strength) -> {
                    if (p.equals(this.pos)) return;
                    Vec3d rel = ShipSpace.center(this.world, p).subtract(me);
                    double d = rel.lengthVector();
                    int sig;
                    double v;
                    if (mod) {
                        if (d > this.maxRange) return;
                        double k = this.minRange >= this.maxRange ? 1 : MathHelper.clamp((d - this.maxRange) / (double) (this.minRange - this.maxRange), 0, 1);
                        sig = (int) Math.ceil(k * strength);
                        v = d;
                    } else {
                        if (d > range || d < 1e-6) return;
                        double dot = rel.dotProduct(normal) / d;
                        if (dot < 0) return;
                        double k = MathHelper.clamp(Math.asin(Math.min(1, dot)) / (Math.PI / 2), 0, 1);
                        sig = (int) Math.ceil(k * strength);
                        v = Math.toDegrees(Math.acos(Math.min(1, dot)));
                    }
                    if (sig > out[0] || val[0] < 0) { out[0] = Math.max(out[0], sig); val[0] = v; }
                });
                best = MathHelper.clamp(out[0], 0, 15);
                bestValue = val[0];
            }
            this.lastValue = bestValue;
            if (best != this.signal) {
                this.signal = best;
                this.sync();
                this.world.notifyNeighborsOfStateChange(this.pos, this.getBlockType(), false);
                for (EnumFacing e : EnumFacing.VALUES) this.world.notifyNeighborsOfStateChange(this.pos.offset(e), this.getBlockType(), false);
            }
        }

        @Override
        protected void save(NBTTagCompound tag) {
            if (!this.slot1.isEmpty()) tag.setTag("Slot1", this.slot1.writeToNBT(new NBTTagCompound()));
            if (!this.slot2.isEmpty()) tag.setTag("Slot2", this.slot2.writeToNBT(new NBTTagCompound()));
            tag.setInteger("Signal", this.signal);
            tag.setInteger("MinRange", this.minRange);
            tag.setInteger("MaxRange", this.maxRange);
        }

        @Override
        protected void load(NBTTagCompound tag) {
            this.slot1 = tag.hasKey("Slot1") ? new ItemStack(tag.getCompoundTag("Slot1")) : ItemStack.EMPTY;
            this.slot2 = tag.hasKey("Slot2") ? new ItemStack(tag.getCompoundTag("Slot2")) : ItemStack.EMPTY;
            this.signal = tag.getInteger("Signal");
            this.minRange = tag.hasKey("MinRange") ? tag.getInteger("MinRange") : 8;
            this.maxRange = tag.hasKey("MaxRange") ? tag.getInteger("MaxRange") : 64;
        }
    }
}
