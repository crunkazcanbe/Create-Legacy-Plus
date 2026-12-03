package nl.melonstudios.create.bitsnbobs;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.IStringSerializable;
import net.minecraft.util.ITickable;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.network.CreateLegacyPacketManager;
import org.lwjgl.input.Mouse;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.util.Locale;

/**
 * Throttle Lever: an analog lever. Hold right-click on it and drag the mouse up / down to set 0-15; the handle swings
 * across 90 degrees. Based on Create: Bits 'n' Bobs by Industrialists of Create (MIT): ThrottleLeverBlock,
 * ThrottleLeverBlockEntity(Renderer) and DragInteractionBehaviour/Screen.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public final class Throttle {
    private Throttle() { }

    public enum Face implements IStringSerializable {
        FLOOR, WALL, CEILING;

        @Override
        public String getName() { return this.name().toLowerCase(Locale.ROOT); }
    }

    public static final PropertyEnum<Face> FACE = PropertyEnum.create("face", Face.class);
    public static final PropertyDirection FACING = PropertyDirection.create("facing", EnumFacing.Plane.HORIZONTAL);

    /** the side the lever sends its signal into (= the block it hangs on) */
    static EnumFacing connected(IBlockState s) {
        switch (s.getValue(FACE)) {
            case CEILING: return EnumFacing.UP;
            case FLOOR: return EnumFacing.DOWN;
            default: return s.getValue(FACING).getOpposite();
        }
    }

    public static class LeverBlock extends Block implements ITileEntityProvider, BnbPackets.IIntValueBlock {
        public LeverBlock() {
            super(Material.CIRCUITS);
            this.setSoundType(SoundType.WOOD);
            this.setHardness(0.5F);
            this.setDefaultState(this.blockState.getBaseState().withProperty(FACE, Face.WALL).withProperty(FACING, EnumFacing.NORTH));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACE, FACING); }

        @Override
        public IBlockState getStateFromMeta(int meta) {
            return this.getDefaultState().withProperty(FACE, Face.values()[Math.min(2, meta >> 2)]).withProperty(FACING, EnumFacing.getHorizontal(meta & 3));
        }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(FACE).ordinal() << 2 | s.getValue(FACING).getHorizontalIndex(); }

        @Override
        public IBlockState getStateForPlacement(World w, BlockPos pos, EnumFacing side, float x, float y, float z, int meta, EntityLivingBase placer) {
            if (side == EnumFacing.UP) return this.getDefaultState().withProperty(FACE, Face.FLOOR).withProperty(FACING, placer.getHorizontalFacing());
            if (side == EnumFacing.DOWN) return this.getDefaultState().withProperty(FACE, Face.CEILING).withProperty(FACING, placer.getHorizontalFacing());
            return this.getDefaultState().withProperty(FACE, Face.WALL).withProperty(FACING, side);
        }

        @Override
        public boolean canPlaceBlockOnSide(World w, BlockPos pos, EnumFacing side) {
            BlockPos on = pos.offset(side.getOpposite());
            return w.getBlockState(on).getBlockFaceShape(w, on, side) == BlockFaceShape.SOLID;
        }

        @Override
        public void neighborChanged(IBlockState state, World w, BlockPos pos, Block block, BlockPos from) {
            EnumFacing c = connected(state);
            BlockPos on = pos.offset(c);
            if (w.getBlockState(on).getBlockFaceShape(w, on, c.getOpposite()) != BlockFaceShape.SOLID) {
                this.dropBlockAsItem(w, pos, state, 0);
                w.setBlockToAir(pos);
            }
        }

        @Override
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos pos) {
            switch (s.getValue(FACE)) {
                case FLOOR: return s.getValue(FACING).getAxis() == EnumFacing.Axis.Z ? new AxisAlignedBB(3 / 16D, 0, 1 / 16D, 13 / 16D, 10 / 16D, 15 / 16D) : new AxisAlignedBB(1 / 16D, 0, 3 / 16D, 15 / 16D, 10 / 16D, 13 / 16D);
                case CEILING: return s.getValue(FACING).getAxis() == EnumFacing.Axis.Z ? new AxisAlignedBB(3 / 16D, 6 / 16D, 1 / 16D, 13 / 16D, 1, 15 / 16D) : new AxisAlignedBB(1 / 16D, 6 / 16D, 3 / 16D, 15 / 16D, 1, 13 / 16D);
                default:
                    switch (s.getValue(FACING)) {
                        case NORTH: return new AxisAlignedBB(3 / 16D, 1 / 16D, 6 / 16D, 13 / 16D, 15 / 16D, 1);
                        case SOUTH: return new AxisAlignedBB(3 / 16D, 1 / 16D, 0, 13 / 16D, 15 / 16D, 10 / 16D);
                        case WEST: return new AxisAlignedBB(6 / 16D, 1 / 16D, 3 / 16D, 1, 15 / 16D, 13 / 16D);
                        default: return new AxisAlignedBB(0, 1 / 16D, 3 / 16D, 10 / 16D, 15 / 16D, 13 / 16D);
                    }
            }
        }

        @Nullable
        @Override
        public AxisAlignedBB getCollisionBoundingBox(IBlockState s, IBlockAccess w, BlockPos pos) { return NULL_AABB; }

        @Override
        public boolean isOpaqueCube(IBlockState state) { return false; }

        @Override
        public boolean isFullCube(IBlockState state) { return false; }

        @Override
        public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return BlockFaceShape.UNDEFINED; }

        @Override
        public boolean canProvidePower(IBlockState state) { return true; }

        static int power(IBlockAccess w, BlockPos pos) {
            TileEntity t = w.getTileEntity(pos);
            return t instanceof TE ? ((TE) t).power : 0;
        }

        @Override
        public int getWeakPower(IBlockState s, IBlockAccess w, BlockPos pos, EnumFacing side) { return power(w, pos); }

        @Override
        public int getStrongPower(IBlockState s, IBlockAccess w, BlockPos pos, EnumFacing side) { return connected(s) == side.getOpposite() ? power(w, pos) : 0; }

        @Override
        public boolean onBlockActivated(World w, BlockPos pos, IBlockState state, EntityPlayer p, EnumHand hand, EnumFacing f, float x, float y, float z) {
            if (hand != EnumHand.MAIN_HAND) return true;
            if (w.isRemote) openDrag(pos, power(w, pos));
            return true;
        }

        @SideOnly(Side.CLIENT)
        private static void openDrag(BlockPos pos, int value) { Minecraft.getMinecraft().displayGuiScreen(new DragScreen(pos, value, 0, 15)); }

        @Override
        public void setValue(World w, BlockPos pos, int value) {
            TileEntity t = w.getTileEntity(pos);
            if (!(t instanceof TE)) return;
            int v = Math.max(0, Math.min(15, value));
            if (((TE) t).power == v) return;
            ((TE) t).power = v;
            t.markDirty();
            IBlockState s = w.getBlockState(pos);
            w.notifyBlockUpdate(pos, s, s, 3);
            w.notifyNeighborsOfStateChange(pos, this, false);
            w.notifyNeighborsOfStateChange(pos.offset(connected(s)), this, false);
            w.playSound(null, pos, SoundEvents.BLOCK_LEVER_CLICK, SoundCategory.BLOCKS, 0.3F, 0.5F + v / 30F);
        }

        @Override
        public void breakBlock(World w, BlockPos pos, IBlockState state) {
            super.breakBlock(w, pos, state);
            w.notifyNeighborsOfStateChange(pos.offset(connected(state)), this, false);
        }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World worldIn, int meta) { return new TE(); }
    }

    public static class TE extends TileEntity implements ITickable {
        public int power;
        float shown, prevShown;   // client: animated handle position (0..15)

        @Override
        public void update() {
            this.prevShown = this.shown;
            this.shown += (this.power - this.shown) * 0.4F;
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound c) {
            super.writeToNBT(c);
            c.setInteger("Power", this.power);
            return c;
        }

        @Override
        public void readFromNBT(NBTTagCompound c) {
            super.readFromNBT(c);
            this.power = c.getInteger("Power");
        }

        @Override
        public NBTTagCompound getUpdateTag() { return this.writeToNBT(new NBTTagCompound()); }

        @Nullable
        @Override
        public SPacketUpdateTileEntity getUpdatePacket() { return new SPacketUpdateTileEntity(this.pos, 0, this.getUpdateTag()); }

        @Override
        public void onDataPacket(NetworkManager net, SPacketUpdateTileEntity pkt) { this.readFromNBT(pkt.getNbtCompound()); }
    }

    /** DragInteractionScreen: invisible; mouse up/down while right is held moves the value, letting go commits it */
    @SideOnly(Side.CLIENT)
    public static class DragScreen extends GuiScreen {
        private final BlockPos pos;
        private final int initial, min, max;
        private double accumulated;
        private int lastY = -1, sent;

        public DragScreen(BlockPos pos, int initial, int min, int max) {
            this.pos = pos;
            this.initial = this.sent = initial;
            this.min = min;
            this.max = max;
        }

        @Override
        public boolean doesGuiPauseGame() { return false; }

        @Override
        public void drawScreen(int mouseX, int mouseY, float pt) {
            int y = Mouse.getY();
            double zone = this.mc.displayHeight / 3.0;
            if (this.lastY >= 0) this.accumulated = Math.max(this.min - this.initial, Math.min(this.max - this.initial, this.accumulated + (y - this.lastY) * (this.max - this.min) / zone));
            this.lastY = y;
            int value = Math.max(this.min, Math.min(this.max, this.initial + (int) Math.round(this.accumulated)));
            if (value != this.sent) {
                this.sent = value;
                CreateLegacyPacketManager.sendToServer(BnbPackets.INT_VALUE.create(this.pos, value));
            }
            String s = String.valueOf(value);
            this.fontRenderer.drawStringWithShadow(s, this.width / 2F - this.fontRenderer.getStringWidth(s) / 2F, this.height / 2F + 12, 0xF8C060);
            if (!Mouse.isButtonDown(1) || this.mc.player == null || nl.melonstudios.create.util.ShipSpace.distSq(this.mc.player, this.pos) > 36) this.mc.displayGuiScreen(null);
        }
    }

    @SideOnly(Side.CLIENT)
    public static class Renderer extends TileEntitySpecialRenderer<TE> {
        @Override
        public void render(TE te, double x, double y, double z, float pt, int destroyStage, float alpha) {
            IBlockState s = te.getWorld().getBlockState(te.getPos());
            if (!(s.getBlock() instanceof LeverBlock)) return;
            float power = te.prevShown + (te.shown - te.prevShown) * pt;
            // same rotation as the blockstate (model turned about X first, then about Y), then the handle's own swing
            float rX = s.getValue(FACE) == Face.FLOOR ? 0 : s.getValue(FACE) == Face.WALL ? 90 : 180;
            float rY = (s.getValue(FACING).getHorizontalAngle() + 180) % 360;
            GlStateManager.pushMatrix();
            GlStateManager.translate(x + 0.5, y + 0.5, z + 0.5);
            GlStateManager.rotate(-rY, 0, 1, 0);
            GlStateManager.rotate(-rX, 1, 0, 0);
            GlStateManager.translate(0, -6 / 16F, 0);
            GlStateManager.rotate(-45 + power / 15F * 90, 1, 0, 0);
            GlStateManager.translate(0, 6 / 16F, 0);
            GlStateManager.translate(-0.5, -0.5, -0.5);
            this.bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
            int light = te.getWorld().getCombinedLight(te.getPos(), 0);
            net.minecraft.client.renderer.OpenGlHelper.setLightmapTextureCoords(net.minecraft.client.renderer.OpenGlHelper.lightmapTexUnit, light & 0xFFFF, light >> 16);
            IBlockState h = BnbRender.of(BnbRender.Part.THROTTLE_HANDLE);
            Minecraft.getMinecraft().getBlockRendererDispatcher().getBlockModelRenderer()
                    .renderModelBrightnessColor(Minecraft.getMinecraft().getBlockRendererDispatcher().getModelForState(h), 1F, 1F, 1F, 1F);
            GlStateManager.popMatrix();
        }
    }
}
