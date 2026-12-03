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
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagLong;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.util.ArrayList;
import java.util.List;

/**
 * Girder Strut / Weathered Girder Strut / Cable Strut: click a face, then another face (up to 16 blocks away); both get
 * a little anchor plate and a girder beam (or a cable) runs between them. Each block of length costs one strut,
 * refunded when an anchor is broken. The strut logic lives in the "struts" library the original depends on, which is
 * not in its repo - this is our own take on the same behaviour, in the style of Create: Bits 'n' Bobs by Industrialists
 * of Create (MIT) (BnbStrutBlock / GirderStrutBlock / CableStrutBlock).
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public final class Struts {
    private Struts() { }

    public static final PropertyDirection FACING = PropertyDirection.create("facing");
    public static final int MAX_LENGTH = 16;

    public enum Kind { GIRDER, WEATHERED, CABLE }

    public static class StrutBlock extends Block implements ITileEntityProvider {
        public final Kind kind;

        public StrutBlock(Kind kind) {
            super(Material.IRON);
            this.kind = kind;
            this.setSoundType(SoundType.METAL);
            this.setHardness(2.0F);
            this.setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.UP));
        }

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

        @Override
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos pos) {
            AxisAlignedBB up = this.kind == Kind.CABLE ? new AxisAlignedBB(5 / 16D, 0, 5 / 16D, 11 / 16D, 4 / 16D, 11 / 16D) : new AxisAlignedBB(3 / 16D, 0, 3 / 16D, 13 / 16D, 6 / 16D, 13 / 16D);
            return Lights.rotate(up, s.getValue(FACING));
        }

        @Override
        public boolean isOpaqueCube(IBlockState state) { return false; }

        @Override
        public boolean isFullCube(IBlockState state) { return false; }

        @Override
        public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return BlockFaceShape.UNDEFINED; }

        /** breaking an anchor takes its beams down: refund them at this end, unlink the far ends */
        @Override
        public void breakBlock(World w, BlockPos pos, IBlockState state) {
            TileEntity t = w.getTileEntity(pos);
            if (t instanceof TE && !w.isRemote) {
                for (BlockPos o : new ArrayList<>(((TE) t).links)) {
                    BlockPos other = pos.add(o);
                    TileEntity ot = w.getTileEntity(other);
                    if (ot instanceof TE) { ((TE) ot).links.remove(BlockPos.ORIGIN.subtract(o)); ((TE) ot).changed(); }
                    int cost = cost(pos, other);
                    if (cost > 0) spawnAsEntity(w, pos, new ItemStack(this, cost));
                }
            }
            super.breakBlock(w, pos, state);
        }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World worldIn, int meta) { return new TE(); }
    }

    /** struts for a beam beyond the two anchor blocks: one per block of length */
    static int cost(BlockPos a, BlockPos b) { return Math.max(0, (int) Math.ceil(Math.sqrt(a.distanceSq(b))) - 1); }

    public static class TE extends TileEntity {
        public final List<BlockPos> links = new ArrayList<>();

        void changed() {
            this.markDirty();
            IBlockState s = this.world.getBlockState(this.pos);
            this.world.notifyBlockUpdate(this.pos, s, s, 3);
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound c) {
            super.writeToNBT(c);
            NBTTagList l = new NBTTagList();
            for (BlockPos p : this.links) l.appendTag(new NBTTagLong(p.toLong()));
            c.setTag("Links", l);
            return c;
        }

        @Override
        public void readFromNBT(NBTTagCompound c) {
            super.readFromNBT(c);
            this.links.clear();
            NBTTagList l = c.getTagList("Links", 4);
            for (int i = 0; i < l.tagCount(); i++) this.links.add(BlockPos.fromLong(((NBTTagLong) l.get(i)).getLong()));
        }

        @Override
        public NBTTagCompound getUpdateTag() { return this.writeToNBT(new NBTTagCompound()); }

        @Nullable
        @Override
        public SPacketUpdateTileEntity getUpdatePacket() { return new SPacketUpdateTileEntity(this.pos, 0, this.getUpdateTag()); }

        @Override
        public void onDataPacket(NetworkManager net, SPacketUpdateTileEntity pkt) { this.readFromNBT(pkt.getNbtCompound()); }

        @Override
        public AxisAlignedBB getRenderBoundingBox() { return new AxisAlignedBB(this.pos).grow(MAX_LENGTH + 1); }

        @Override
        @SideOnly(Side.CLIENT)
        public double getMaxRenderDistanceSquared() { return 128 * 128; }
    }

    /** the anchor point of a strut block: 4/16 out from the surface it hangs on */
    static Vec3d anchor(BlockPos pos, EnumFacing facing) {
        return new Vec3d(pos).addVector(0.5 - facing.getFrontOffsetX() * 0.25, 0.5 - facing.getFrontOffsetY() * 0.25, 0.5 - facing.getFrontOffsetZ() * 0.25);
    }

    /** first click marks a face (kept on the item), the second places both anchors and the beam */
    public static class StrutItem extends ItemBlock {
        public StrutItem(Block b) { super(b); }

        @Override
        public EnumActionResult onItemUse(EntityPlayer p, World w, BlockPos pos, EnumHand hand, EnumFacing side, float x, float y, float z) {
            ItemStack stack = p.getHeldItem(hand);
            BlockPos at = w.getBlockState(pos).getBlock() instanceof StrutBlock ? pos : pos.offset(side);
            NBTTagCompound tag = stack.getTagCompound();
            if (p.isSneaking() && tag != null && tag.hasKey("First")) {
                stack.setTagCompound(null);
                return EnumActionResult.SUCCESS;
            }
            if (tag == null || !tag.hasKey("First")) {
                if (!(w.getBlockState(at).getBlock() instanceof StrutBlock) && !w.getBlockState(at).getBlock().isReplaceable(w, at)) return EnumActionResult.FAIL;
                if (!w.isRemote) {
                    NBTTagCompound t = new NBTTagCompound();
                    t.setLong("First", at.toLong());
                    t.setInteger("Face", w.getBlockState(at).getBlock() instanceof StrutBlock ? w.getBlockState(at).getValue(FACING).getIndex() : side.getIndex());
                    stack.setTagCompound(t);
                    p.sendStatusMessage(new TextComponentTranslation("create.bitsnbobs.strut.first"), true);
                }
                return EnumActionResult.SUCCESS;
            }
            if (w.isRemote) return EnumActionResult.SUCCESS;
            BlockPos first = BlockPos.fromLong(tag.getLong("First"));
            EnumFacing firstFace = EnumFacing.getFront(tag.getInteger("Face"));
            stack.setTagCompound(null);
            EnumFacing secondFace = w.getBlockState(at).getBlock() instanceof StrutBlock ? w.getBlockState(at).getValue(FACING) : side;
            if (first.equals(at) || first.distanceSq(at) > MAX_LENGTH * MAX_LENGTH) { p.sendStatusMessage(new TextComponentTranslation("create.bitsnbobs.strut.too_far"), true); return EnumActionResult.FAIL; }
            int need = cost(first, at) + (w.getBlockState(first).getBlock() == this.block ? 0 : 1) + (w.getBlockState(at).getBlock() == this.block ? 0 : 1);
            if (!p.capabilities.isCreativeMode && stack.getCount() < need) { p.sendStatusMessage(new TextComponentTranslation("create.bitsnbobs.strut.not_enough", need), true); return EnumActionResult.FAIL; }
            if (!this.anchor(w, first, firstFace) || !this.anchor(w, at, secondFace)) return EnumActionResult.FAIL;
            TileEntity a = w.getTileEntity(first), b = w.getTileEntity(at);
            if (!(a instanceof TE) || !(b instanceof TE)) return EnumActionResult.FAIL;
            if (((TE) a).links.contains(at.subtract(first))) return EnumActionResult.FAIL;
            ((TE) a).links.add(at.subtract(first));
            ((TE) b).links.add(first.subtract(at));
            ((TE) a).changed();
            ((TE) b).changed();
            if (!p.capabilities.isCreativeMode) stack.shrink(need);
            w.playSound(null, at, SoundEvents.BLOCK_ANVIL_PLACE, SoundCategory.BLOCKS, 0.3F, 1.4F);
            return EnumActionResult.SUCCESS;
        }

        private boolean anchor(World w, BlockPos pos, EnumFacing face) {
            if (w.getBlockState(pos).getBlock() == this.block) return true;
            if (!w.getBlockState(pos).getBlock().isReplaceable(w, pos)) return false;
            return w.setBlockState(pos, this.block.getDefaultState().withProperty(FACING, face), 3);
        }

        @Override
        public boolean hasEffect(ItemStack stack) { return stack.hasTagCompound() && stack.getTagCompound().hasKey("First"); }
    }

    /** girder beam (6x6 px, girder texture along it) or a sagging-free cable, drawn once per link by the lower anchor */
    @SideOnly(Side.CLIENT)
    public static class Renderer extends TileEntitySpecialRenderer<TE> {
        @Override
        public void render(TE te, double x, double y, double z, float pt, int destroyStage, float alpha) {
            IBlockState s = te.getWorld().getBlockState(te.getPos());
            if (!(s.getBlock() instanceof StrutBlock)) return;
            Kind kind = ((StrutBlock) s.getBlock()).kind;
            String tex = kind == Kind.CABLE ? "create:block/strut_cable" : kind == Kind.WEATHERED ? "create:block/weathered_girder" : "create:block/strut_girder";
            TextureAtlasSprite sp = net.minecraft.client.Minecraft.getMinecraft().getTextureMapBlocks().getAtlasSprite(tex);
            this.bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
            Vec3d origin = new Vec3d(te.getPos());
            for (BlockPos o : te.links) {
                BlockPos other = te.getPos().add(o);
                if (other.toLong() < te.getPos().toLong()) continue;   // one end draws it
                IBlockState os = te.getWorld().getBlockState(other);
                if (!(os.getBlock() instanceof StrutBlock)) continue;
                Vec3d a = anchor(te.getPos(), s.getValue(FACING)).subtract(origin), b = anchor(other, os.getValue(FACING)).subtract(origin);
                int la = te.getWorld().getCombinedLight(te.getPos(), 0), lb = te.getWorld().getCombinedLight(other, 0);
                GlStateManager.pushMatrix();
                GlStateManager.translate(x, y, z);
                if (kind == Kind.CABLE) beam(a, b, 1 / 16D, 1 / 16D, 0, sp, la, lb);
                else {   // an I-beam like the original's girder strut: two 8x2 flanges on a 4 px web
                    beam(a, b, 4 / 16D, 1 / 16D, 5 / 16D, sp, la, lb);
                    beam(a, b, 4 / 16D, 1 / 16D, -5 / 16D, sp, la, lb);
                    beam(a, b, 2 / 16D, 4 / 16D, 0, sp, la, lb);
                }
                GlStateManager.popMatrix();
            }
        }

        /** a box along a-b: half width hw (sideways), half height hh (up), shifted up by off */
        private static void beam(Vec3d a, Vec3d b, double hw, double hh, double off, TextureAtlasSprite sp, int la, int lb) {
            Vec3d d = b.subtract(a);
            double len = d.lengthVector();
            if (len < 1e-3) return;
            Vec3d n = d.normalize();
            Vec3d side = n.crossProduct(Math.abs(n.y) > 0.9 ? new Vec3d(1, 0, 0) : new Vec3d(0, 1, 0)).normalize();
            Vec3d up = side.crossProduct(n).normalize();
            a = a.add(up.scale(off));
            b = b.add(up.scale(off));
            Vec3d s1 = side.scale(hw), s2 = up.scale(hh);
            BufferBuilder buf = Tessellator.getInstance().getBuffer();
            buf.begin(7, DefaultVertexFormats.BLOCK);
            Vec3d[] c = {s1.add(s2), s1.subtract(s2), s1.scale(-1).subtract(s2), s2.subtract(s1)};
            float[] shade = {1F, 0.8F, 0.6F, 0.85F};
            int segs = Math.max(1, (int) Math.ceil(len));
            for (int k = 0; k < segs; k++) {
                double t0 = (double) k / segs, t1 = (double) (k + 1) / segs;
                Vec3d p0 = a.add(d.scale(t0)), p1 = a.add(d.scale(t1));
                double vLen = len / segs;
                for (int f = 0; f < 4; f++) {
                    Vec3d u = c[f], v = c[(f + 1) % 4];
                    float sh = shade[f];
                    double u0 = sp.getMinU(), u1 = sp.getInterpolatedU(6), v0 = sp.getMinV(), v1 = sp.getInterpolatedV(16 * Math.min(1, vLen));
                    put(buf, p0.add(u), u0, v0, sh, la, lb, t0);
                    put(buf, p0.add(v), u1, v0, sh, la, lb, t0);
                    put(buf, p1.add(v), u1, v1, sh, la, lb, t1);
                    put(buf, p1.add(u), u0, v1, sh, la, lb, t1);
                }
            }
            Tessellator.getInstance().draw();
        }

        private static void put(BufferBuilder buf, Vec3d p, double u, double v, float sh, int la, int lb, double t) {
            int block = (int) ((la & 0xFFFF) * (1 - t) + (lb & 0xFFFF) * t), sky = (int) (((la >> 16) & 0xFFFF) * (1 - t) + ((lb >> 16) & 0xFFFF) * t);
            buf.pos(p.x, p.y, p.z).color(sh, sh, sh, 1F).tex(u, v).lightmap(sky, block).endVertex();
        }
    }
}
