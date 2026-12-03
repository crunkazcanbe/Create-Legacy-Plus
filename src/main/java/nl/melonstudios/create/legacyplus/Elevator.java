package nl.melonstudios.create.legacyplus;

import com.melonstudios.melonlib.network.TrackedByteBuf;
import io.netty.buffer.ByteBuf;
import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.BlockDirectional;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.Mirror;
import net.minecraft.util.Rotation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import nl.melonstudios.create.block.actor.BlockRopePulley;
import nl.melonstudios.create.block.redstone.BlockRedstoneContact;
import nl.melonstudios.create.entity.EntityContraptionPulley;
import nl.melonstudios.create.init.SoundInit;
import nl.melonstudios.create.kinetics.contraption.Contraption;
import nl.melonstudios.create.kinetics.contraption.ContraptionAssembly;
import nl.melonstudios.create.kinetics.contraption.ContraptionResult;
import nl.melonstudios.create.tileentity.actor.TileEntityRopePulley;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Create's elevator (content/contraptions/elevator, MIT): Elevator Pulley + Elevator Contacts.
 * <ul>
 * <li>Right-click the turning Elevator Pulley to assemble the cabin hanging under it (it needs a Redstone Contact
 * on its side), again to set it down. It never drops a rope or disassembles by itself.</li>
 * <li>Elevator Contacts stacked in the column the cabin's contact passes are the floors. A redstone pulse on a contact
 * (or a Contraption Controls click in the cabin) calls the cabin there; it speeds up and slows down like Create's
 * and the floor's contact gives a redstone signal while the cabin waits at it.</li>
 * </ul>
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public final class Elevator {
    private Elevator() { }

    /** column (dimension + x + z of the floor contacts) -> pulley serving it */
    private static final Map<String, BlockPos> COLUMNS = new HashMap<>();

    static String key(World w, int x, int z) { return w.provider.getDimension() + ":" + x + ":" + z; }

    @Nullable
    public static PulleyTE pulleyFor(World w, BlockPos contact) {
        BlockPos p = COLUMNS.get(key(w, contact.getX(), contact.getZ()));
        if (p == null || !w.isBlockLoaded(p)) return null;
        TileEntity te = w.getTileEntity(p);
        return te instanceof PulleyTE && ((PulleyTE) te).running ? (PulleyTE) te : null;
    }

    // ------------------------------------------------------------------ pulley
    public static class PulleyBlock extends BlockRopePulley {
        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new PulleyTE(); }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND || !player.getHeldItemMainhand().isEmpty()) return false;
            if (world.isRemote) return true;
            TileEntity te = world.getTileEntity(pos);
            if (te instanceof PulleyTE) ((PulleyTE) te).clicked(player);
            return true;
        }
    }

    public static class PulleyTE extends TileEntityRopePulley {
        /** cabin contact: local position in the contraption (relative to the load's start) and the way it faces */
        public BlockPos contactLocal = BlockPos.ORIGIN;
        public EnumFacing contactFacing = EnumFacing.NORTH;
        public int targetY = Integer.MIN_VALUE;           // world Y of the floor contact the cabin heads for
        public float clientTarget;
        private float prevSpeed;
        private boolean arrived = true;
        private int lastPoweredY = Integer.MIN_VALUE;
        private int missing;

        public int columnX() { return this.load() == null ? 0 : this.load().start.getX() + this.contactLocal.getX() + this.contactFacing.getFrontOffsetX(); }
        public int columnZ() { return this.load() == null ? 0 : this.load().start.getZ() + this.contactLocal.getZ() + this.contactFacing.getFrontOffsetZ(); }

        /** world Y of the cabin's contact at rope length o */
        private float contactY(EntityContraptionPulley e, float o) { return (float) (e.start.getY() - e.drop(o) + this.contactLocal.getY()); }

        /** rope length that puts the cabin's contact at world Y */
        private float offsetFor(EntityContraptionPulley e, int y) { return e.startOffset + e.start.getY() + this.contactLocal.getY() - y; }

        /** the floors: Elevator Contacts in the column facing the cabin, top to bottom */
        public List<BlockPos> floors() {
            List<BlockPos> out = new ArrayList<>();
            if (this.load() == null) return out;
            int x = this.columnX(), z = this.columnZ();
            for (int y = this.pos.getY() - 1; y >= Math.max(0, this.pos.getY() - MAX_ROPE - 2); y--) {
                BlockPos p = new BlockPos(x, y, z);
                IBlockState s = this.world.getBlockState(p);
                if (s.getBlock() instanceof ContactBlock && s.getValue(BlockDirectional.FACING) == this.contactFacing.getOpposite()) out.add(p);
            }
            return out;
        }

        public void call(int y) {
            if (!this.running || this.load() == null) return;
            if (this.targetY != y) this.unpowerLast();
            this.targetY = y;
            this.arrived = false;
            this.sync();
        }

        void clicked(EntityPlayer player) {
            if (this.running) { this.disassemble(); return; }
            if (this.getSpeed() == 0) { player.sendStatusMessage(new TextComponentString(TextFormatting.RED + "The pulley needs to turn to assemble"), true); return; }
            String err = this.assemble();
            if (err != null) player.sendStatusMessage(new TextComponentString(TextFormatting.RED + err), true);
        }

        @Nullable
        private String assemble() {
            int i = 1;
            while (i <= MAX_ROPE) {
                BlockPos p = this.pos.down(i);
                IBlockState s = this.world.getBlockState(p);
                if (!s.getBlock().isAir(s, this.world, p) && !s.getBlock().isReplaceable(this.world, p)) break;
                i++;
            }
            if (i > MAX_ROPE) return "Nothing to lift under the pulley";
            BlockPos anchor = this.pos.down(i);
            EntityContraptionPulley e = new EntityContraptionPulley(this.world);
            ContraptionResult r = Contraption.assemble(e, anchor, this.pos::equals, ContraptionAssembly.NO_CHECKER);
            if (r.hasFailed()) return "Cannot assemble: " + r.getError().error;
            Contraption c = r.getContraption();
            BlockPos local = null;
            EnumFacing face = null;
            for (Map.Entry<BlockPos, IBlockState> b : c.blocks.entrySet()) {
                Block blk = b.getValue().getBlock();
                if (blk instanceof BlockRedstoneContact && b.getValue().getValue(BlockRedstoneContact.FACING).getAxis().isHorizontal()) {
                    local = b.getKey();
                    face = b.getValue().getValue(BlockRedstoneContact.FACING);
                    break;
                }
            }
            e.init(c, this.pos, anchor, i - 1);
            this.world.spawnEntity(e);
            this.load = e;
            this.offset = this.prevOffset = i - 1;
            this.running = true;
            if (local == null) { this.disassemble(); return "The cabin needs a sideways Redstone Contact"; }
            this.contactLocal = local;
            this.contactFacing = face;
            this.targetY = Math.round(this.contactY(e, this.offset));
            this.arrived = true;
            this.prevSpeed = 0;
            COLUMNS.put(key(this.world, this.columnX(), this.columnZ()), this.pos);
            this.world.playSound(null, this.pos, SoundInit.contraption_assemble, SoundCategory.BLOCKS, 1.0F, 1.0F);
            this.sync();
            return null;
        }

        private void disassemble() {
            EntityContraptionPulley e = this.load();
            this.unpowerLast();
            if (e != null) {
                COLUMNS.remove(key(this.world, this.columnX(), this.columnZ()));
                if (e.contraption != null) {
                    int k = Math.round(this.offset);
                    if (!e.fits(-(k - e.startOffset))) k = (int) Math.floor(this.offset);
                    if (!e.fits(-(k - e.startOffset))) k = (int) Math.ceil(this.offset);
                    e.placeBlocks(-(k - e.startOffset));
                }
                e.setDead();
                this.world.playSound(null, this.pos, SoundInit.contraption_disassemble, SoundCategory.BLOCKS, 1.0F, 1.0F);
            }
            this.load = null;
            this.running = false;
            this.offset = this.prevOffset = 0;
            this.sync();
        }

        private void unpowerLast() {
            if (this.lastPoweredY == Integer.MIN_VALUE || this.load() == null) return;
            BlockPos p = new BlockPos(this.columnX(), this.lastPoweredY, this.columnZ());
            IBlockState s = this.world.getBlockState(p);
            if (s.getBlock() instanceof ContactBlock && s.getValue(ContactBlock.POWERING)) this.world.setBlockState(p, s.withProperty(ContactBlock.POWERING, false), 3);
            this.lastPoweredY = Integer.MIN_VALUE;
        }

        @Override
        protected void pulleyTick() {
            this.prevOffset = this.offset;
            if (!this.running) return;
            EntityContraptionPulley e = this.load();
            if (this.world.isRemote) {                             // ease towards the server's rope length
                float d = this.clientTarget - this.offset;
                this.offset += Math.abs(d) < 0.01F ? d : d * 0.5F;
                this.carry();
                return;
            }
            if (e == null || e.contraption == null) {             // cabin entity not (re)bound yet after a reload
                if (++this.missing > 200) { this.running = false; this.missing = 0; this.sync(); }
                return;
            }
            this.missing = 0;
            if (this.world.getTotalWorldTime() % 20 == 0) COLUMNS.put(key(this.world, this.columnX(), this.columnZ()), this.pos);
            float target = this.targetY == Integer.MIN_VALUE ? this.offset : this.offsetFor(e, this.targetY);
            target = MathHelper.clamp(target, 0, MAX_ROPE);
            float diff = target - this.offset;
            // Create's ElevatorPulleyBlockEntity.getMovementSpeed: rpm limit, acceleration, braking distance
            float limit = Math.abs(MathHelper.clamp(this.getSpeed() * 2 / 512F, -1.99F, 1.99F));
            float acc = limit * (0.0175F - 0.0075F) + 0.0075F;
            float brake = (float) Math.sqrt(2 * Math.abs(diff) * acc);
            float v = MathHelper.clamp(diff, -limit, limit);
            v = MathHelper.clamp(v, this.prevSpeed - acc, this.prevSpeed + acc);
            v = MathHelper.clamp(v, -brake, brake);
            if (v != 0 && !e.fits(-e.drop(this.offset + v))) v = 0;   // blocked: wait
            this.prevSpeed = v;
            boolean wasArrived = this.arrived;
            this.arrived = Math.abs(diff) < 0.5F;
            if (this.arrived) {
                this.offset += Math.abs(diff) > 1F / 128 ? diff * 0.25F : diff;
                this.prevSpeed = 0;
                if (!wasArrived) this.arrive();
            } else this.offset += v;
            this.carry();
            if (++this.syncTimer % 2 == 0 && (v != 0 || !this.arrived || this.prevOffset != this.offset)) this.sync();
        }

        private void arrive() {
            this.world.playSound(null, this.pos.down(Math.round(this.offset)), SoundInit.contraption_disassemble, SoundCategory.BLOCKS, 0.75F, 0.8F);
            if (this.targetY == Integer.MIN_VALUE) return;
            BlockPos p = new BlockPos(this.columnX(), this.targetY, this.columnZ());
            IBlockState s = this.world.getBlockState(p);
            if (s.getBlock() instanceof ContactBlock) {
                this.world.setBlockState(p, s.withProperty(ContactBlock.POWERING, true), 3);
                TileEntity te = this.world.getTileEntity(p);
                if (te instanceof ContactTE) { ((ContactTE) te).calling = false; ((ContactTE) te).sync(); }
                this.lastPoweredY = this.targetY;
            }
            this.sync();
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound c) {
            super.writeToNBT(c);
            c.setLong("ContactLocal", this.contactLocal.toLong());
            c.setByte("ContactFacing", (byte) this.contactFacing.getIndex());
            c.setInteger("TargetY", this.targetY);
            c.setInteger("LastPowered", this.lastPoweredY);
            return c;
        }

        @Override
        public void readFromNBT(NBTTagCompound c) {
            super.readFromNBT(c);
            this.contactLocal = BlockPos.fromLong(c.getLong("ContactLocal"));
            this.contactFacing = EnumFacing.getFront(c.getByte("ContactFacing"));
            this.targetY = c.hasKey("TargetY") ? c.getInteger("TargetY") : Integer.MIN_VALUE;
            this.lastPoweredY = c.hasKey("LastPowered") ? c.getInteger("LastPowered") : Integer.MIN_VALUE;
            this.clientTarget = this.offset;
        }

        @Override
        public void writePacket(TrackedByteBuf buf) throws IOException {
            super.writePacket(buf);
            buf.writeInt(this.targetY);
        }

        @Override
        public void readPacket(ByteBuf buf) throws IOException {
            float before = this.offset;
            super.readPacket(buf);
            this.targetY = buf.readInt();
            this.clientTarget = this.offset;     // the server's rope length; the client eases towards it
            if (this.running && Math.abs(before - this.offset) < 4) this.offset = before;
        }
    }

    // ------------------------------------------------------------------ contact
    /** Create's ElevatorContactBlock: a floor marker; powered = call the cabin, POWERING = the cabin is here */
    public static class ContactBlock extends Block implements ITileEntityProvider {
        public static final PropertyBool POWERING = PropertyBool.create("powering");
        public static final PropertyBool CALLING = PropertyBool.create("calling");

        public ContactBlock() {
            super(Material.ROCK, MapColor.GRAY);
            this.setHardness(2.0F);
            this.setSoundType(SoundType.STONE);
            this.setDefaultState(this.blockState.getBaseState().withProperty(BlockDirectional.FACING, EnumFacing.NORTH)
                    .withProperty(POWERING, false).withProperty(CALLING, false));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, BlockDirectional.FACING, POWERING, CALLING); }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(BlockDirectional.FACING).getIndex() | (s.getValue(POWERING) ? 8 : 0); }

        @Override
        public IBlockState getStateFromMeta(int meta) {
            return this.getDefaultState().withProperty(BlockDirectional.FACING, EnumFacing.getFront(meta & 7)).withProperty(POWERING, (meta & 8) != 0);
        }

        @Override
        public IBlockState getActualState(IBlockState state, IBlockAccess world, BlockPos pos) {
            TileEntity te = world.getTileEntity(pos);
            return state.withProperty(CALLING, te instanceof ContactTE && ((ContactTE) te).calling);
        }

        /** like the Redstone Contact: faces away from the player (into the shaft) */
        @Override
        public IBlockState getStateForPlacement(World w, BlockPos pos, EnumFacing side, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            EnumFacing f = placer.isSneaking() ? side.getOpposite() : placer.getHorizontalFacing();
            return this.getDefaultState().withProperty(BlockDirectional.FACING, f);
        }

        @Override
        public IBlockState withRotation(IBlockState s, Rotation rot) { return s.withProperty(BlockDirectional.FACING, rot.rotate(s.getValue(BlockDirectional.FACING))); }

        @Override
        public IBlockState withMirror(IBlockState s, Mirror m) { return s.withProperty(BlockDirectional.FACING, m.mirror(s.getValue(BlockDirectional.FACING))); }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new ContactTE(); }

        @Override
        public void neighborChanged(IBlockState state, World world, BlockPos pos, Block block, BlockPos from) {
            if (world.isRemote) return;
            TileEntity te = world.getTileEntity(pos);
            if (!(te instanceof ContactTE)) return;
            ContactTE c = (ContactTE) te;
            boolean powered = world.isBlockPowered(pos) && !state.getValue(POWERING);
            if (powered && !c.wasPowered) callHere(world, pos);
            c.wasPowered = powered;
        }

        public static void callHere(World world, BlockPos pos) {
            PulleyTE p = pulleyFor(world, pos);
            TileEntity te = world.getTileEntity(pos);
            if (p == null || !(te instanceof ContactTE)) return;
            if (p.targetY == pos.getY() && world.getBlockState(pos).getValue(POWERING)) return;
            ((ContactTE) te).calling = true;
            ((ContactTE) te).sync();
            p.call(pos.getY());
            world.playSound(null, pos, SoundEvents.BLOCK_STONE_BUTTON_CLICK_ON, SoundCategory.BLOCKS, 0.3F, 0.8F);
        }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND || !player.getHeldItemMainhand().isEmpty()) return false;
            TileEntity te = world.getTileEntity(pos);
            if (world.isRemote && te instanceof ContactTE) LPClient.openContactScreen((ContactTE) te);
            return true;
        }

        @Override public boolean canProvidePower(IBlockState state) { return true; }

        @Override
        public int getWeakPower(IBlockState s, IBlockAccess w, BlockPos p, EnumFacing side) { return s.getValue(POWERING) ? 15 : 0; }

        @Override
        public boolean canConnectRedstone(IBlockState state, IBlockAccess world, BlockPos pos, @Nullable EnumFacing side) { return true; }
    }

    /** floor names shown on the cabin's Contraption Controls (Create's shortName / longName) */
    public static class ContactTE extends LPTileBase implements LPConfig.Configurable {
        public String shortName = "", longName = "";
        public boolean calling, wasPowered;

        public String shortLabel() { return this.shortName.isEmpty() ? String.valueOf(this.pos.getY()) : this.shortName; }

        @Override protected void save(NBTTagCompound t) {
            t.setString("Short", this.shortName); t.setString("Long", this.longName);
            t.setBoolean("Calling", this.calling); t.setBoolean("WasPowered", this.wasPowered);
        }

        @Override protected void load(NBTTagCompound t) {
            this.shortName = t.getString("Short"); this.longName = t.getString("Long");
            boolean was = this.calling;
            this.calling = t.getBoolean("Calling"); this.wasPowered = t.getBoolean("WasPowered");
            if (this.world != null && this.world.isRemote && was != this.calling) this.world.markBlockRangeForRenderUpdate(this.pos, this.pos);
        }

        @Override
        public void applyConfig(EntityPlayer player, NBTTagCompound tag) {
            this.shortName = LPConfig.clip(tag.getString("Short"), 4);
            this.longName = LPConfig.clip(tag.getString("Long"), 30);
            this.sync();
        }
    }
}
