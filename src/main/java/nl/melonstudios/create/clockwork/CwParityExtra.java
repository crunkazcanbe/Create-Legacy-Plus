package nl.melonstudios.create.clockwork;

import com.melonstudios.melonlib.misc.BlockStateProperties;
import com.melonstudios.melonlib.network.TrackedByteBuf;
import io.netty.buffer.ByteBuf;
import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraft.world.gen.structure.template.Template;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.registry.GameRegistry;
import nl.melonstudios.create.aeronautics.AeroBlocks;
import nl.melonstudios.create.aeronautics.AeroContent;
import nl.melonstudios.create.block.BlockKineticBase;
import nl.melonstudios.create.entity.EntityPouf;
import nl.melonstudios.create.schematics.ItemSchematic;
import nl.melonstudios.create.schematics.Schematic;
import nl.melonstudios.create.tileentity.TileEntitySplitShaftBase;
import org.valkyrienskies.mod.common.ships.ship_world.PhysicsObject;

import javax.annotation.Nullable;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Method;
import java.util.List;

/**
 * Clockwork parity pass, the last three: Command Seat (SequencedSeatBlock), Plotting Table, Empty Blueprint + Ship
 * Schematic (VDex). Clockwork 0.6, Apache-2.0. Simplifications are named where they happen.
 */
public final class CwParityExtra {
    private CwParityExtra() { }

    public static final PropertyDirection FACING = BlockStateProperties.HORIZONTAL_FACING;

    public static final CommandSeat COMMAND_SEAT = named(new CommandSeat(), "command_seat");
    public static final PlottingTable PLOTTING_TABLE = named(new PlottingTable(), "plotting_table");
    public static final Item EMPTY_BLUEPRINT = new EmptyBlueprint().setRegistryName("create", "empty_blueprint").setUnlocalizedName("create.empty_blueprint").setCreativeTab(CwParity.TAB);
    public static final Item VDEX_BLUEPRINT = new ShipSchematic().setUnlocalizedName("create.vdex_blueprint").setCreativeTab(null);

    private static <T extends Block> T named(T b, String name) {
        b.setRegistryName("create", name);
        b.setUnlocalizedName("create." + name);
        b.setCreativeTab(CwParity.TAB);
        return b;
    }

    static void registerBlocks(RegistryEvent.Register<Block> e) {
        e.getRegistry().registerAll(COMMAND_SEAT, PLOTTING_TABLE);
        GameRegistry.registerTileEntity(SeatTE.class, new net.minecraft.util.ResourceLocation("create", "cw_command_seat"));
    }

    static void registerItems(RegistryEvent.Register<Item> e) {
        e.getRegistry().register(new net.minecraft.item.ItemBlock(COMMAND_SEAT).setRegistryName(COMMAND_SEAT.getRegistryName()));
        e.getRegistry().register(new net.minecraft.item.ItemBlock(PLOTTING_TABLE).setRegistryName(PLOTTING_TABLE.getRegistryName()));
        e.getRegistry().registerAll(EMPTY_BLUEPRINT, VDEX_BLUEPRINT);
    }

    // ================================================================ Command Seat

    /**
     * Clockwork's Command (Sequenced) Seat: sit on it (empty hand); rotation comes in from below and leaves through its four
     * sides only while the rider holds the matching key - forward = the front side, back = the back, left / right = the
     * sides - times that side's multiplier (sneak + empty hand on a side face: 1, 2, -1, -2, 0.5). Clockwork's per-key rule
     * lists (rotate N degrees / move N blocks) are cut down to that multiplier; a Sequenced Gearshift after a side does the
     * counted turns.
     */
    public static class CommandSeat extends BlockKineticBase implements ITileEntityProvider {
        public CommandSeat() {
            super(Material.WOOD, MapColor.WOOD);
            this.setHardness(2.0F);
            this.setSoundType(SoundType.WOOD);
            this.setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING); }

