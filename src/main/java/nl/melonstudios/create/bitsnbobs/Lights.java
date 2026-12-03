package nl.melonstudios.create.bitsnbobs;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.kinetics.contraption.IWrenchable;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.util.Random;

/**
 * Lightbulb, Brass Lamp and Headlamp: analog lights (light level = redstone signal, turning off waits 4 ticks), an
 * empty-hand right-click forces them on; the lightbulb's cage toggles with a wrench; headlamps can be put up to 9 to a
 * block face and dyed one by one. Based on Create: Bits 'n' Bobs by Industrialists of Create (MIT): LightBlock,
 * LightbulbBlock, HeadlampBlock(Entity/Item).
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public final class Lights {
    private Lights() { }

    public static final PropertyDirection FACING = PropertyDirection.create("facing");
    public static final PropertyBool ON = PropertyBool.create("on");
    public static final PropertyBool CAGE = PropertyBool.create("cage");

    /** power + forced-on live in the tile entity (1.12 has 16 metas; facing x cage take them) */
    public static class TE extends TileEntity {
        public int power;
        public boolean forced;
        /** headlamps: 9 slots, 0 = none, 1 = undyed, 2+dye */
        public byte[] lamps = new byte[9];

        public boolean lit() { return this.forced || this.power > 0; }

        public boolean onModel() { return this.power > 6 || this.forced; }

        public int light() { return this.forced ? 15 : this.power; }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound c) {
            super.writeToNBT(c);
            c.setInteger("Power", this.power);
            c.setBoolean("ForcedOn", this.forced);
            c.setByteArray("headlampPlacements", this.lamps);
            return c;
        }

        @Override
        public void readFromNBT(NBTTagCompound c) {
            super.readFromNBT(c);
            this.power = c.getInteger("Power");
            this.forced = c.getBoolean("ForcedOn");
            byte[] l = c.getByteArray("headlampPlacements");
            this.lamps = new byte[9];
            System.arraycopy(l, 0, this.lamps, 0, Math.min(9, l.length));
        }

        @Override
        public NBTTagCompound getUpdateTag() { return this.writeToNBT(new NBTTagCompound()); }

        @Nullable
        @Override
        public SPacketUpdateTileEntity getUpdatePacket() { return new SPacketUpdateTileEntity(this.pos, 0, this.getUpdateTag()); }

        @Override
        public void onDataPacket(NetworkManager net, SPacketUpdateTileEntity pkt) {
            this.readFromNBT(pkt.getNbtCompound());
            this.world.checkLight(this.pos);
            this.world.markBlockRangeForRenderUpdate(this.pos, this.pos);
        }

        @Override
        public boolean shouldRefresh(World w, BlockPos p, IBlockState o, IBlockState n) { return o.getBlock() != n.getBlock(); }

        void changed() {
            this.markDirty();
            IBlockState s = this.world.getBlockState(this.pos);
            this.world.notifyBlockUpdate(this.pos, s, s, 3);
            this.world.checkLight(this.pos);
        }
    }

    /** LightBlock */
    public static class LightBlock extends Block implements ITileEntityProvider, IWrenchable {
        protected final AxisAlignedBB up;
        private final boolean forceUp;

        public LightBlock(AxisAlignedBB shapeFacingUp, boolean forcePlaceUpwards) {
            super(Material.IRON);
            this.setSoundType(SoundType.GLASS);
            this.setHardness(0.5F);
            this.up = shapeFacingUp;
            this.forceUp = forcePlaceUpwards;
            this.setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.UP).withProperty(ON, false));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING, ON); }

        @Override
        public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(FACING, EnumFacing.getFront(meta & 7)); }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(FACING).getIndex(); }

        @Override
        public IBlockState getActualState(IBlockState s, IBlockAccess w, BlockPos pos) {
            TileEntity t = w.getTileEntity(pos);
            return s.withProperty(ON, t instanceof TE && ((TE) t).onModel());
        }

        @Override
        public IBlockState getStateForPlacement(World w, BlockPos pos, EnumFacing side, float x, float y, float z, int meta, EntityLivingBase placer) {
            EnumFacing f = this.forceUp ? (placer.isSneaking() ? side.getOpposite() : EnumFacing.UP) : side;
            return this.getDefaultState().withProperty(FACING, f);
        }

        @Override
        public void onBlockAdded(World w, BlockPos pos, IBlockState state) {
            TileEntity t = w.getTileEntity(pos);
            if (!w.isRemote && t instanceof TE) { ((TE) t).power = w.isBlockIndirectlyGettingPowered(pos); ((TE) t).changed(); }
        }

        @Override
        public void neighborChanged(IBlockState state, World w, BlockPos pos, Block block, BlockPos from) {
            if (w.isRemote) return;
            TileEntity t = w.getTileEntity(pos);
            if (!(t instanceof TE)) return;
            int signal = w.isBlockIndirectlyGettingPowered(pos);
            if (((TE) t).power == signal) return;
            if (((TE) t).power > 0) w.scheduleUpdate(pos, this, 4);
            else { ((TE) t).power = signal; ((TE) t).changed(); }
        }

        @Override
        public void updateTick(World w, BlockPos pos, IBlockState state, Random rand) {
            TileEntity t = w.getTileEntity(pos);
            int signal = w.isBlockIndirectlyGettingPowered(pos);
            if (t instanceof TE && ((TE) t).power != signal) { ((TE) t).power = signal; ((TE) t).changed(); }
        }

        @Override
        public boolean canConnectRedstone(IBlockState state, IBlockAccess world, BlockPos pos, @Nullable EnumFacing side) { return true; }

        @Override
        public boolean onBlockActivated(World w, BlockPos pos, IBlockState state, EntityPlayer p, EnumHand hand, EnumFacing f, float x, float y, float z) {
            if (!p.getHeldItemMainhand().isEmpty() || hand != EnumHand.MAIN_HAND) return false;
            if (w.isRemote) return true;
            TileEntity t = w.getTileEntity(pos);
            if (!(t instanceof TE)) return false;
            ((TE) t).forced = !((TE) t).forced;
            ((TE) t).changed();
            w.playSound(null, pos, SoundEvents.BLOCK_LEVER_CLICK, SoundCategory.BLOCKS, 0.3F, ((TE) t).forced ? 0.6F : 0.5F);
            return true;
        }

        @Override
        public boolean onWrenched(World w, BlockPos pos, IBlockState state, EnumFacing side, float x, float y, float z) { return false; }

        @Override
        public int getLightValue(IBlockState state, IBlockAccess w, BlockPos pos) {
            TileEntity t = w.getTileEntity(pos);
            return t instanceof TE ? ((TE) t).light() : 0;
        }

        @Override
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos pos) { return rotate(this.up, s.getValue(FACING)); }

        @Override
        public boolean isOpaqueCube(IBlockState state) { return false; }

        @Override
        public boolean isFullCube(IBlockState state) { return false; }

        @Override
        public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return BlockFaceShape.UNDEFINED; }

        @Override
        @SideOnly(Side.CLIENT)
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.TRANSLUCENT; }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World worldIn, int meta) { return new TE(); }
    }

    public static class Lightbulb extends LightBlock {
        static final AxisAlignedBB BULB = new AxisAlignedBB(5 / 16D, 0, 5 / 16D, 11 / 16D, 10 / 16D, 11 / 16D);
        static final AxisAlignedBB CAGED = new AxisAlignedBB(4 / 16D, 0, 4 / 16D, 12 / 16D, 11 / 16D, 12 / 16D);

        public Lightbulb() {
            super(BULB, false);
            this.setDefaultState(this.getDefaultState().withProperty(CAGE, false));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING, ON, CAGE); }

        @Override
        public IBlockState getStateFromMeta(int meta) { return super.getStateFromMeta(meta).withProperty(CAGE, (meta & 8) != 0); }

        @Override
        public int getMetaFromState(IBlockState s) { return super.getMetaFromState(s) | (s.getValue(CAGE) ? 8 : 0); }

        /** LightbulbBlock#onWrenched: the cage comes on / off */
        @Override
        public boolean onWrenched(World w, BlockPos pos, IBlockState state, EnumFacing side, float x, float y, float z) {
            if (!w.isRemote) {
                TileEntity t = w.getTileEntity(pos);
                NBTTagCompound keep = t == null ? null : t.writeToNBT(new NBTTagCompound());
                w.setBlockState(pos, state.cycleProperty(CAGE), 3);
                TileEntity n = w.getTileEntity(pos);
                if (keep != null && n != null) n.readFromNBT(keep);
            }
            return true;
        }

        @Override
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos pos) { return rotate(s.getValue(CAGE) ? CAGED : BULB, s.getValue(FACING)); }
    }

    /** box given for a light facing up, turned to face f exactly like the model (blockstate x, then y) */
    static AxisAlignedBB rotate(AxisAlignedBB b, EnumFacing f) {
        if (f == EnumFacing.UP) return b;
        int[] r = rot(f);
        Vec3d p = forward(new Vec3d(b.minX - 0.5, b.minY - 0.5, b.minZ - 0.5), r), q = forward(new Vec3d(b.maxX - 0.5, b.maxY - 0.5, b.maxZ - 0.5), r);
        return new AxisAlignedBB(p.x + 0.5, p.y + 0.5, p.z + 0.5, q.x + 0.5, q.y + 0.5, q.z + 0.5);
    }

    /** blockstate rotation: about X (up -> north for 90), then clockwise about Y */
    static Vec3d forward(Vec3d v, int[] r) {
        double a = Math.toRadians(r[0]), c = Math.cos(a), s = Math.sin(a);
        v = new Vec3d(v.x, v.y * c + v.z * s, -v.y * s + v.z * c);
        a = Math.toRadians(r[1]);
        c = Math.cos(a);
        s = Math.sin(a);
        return new Vec3d(v.x * c - v.z * s, v.y, v.x * s + v.z * c);
    }

    // ------------------------------------------------------------------ headlamp
    /** horizontal / vertical pixel offset of each of the 9 slots (HeadlampAlignment: -4, 0, +4) */
    static int[] slot(int i) { return new int[]{(i % 3 - 1) * 4, (i / 3 - 1) * 4}; }

    static boolean overlaps(int a, int b) {
        int[] p = slot(a), q = slot(b);
        return Math.abs(p[0] - q[0]) < 8 && Math.abs(p[1] - q[1]) < 8;
    }

    /** the facing's model rotation (up -> facing) as blockstate x / y */
    static int[] rot(EnumFacing f) {
        switch (f) {
            case DOWN: return new int[]{180, 0};
            case NORTH: return new int[]{90, 0};
            case SOUTH: return new int[]{90, 180};
            case EAST: return new int[]{90, 90};
            case WEST: return new int[]{90, 270};
            default: return new int[]{0, 0};
        }
    }

    /** a world-space offset from the block centre, turned back into the lamp's own frame (x = across, z = up the face) */
    static Vec3d toLocal(Vec3d v, EnumFacing f) {
        int[] r = rot(f);
        v = rotY(v, r[1]);       // undo Y (clockwise), then X
        return rotX(v, r[0]);
    }

    private static Vec3d rotY(Vec3d v, int deg) {   // counter-clockwise from above = undo a clockwise blockstate y
        double a = Math.toRadians(deg), c = Math.cos(a), s = Math.sin(a);
        return new Vec3d(v.x * c + v.z * s, v.y, -v.x * s + v.z * c);
    }

    private static Vec3d rotX(Vec3d v, int deg) {   // undo "up -> north" by turning north back up
        double a = Math.toRadians(deg), c = Math.cos(a), s = Math.sin(a);
        return new Vec3d(v.x, v.y * c - v.z * s, v.y * s + v.z * c);
    }

    static int nearestSlot(Vec3d local) {
        int h = local.x < -2 / 16.0 ? 0 : local.x > 2 / 16.0 ? 2 : 1;
        int v = local.z < -2 / 16.0 ? 0 : local.z > 2 / 16.0 ? 2 : 1;
        return v * 3 + h;
    }

    public static class Headlamp extends LightBlock {
        public Headlamp() { super(new AxisAlignedBB(0, 0, 0, 1, 7 / 16D, 1), false); }

        @Override
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos pos) {
            TileEntity t = w.getTileEntity(pos);
            if (!(t instanceof TE)) return FULL_BLOCK_AABB;
            AxisAlignedBB all = null;
            for (int i = 0; i < 9; i++) {
                if (((TE) t).lamps[i] == 0) continue;
                int[] o = slot(i);
                AxisAlignedBB b = new AxisAlignedBB((4 + o[0]) / 16D, 0, (4 + o[1]) / 16D, (12 + o[0]) / 16D, 7 / 16D, (12 + o[1]) / 16D);
                all = all == null ? b : all.union(b);
            }
            return all == null ? FULL_BLOCK_AABB : rotate(all, s.getValue(FACING));
        }

        @Override
        public boolean onBlockActivated(World w, BlockPos pos, IBlockState state, EntityPlayer p, EnumHand hand, EnumFacing f, float x, float y, float z) {
            ItemStack held = p.getHeldItem(hand);
            EnumDyeColor dye = dyeOf(held);
            if (dye == null) return super.onBlockActivated(w, pos, state, p, hand, f, x, y, z);
            if (w.isRemote) return true;
            TileEntity t = w.getTileEntity(pos);
            if (!(t instanceof TE)) return false;
            int slot = nearestExisting((TE) t, toLocal(new Vec3d(x - 0.5, y - 0.5, z - 0.5), state.getValue(FACING)));
            if (slot < 0) return false;
            byte c = (byte) (dye.getMetadata() + 2);
            if (((TE) t).lamps[slot] == c) {
                // HeadlampBlockEntity#tryExtendPlaceDyeColorIntoFullBlock: dye the whole wall of headlamps
                for (BlockPos q : BlockPos.getAllInBoxMutable(pos.add(-4, -4, -4), pos.add(4, 4, 4))) {
                    TileEntity o = w.getTileEntity(q);
                    if (o instanceof TE && w.getBlockState(q).getBlock() == this && w.getBlockState(q).getValue(FACING) == state.getValue(FACING)) {
                        for (int i = 0; i < 9; i++) if (((TE) o).lamps[i] != 0) ((TE) o).lamps[i] = c;
                        ((TE) o).changed();
                    }
                }
            } else {
                ((TE) t).lamps[slot] = c;
                ((TE) t).changed();
            }
            return true;
        }

        static int nearestExisting(TE te, Vec3d local) {
            int best = -1;
            double bd = Double.MAX_VALUE;
            for (int i = 0; i < 9; i++) {
                if (te.lamps[i] == 0) continue;
                int[] o = slot(i);
                double d = Math.abs(local.x - o[0] / 16.0) + Math.abs(local.z - o[1] / 16.0);
                if (d < bd) { bd = d; best = i; }
            }
            return best;
        }

        /** breaking takes one headlamp out at a time (HeadlampBlockEntity#removeNearestHeadlamp) */
        @Override
        public boolean removedByPlayer(IBlockState state, World w, BlockPos pos, EntityPlayer p, boolean willHarvest) {
            TileEntity t = w.getTileEntity(pos);
            if (t instanceof TE) {
                int count = 0;
                for (byte b : ((TE) t).lamps) if (b != 0) count++;
                if (count > 1) {
                    net.minecraft.util.math.RayTraceResult r = p.rayTrace(6, 1F);
                    Vec3d hit = r == null ? new Vec3d(pos).addVector(0.5, 0.5, 0.5) : r.hitVec;
                    int slot = nearestExisting((TE) t, toLocal(hit.subtract(new Vec3d(pos)).subtract(0.5, 0.5, 0.5), state.getValue(FACING)));
                    if (slot >= 0) {
                        ((TE) t).lamps[slot] = 0;
                        ((TE) t).changed();
                        if (!w.isRemote && !p.capabilities.isCreativeMode) spawnAsEntity(w, pos, new ItemStack(this));
                        return false;
                    }
                }
            }
            return super.removedByPlayer(state, w, pos, p, willHarvest);
        }

        @Override
        public net.minecraft.util.EnumBlockRenderType getRenderType(IBlockState state) { return net.minecraft.util.EnumBlockRenderType.ENTITYBLOCK_ANIMATED; }
    }

    @Nullable
    public static EnumDyeColor dyeOf(ItemStack s) {
        if (s.isEmpty()) return null;
        if (s.getItem() == net.minecraft.init.Items.DYE) return EnumDyeColor.byDyeDamage(s.getMetadata());
        for (int id : net.minecraftforge.oredict.OreDictionary.getOreIDs(s)) {
            String n = net.minecraftforge.oredict.OreDictionary.getOreName(id);
            for (EnumDyeColor c : EnumDyeColor.values()) {
                String d = "dye" + Character.toUpperCase(c.getUnlocalizedName().charAt(0)) + c.getUnlocalizedName().substring(1);
                if (n.equals(d)) return c;
            }
        }
        return null;
    }

    /** HeadlampBlockItem: a headlamp used on a headlamp block goes into the nearest free slot of that face */
    public static class HeadlampItem extends ItemBlock {
        public HeadlampItem(Block b) { super(b); }

        @Override
        public EnumActionResult onItemUse(EntityPlayer p, World w, BlockPos pos, EnumHand hand, EnumFacing side, float x, float y, float z) {
            for (BlockPos target : new BlockPos[]{pos, pos.offset(side)}) {
                IBlockState s = w.getBlockState(target);
                if (s.getBlock() != this.block || s.getValue(FACING) != side) continue;
                TileEntity t = w.getTileEntity(target);
                if (!(t instanceof TE)) continue;
                Vec3d hit = new Vec3d(pos).addVector(x, y, z).subtract(new Vec3d(target)).subtract(0.5, 0.5, 0.5);
                int slot = nearestSlot(toLocal(hit, side));
                for (int i = 0; i < 9; i++) if (((TE) t).lamps[i] != 0 && overlaps(i, slot)) return EnumActionResult.FAIL;
                if (!w.isRemote) {
                    ((TE) t).lamps[slot] = 1;
                    ((TE) t).changed();
                    if (!p.capabilities.isCreativeMode) p.getHeldItem(hand).shrink(1);
                    w.playSound(null, target, SoundEvents.BLOCK_METAL_PLACE, SoundCategory.BLOCKS, 0.8F, 1.2F);
                }
                return EnumActionResult.SUCCESS;
            }
            return super.onItemUse(p, w, pos, hand, side, x, y, z);
        }

        @Override
        public boolean placeBlockAt(ItemStack stack, EntityPlayer p, World w, BlockPos pos, EnumFacing side, float x, float y, float z, IBlockState state) {
            if (!super.placeBlockAt(stack, p, w, pos, side, x, y, z, state)) return false;
            TileEntity t = w.getTileEntity(pos);
            if (t instanceof TE) {
                BlockPos on = pos.offset(side.getOpposite());
                Vec3d hit = new Vec3d(on).addVector(x, y, z).subtract(new Vec3d(pos)).subtract(0.5, 0.5, 0.5);
                ((TE) t).lamps[nearestSlot(toLocal(hit, side))] = 1;
            }
            return true;
        }
    }

    /** draws every headlamp of the block, tinted by its dye, bright when lit */
    @SideOnly(Side.CLIENT)
    public static class HeadlampRenderer extends TileEntitySpecialRenderer<TE> {
        @Override
        public void render(TE te, double x, double y, double z, float pt, int destroyStage, float alpha) {
            IBlockState s = te.getWorld().getBlockState(te.getPos());
            if (!(s.getBlock() instanceof Headlamp)) return;
            int[] r = rot(s.getValue(FACING));
            boolean on = te.onModel();
            IBlockState part = BnbRender.of(on ? BnbRender.Part.HEADLAMP_ON : BnbRender.Part.HEADLAMP);
            net.minecraft.client.renderer.block.model.IBakedModel model = Minecraft.getMinecraft().getBlockRendererDispatcher().getModelForState(part);
            this.bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
            int light = te.lit() ? 0xF000F0 : te.getWorld().getCombinedLight(te.getPos(), 0);
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, light & 0xFFFF, light >> 16);
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
            for (int i = 0; i < 9; i++) {
                int v = te.lamps[i];
                if (v == 0) continue;
                int[] o = slot(i);
                float[] c = v >= 2 ? EnumDyeColor.byMetadata(v - 2).getColorComponentValues() : new float[]{1, 1, 1};
                GlStateManager.pushMatrix();
                GlStateManager.translate(x + 0.5, y + 0.5, z + 0.5);
                GlStateManager.rotate(-r[1], 0, 1, 0);
                GlStateManager.rotate(-r[0], 1, 0, 0);
                GlStateManager.translate(o[0] / 16F - 0.5F, -0.5F, o[1] / 16F - 0.5F);
                Minecraft.getMinecraft().getBlockRendererDispatcher().getBlockModelRenderer().renderModelBrightnessColor(model, 1F, c[0], c[1], c[2]);
                GlStateManager.popMatrix();
            }
            GlStateManager.disableBlend();
        }
    }
}
