package nl.melonstudios.create.bitsnbobs;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.kinetics.contraption.IWrenchable;
import org.lwjgl.BufferUtils;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.nio.FloatBuffer;

/**
 * Nixie Board (2 small glyphs per block) and Large Nixie Tube (1 big glyph): stand on any face, turned to face the
 * player; rows of them read left to right. A named name tag writes across the row, dye recolours the glow of the whole
 * row (16 colours + the default orange), a Display Link writes to them, a wrench toggles between one and two lines.
 * Based on Create: Bits 'n' Bobs by Industrialists of Create (MIT): GenericNixieDisplayBlock(Entity),
 * NixieBoardBlockNixie, LargeNixieTubeBlockNixie, GenericNixieDisplayTarget.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public final class Nixie {
    private Nixie() { }

    public static final PropertyDirection FACING = PropertyDirection.create("facing");

    public static class NixieBlock extends Block implements ITileEntityProvider, IWrenchable {
        public final boolean large;

        public NixieBlock(boolean large) {
            super(Material.GLASS);
            this.large = large;
            this.setSoundType(SoundType.METAL);
            this.setHardness(0.8F);
            this.setLightLevel(0.4F);
            this.setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.UP));
        }

        /** glyphs per block on one line */
        public int width() { return this.large ? 1 : 2; }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING); }

        @Override
        public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(FACING, EnumFacing.getFront(meta)); }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(FACING).getIndex(); }

        @Override
        public IBlockState getStateForPlacement(World w, BlockPos pos, EnumFacing side, float x, float y, float z, int meta, EntityLivingBase placer) {
            return this.getDefaultState().withProperty(FACING, side);
        }

        /** GenericNixieDisplayBlock#getStateForPlacement: the glyphs face the player, across the surface */
        @Override
        public void onBlockPlacedBy(World w, BlockPos pos, IBlockState state, EntityLivingBase placer, ItemStack stack) {
            TileEntity t = w.getTileEntity(pos);
            if (!(t instanceof TE)) return;
            EnumFacing surface = state.getValue(FACING);
            EnumFacing best = EnumFacing.NORTH;
            double bd = -2;
            net.minecraft.util.math.Vec3d look = placer.getLookVec();
            for (EnumFacing f : EnumFacing.VALUES) {
                if (f.getAxis() == surface.getAxis()) continue;
                double d = -(f.getFrontOffsetX() * look.x + f.getFrontOffsetY() * look.y + f.getFrontOffsetZ() * look.z);
                if (d > bd) { bd = d; best = f; }
            }
            ((TE) t).front = best;
            // join the row next to it: same colour and lines
            for (EnumFacing f : EnumFacing.VALUES) {
                TileEntity o = w.getTileEntity(pos.offset(f));
                if (o instanceof TE && sameRow(w, pos.offset(f), w.getBlockState(pos.offset(f)), state, best)) {
                    ((TE) t).color = ((TE) o).color;
                    ((TE) t).twoLines = ((TE) o).twoLines;
                    break;
                }
            }
            ((TE) t).changed();
        }

        static boolean sameRow(IBlockAccess w, BlockPos p, IBlockState s, IBlockState ref, EnumFacing front) {
            if (s.getBlock() != ref.getBlock() || s.getValue(FACING) != ref.getValue(FACING)) return false;
            TileEntity t = w.getTileEntity(p);
            return t instanceof TE && ((TE) t).front == front;
        }

        @Override
        public boolean onBlockActivated(World w, BlockPos pos, IBlockState state, EntityPlayer p, EnumHand hand, EnumFacing f, float x, float y, float z) {
            ItemStack held = p.getHeldItem(hand);
            EnumDyeColor dye = Lights.dyeOf(held);
            boolean tag = held.getItem() == Items.NAME_TAG && held.hasDisplayName();
            if (dye == null && !tag) return false;
            if (w.isRemote) return true;
            if (dye != null) {
                final int c = dye.getMetadata() + 1;
                walk(w, pos, (te, i) -> { te.color = c; te.changed(); });
            } else writeRow(w, pos, held.getDisplayName());
            return true;
        }

        /** wrench: one line <-> two lines for the whole row (ConfigurableDisplayOptions) */
        @Override
        public boolean onWrenched(World w, BlockPos pos, IBlockState state, EnumFacing side, float x, float y, float z) {
            if (w.isRemote) return true;
            TileEntity t = w.getTileEntity(pos);
            if (!(t instanceof TE)) return false;
            final boolean two = !((TE) t).twoLines;
            walk(w, pos, (te, i) -> { te.twoLines = two; te.changed(); });
            return true;
        }

        @Override
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos pos) {
            AxisAlignedBB up = this.large ? new AxisAlignedBB(2 / 16D, 0, 2 / 16D, 14 / 16D, 1, 14 / 16D) : new AxisAlignedBB(0, 0, 0, 1, 1, 1);
            return Lights.rotate(up, s.getValue(FACING));
        }

        @Override
        public EnumBlockRenderType getRenderType(IBlockState state) { return EnumBlockRenderType.ENTITYBLOCK_ANIMATED; }

        @Override
        public boolean isOpaqueCube(IBlockState state) { return false; }

        @Override
        public boolean isFullCube(IBlockState state) { return false; }

        @Override
        public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return BlockFaceShape.UNDEFINED; }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World worldIn, int meta) { return new TE(); }
    }

    interface Visit { void at(TE te, int index); }

    /** the reading direction of a row: right = up x front */
    static EnumFacing right(EnumFacing up, EnumFacing front) {
        net.minecraft.util.math.Vec3i u = up.getDirectionVec(), f = front.getDirectionVec();
        return EnumFacing.getFacingFromVector(u.getY() * f.getZ() - u.getZ() * f.getY(), u.getZ() * f.getX() - u.getX() * f.getZ(), u.getX() * f.getY() - u.getY() * f.getX());
    }

    /** GenericNixieDisplayTarget#walkNixies: from the row's first block, left to right */
    static void walk(World w, BlockPos pos, Visit v) {
        IBlockState s = w.getBlockState(pos);
        TileEntity t = w.getTileEntity(pos);
        if (!(s.getBlock() instanceof NixieBlock) || !(t instanceof TE)) return;
        EnumFacing front = ((TE) t).front, dir = right(s.getValue(FACING), front);
        BlockPos p = pos;
        for (int i = 0; i < 64 && NixieBlock.sameRow(w, p.offset(dir.getOpposite()), w.getBlockState(p.offset(dir.getOpposite())), s, front); i++) p = p.offset(dir.getOpposite());
        for (int i = 0; i < 64 && NixieBlock.sameRow(w, p, w.getBlockState(p), s, front); i++, p = p.offset(dir)) v.at((TE) w.getTileEntity(p), i);
    }

    /** write a message across the row ("|" starts the second line when the row shows two) */
    public static void writeRow(World w, BlockPos pos, String msg) {
        IBlockState s = w.getBlockState(pos);
        if (!(s.getBlock() instanceof NixieBlock)) return;
        int width = ((NixieBlock) s.getBlock()).width();
        String[] lines = msg.split("\\|", -1);
        walk(w, pos, (te, i) -> {
            te.line1 = cut(lines[0], i * width, width);
            te.line2 = lines.length > 1 ? cut(lines[1], i * width, width) : "";
            te.changed();
        });
    }

    private static String cut(String s, int from, int len) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < len; i++) b.append(from + i < s.length() ? s.charAt(from + i) : ' ');
        return b.toString();
    }

    public static class TE extends TileEntity {
        public EnumFacing front = EnumFacing.NORTH;
        public String line1 = "", line2 = "";
        /** 0 = default orange, 1..16 = dye + 1 */
        public int color;
        public boolean twoLines;

        void changed() {
            this.markDirty();
            IBlockState s = this.world.getBlockState(this.pos);
            this.world.notifyBlockUpdate(this.pos, s, s, 3);
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound c) {
            super.writeToNBT(c);
            c.setInteger("Front", this.front.getIndex());
            c.setString("Line1", this.line1);
            c.setString("Line2", this.line2);
            c.setInteger("Color", this.color);
            c.setBoolean("TwoLines", this.twoLines);
            return c;
        }

        @Override
        public void readFromNBT(NBTTagCompound c) {
            super.readFromNBT(c);
            this.front = EnumFacing.getFront(c.getInteger("Front"));
            this.line1 = c.getString("Line1");
            this.line2 = c.getString("Line2");
            this.color = c.getInteger("Color");
            this.twoLines = c.getBoolean("TwoLines");
        }

        @Override
        public NBTTagCompound getUpdateTag() { return this.writeToNBT(new NBTTagCompound()); }

        @Nullable
        @Override
        public SPacketUpdateTileEntity getUpdatePacket() { return new SPacketUpdateTileEntity(this.pos, 0, this.getUpdateTag()); }

        @Override
        public void onDataPacket(NetworkManager net, SPacketUpdateTileEntity pkt) { this.readFromNBT(pkt.getNbtCompound()); }

        @Override
        public net.minecraft.util.math.AxisAlignedBB getRenderBoundingBox() { return new net.minecraft.util.math.AxisAlignedBB(this.pos).grow(1); }
    }

    /** glow colour: Create's nixie orange, or the dye colour brightened */
    public static int glow(int color) {
        if (color <= 0) return 0xFFC56A;
        float[] c = EnumDyeColor.byMetadata(color - 1).getColorComponentValues();
        int r = (int) (Math.min(1, c[0] * 0.7F + 0.35F) * 255), g = (int) (Math.min(1, c[1] * 0.7F + 0.35F) * 255), b = (int) (Math.min(1, c[2] * 0.7F + 0.35F) * 255);
        return r << 16 | g << 8 | b;
    }

    @SideOnly(Side.CLIENT)
    public static class Renderer extends TileEntitySpecialRenderer<TE> {
        private static final FloatBuffer M = BufferUtils.createFloatBuffer(16);

        @Override
        public void render(TE te, double x, double y, double z, float pt, int destroyStage, float alpha) {
            IBlockState s = te.getWorld().getBlockState(te.getPos());
            if (!(s.getBlock() instanceof NixieBlock)) return;
            NixieBlock b = (NixieBlock) s.getBlock();
            EnumFacing up = s.getValue(FACING), front = te.front;
            if (front.getAxis() == up.getAxis()) front = up.getAxis() == EnumFacing.Axis.Y ? EnumFacing.NORTH : EnumFacing.UP;
            EnumFacing right = right(up, front);
            GlStateManager.pushMatrix();
            GlStateManager.translate(x + 0.5, y + 0.5, z + 0.5);
            // model space: +X = right, +Y = away from the surface, +Z = towards the viewer
            M.clear();
            for (EnumFacing f : new EnumFacing[]{right, up, front}) M.put(f.getFrontOffsetX()).put(f.getFrontOffsetY()).put(f.getFrontOffsetZ()).put(0);
            M.put(0).put(0).put(0).put(1);
            M.flip();
            GlStateManager.multMatrix(M);
            // the tube / board model
            this.bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
            int light = te.getWorld().getCombinedLight(te.getPos(), 0);
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, light & 0xFFFF, light >> 16);
            GlStateManager.pushMatrix();
            GlStateManager.translate(-0.5, -0.5, -0.5);
            IBlockState part = BnbInit.NIXIE_MODELS.getDefaultState().withProperty(NixieModel.LARGE, b.large);
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
            Minecraft.getMinecraft().getBlockRendererDispatcher().getBlockModelRenderer()
                    .renderModelBrightnessColor(Minecraft.getMinecraft().getBlockRendererDispatcher().getModelForState(part), 1F, 1F, 1F, 1F);
            GlStateManager.popMatrix();
            // the glyphs, full bright, flickering a little like Create's nixie tube
            FontRenderer font = Minecraft.getMinecraft().fontRenderer;
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240, 240);
            GlStateManager.disableLighting();
            int col = mix(glow(te.color), 0x000000, te.getWorld().rand.nextFloat() / 8);
            int dark = mix(glow(te.color), 0x000000, 0.55F);
            boolean two = te.twoLines;
            float centreY = b.large ? 1 / 16F : 3 / 16F;
            String[] lines = two ? new String[]{te.line1, te.line2} : new String[]{te.line1};
            int width = b.width();
            for (int l = 0; l < lines.length; l++) {
                for (int i = 0; i < width; i++) {
                    String ch = i < lines[l].length() ? String.valueOf(lines[l].charAt(i)) : " ";
                    if (ch.equals(" ")) continue;
                    float scale = (b.large ? 1 / 14F : 1 / 26F) / (two ? 1.7F : 1F);
                    float cx = width == 1 ? 0 : (i == 0 ? -4 / 16F : 4 / 16F);
                    float cy = centreY + (two ? (l == 0 ? 1 : -1) * (b.large ? 3.5F : 2.5F) / 16F : 0);
                    for (int side = 0; side < 2; side++) {
                        GlStateManager.pushMatrix();
                        GlStateManager.translate(cx, cy, 0);
                        if (side == 1) GlStateManager.rotate(180, 0, 1, 0);
                        GlStateManager.translate(0, 0, 0.01F);
                        GlStateManager.scale(scale, -scale, scale);
                        int w = font.getStringWidth(ch);
                        font.drawString(ch, -w / 2, -4, side == 0 ? col : dark);
                        GlStateManager.translate(0.5F, 0.5F, -0.5F);
                        font.drawString(ch, -w / 2, -4, dark);
                        GlStateManager.popMatrix();
                    }
                }
            }
            GlStateManager.enableLighting();
            GlStateManager.disableBlend();
            GlStateManager.popMatrix();
        }

        private static int mix(int a, int b, float t) {
            int r = (int) MathHelper.clampedLerp((a >> 16) & 255, (b >> 16) & 255, t), g = (int) MathHelper.clampedLerp((a >> 8) & 255, (b >> 8) & 255, t),
                    bl = (int) MathHelper.clampedLerp(a & 255, b & 255, t);
            return r << 16 | g << 8 | bl;
        }
    }

    /** render-only: the board / tube body, used by the renderer */
    public static class NixieModel extends Block {
        public static final net.minecraft.block.properties.PropertyBool LARGE = net.minecraft.block.properties.PropertyBool.create("large");

        public NixieModel() { super(Material.BARRIER); }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, LARGE); }

        @Override
        public int getMetaFromState(IBlockState state) { return state.getValue(LARGE) ? 1 : 0; }

        @Override
        public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(LARGE, meta == 1); }
    }
}