        @Override
        public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(FACING, EnumFacing.getHorizontal(meta & 3)); }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(FACING).getHorizontalIndex(); }

        @Override
        public IBlockState getStateForPlacement(World w, BlockPos pos, EnumFacing side, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(FACING, placer.getHorizontalFacing());
        }

        @Override
        public boolean hasShaftTowards(World w, BlockPos pos, IBlockState s, EnumFacing side) { return side != EnumFacing.UP; }

        @Override
        public EnumFacing.Axis getRotationAxis(IBlockState s) { return EnumFacing.Axis.Y; }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World w, int meta) { return new SeatTE(); }

        @Override
        @SuppressWarnings("deprecation")
        public boolean isOpaqueCube(IBlockState s) { return false; }

        @Override
        @SuppressWarnings("deprecation")
        public boolean isFullCube(IBlockState s) { return false; }

        @Override
        @SuppressWarnings("deprecation")
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return new AxisAlignedBB(0, 0, 0, 1, 0.5, 1); }

        @Override
        public boolean onBlockActivated(World w, BlockPos pos, IBlockState s, EntityPlayer p, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (!p.getHeldItem(hand).isEmpty()) return false;
            TileEntity te = w.getTileEntity(pos);
            if (!(te instanceof SeatTE)) return false;
            if (p.isSneaking()) {
                if (side.getAxis() == EnumFacing.Axis.Y) return false;
                if (!w.isRemote) {
                    int i = ((SeatTE) te).slot(side);
                    SeatTE t = (SeatTE) te;
                    t.mult[i] = SeatTE.CYCLE[(SeatTE.index(t.mult[i]) + 1) % SeatTE.CYCLE.length];
                    t.sync();
                    AeroBlocks.say(p, "create.clockwork.command_seat_side", side.getName2(), t.mult[i]);
                }
                return true;
            }
            if (w.isRemote) return true;
            List<EntityPouf> seats = w.getEntitiesWithinAABB(EntityPouf.class, new AxisAlignedBB(pos));
            seats.removeIf(x -> !x.blockBased);
            EntityPouf seat = seats.isEmpty() ? null : seats.get(0);
            if (seat != null && !seat.getPassengers().isEmpty()) return false;
            if (seat == null) { seat = new EntityPouf(w, pos); w.spawnEntity(seat); }
            p.startRiding(seat);
            return true;
        }

        @Override
        public void breakBlock(World w, BlockPos pos, IBlockState s) {
            for (EntityPouf e : w.getEntitiesWithinAABB(EntityPouf.class, new AxisAlignedBB(pos))) e.setDead();
            super.breakBlock(w, pos, s);
        }
    }

    public static class SeatTE extends TileEntitySplitShaftBase {
        static final float[] CYCLE = {1, 2, -1, -2, 0.5F};
        /** multiplier per key: forward, back, left, right */
        final float[] mult = {1, 1, 1, 1};
        int keys, lastKeys = -1;

        static int index(float m) {
            for (int i = 0; i < CYCLE.length; i++) if (CYCLE[i] == m) return i;
            return 0;
        }

        EnumFacing front() {
            IBlockState s = this.getState();
            return s.getBlock() instanceof CommandSeat ? s.getValue(FACING) : EnumFacing.NORTH;
        }

        /** 0 forward (front side), 1 back, 2 left, 3 right - seen by the rider facing `front` */
        int slot(EnumFacing side) {
            EnumFacing f = this.front();
            return side == f ? 0 : side == f.getOpposite() ? 1 : side == f.rotateYCCW() ? 2 : 3;
        }

        @Override
        public float getRotationSpeedModifier(EnumFacing side) {
            if (side == EnumFacing.DOWN) return 1;
            if (side == EnumFacing.UP) return 0;
            int i = this.slot(side);
            if ((this.keys & (1 << i)) == 0) return 0;
            // like a gearbox: a side turns against the input in the sense its direction gives
            EnumFacing src = this.hasSource() ? this.getSourceFacing() : EnumFacing.DOWN;
            float g = side.getAxisDirection() == src.getAxisDirection() ? -1 : 1;
            return g * this.mult[i];
        }

        @Override
        public void tick() {
            super.tick();
            if (this.world == null || this.world.isRemote) return;
            int k = 0;
            for (EntityPouf e : this.world.getEntitiesWithinAABB(EntityPouf.class, new AxisAlignedBB(this.pos))) {
                for (Entity r : e.getPassengers()) {
                    if (!(r instanceof EntityPlayer)) continue;
                    EntityPlayer p = (EntityPlayer) r;
                    if (p.moveForward > 0.1) k |= 1;
                    if (p.moveForward < -0.1) k |= 2;
                    if (p.moveStrafing > 0.1) k |= 4;
                    if (p.moveStrafing < -0.1) k |= 8;
                }
            }
            this.keys = k;
            if (k != this.lastKeys) {
                this.lastKeys = k;
                this.detachKinetics();
                this.attachKinetics();
                this.sync();
            }
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound t) {
            super.writeToNBT(t);
            for (int i = 0; i < 4; i++) t.setFloat("M" + i, this.mult[i]);
            return t;
        }

        @Override
        public void readFromNBT(NBTTagCompound t) {
            super.readFromNBT(t);
            for (int i = 0; i < 4; i++) this.mult[i] = t.hasKey("M" + i) ? t.getFloat("M" + i) : 1;
        }

        @Override
        public void writePacket(TrackedByteBuf buf) throws java.io.IOException {
            super.writePacket(buf);
            buf.writeByte(this.keys);
            for (float m : this.mult) buf.writeFloat(m);
        }

        @Override
        public void readPacket(ByteBuf buf) throws java.io.IOException {
            super.readPacket(buf);
            this.keys = buf.readByte();
            for (int i = 0; i < 4; i++) this.mult[i] = buf.readFloat();
        }
    }

    // ================================================================ Plotting Table
    /**
     * Clockwork's Plotting Table: the place to plan a thinkable network. Ours lists every Combobulator, Thinkable Relay and
     * Clampotron within 16 blocks with what feeds their inputs, and opens any combobulator's function screen from the
     * list (Clockwork draws the plan as a node graph and saves plan files; that editor is not ported).
     */
    public static class PlottingTable extends Block {
        PlottingTable() {
            super(Material.WOOD, MapColor.WOOD);
            this.setHardness(2.0F);
            this.setSoundType(SoundType.WOOD);
        }

        @Override
        @SuppressWarnings("deprecation")
        public boolean isOpaqueCube(IBlockState s) { return false; }

        @Override
        @SuppressWarnings("deprecation")
        public boolean isFullCube(IBlockState s) { return false; }

        @Override
        @SuppressWarnings("deprecation")
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return new AxisAlignedBB(0, 0, 0, 1, 14 / 16D, 1); }

        @Override
        public boolean onBlockActivated(World w, BlockPos pos, IBlockState s, EntityPlayer p, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (w.isRemote) nl.melonstudios.create.CreateLegacy.proxy.openPlottingTable(pos);
            return true;
        }
    }

    // ================================================================ Blueprints
    /**
     * Clockwork's Empty Blueprint: use it on a ship to save the ship's blocks as a schematic file (schematics/ship_*.nbt)
     * and get a Ship Schematic for it, which the Schematicannon builds (as blocks: assemble them with a Physics Assembler
     * after) or a creative player places like any Create schematic. Clockwork's own VDex file format is not used.
     */
    public static class EmptyBlueprint extends Item {
        static Method getBlockPositions;

        @Override
        @SuppressWarnings("unchecked")
        public EnumActionResult onItemUse(EntityPlayer pl, World w, BlockPos pos, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            PhysicsObject ship = AeroContent.ship(w, pos);
            if (ship == null) { if (!w.isRemote) AeroBlocks.say(pl, "create.clockwork.blueprint_no_ship"); return EnumActionResult.SUCCESS; }
            if (w.isRemote) return EnumActionResult.SUCCESS;
            Iterable<BlockPos> blocks;
            try {
                if (getBlockPositions == null) getBlockPositions = PhysicsObject.class.getMethod("getBlockPositions");
                blocks = (Iterable<BlockPos>) getBlockPositions.invoke(ship);
            } catch (Throwable t) { AeroBlocks.say(pl, "create.clockwork.blueprint_failed"); return EnumActionResult.SUCCESS; }
            int x0 = Integer.MAX_VALUE, y0 = Integer.MAX_VALUE, z0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, y1 = Integer.MIN_VALUE, z1 = Integer.MIN_VALUE, n = 0;
            for (BlockPos b : blocks) {
                x0 = Math.min(x0, b.getX()); y0 = Math.min(y0, b.getY()); z0 = Math.min(z0, b.getZ());
                x1 = Math.max(x1, b.getX()); y1 = Math.max(y1, b.getY()); z1 = Math.max(z1, b.getZ());
                n++;
            }
            if (n == 0 || x1 - x0 > 96 || y1 - y0 > 96 || z1 - z0 > 96) { AeroBlocks.say(pl, "create.clockwork.blueprint_failed"); return EnumActionResult.SUCCESS; }
            BlockPos min = new BlockPos(x0, y0, z0), size = new BlockPos(x1 - x0 + 1, y1 - y0 + 1, z1 - z0 + 1);
            Template t = new Template();
            t.takeBlocksFromWorld(w, min, size, false, Blocks.STRUCTURE_VOID);
            t.setAuthor(pl.getName());
            String file = "ship_" + (ship.getName() == null ? "unnamed" : ship.getName().replaceAll("[^A-Za-z0-9_-]", "_")) + "_" + (System.currentTimeMillis() / 1000) + ".nbt";
            try {
                NBTTagCompound nbt = t.writeToNBT(new NBTTagCompound());
                for (File dir : new File[]{Schematic.SCHEMATICS_DIR, new File(Schematic.UPLOADED_DIR, pl.getName())}) {
                    File f = Schematic.resolve(dir, file);
                    if (f == null) continue;
                    f.getParentFile().mkdirs();
                    try (FileOutputStream out = new FileOutputStream(f)) { CompressedStreamTools.writeCompressed(nbt, out); }
                }
            } catch (Exception ex) {
                AeroBlocks.say(pl, "create.clockwork.blueprint_failed");
                return EnumActionResult.SUCCESS;
            }
            ItemStack made = ItemSchematic.create(VDEX_BLUEPRINT, file, pl.getName(), size);
            pl.getHeldItem(hand).shrink(1);
            if (!pl.inventory.addItemStackToInventory(made)) pl.dropItem(made, false);
            w.playSound(null, pos, SoundEvents.BLOCK_NOTE_CHIME, SoundCategory.PLAYERS, 1, 1);
            AeroBlocks.say(pl, "create.clockwork.blueprint_saved", n, file);
            return EnumActionResult.SUCCESS;
        }
    }

    /** Clockwork's Ship Schematic: a Create schematic of a saved ship (Schematicannon / creative placing as usual) */
    public static class ShipSchematic extends ItemSchematic {
        ShipSchematic() { super("vdex_blueprint"); }
    }
}
