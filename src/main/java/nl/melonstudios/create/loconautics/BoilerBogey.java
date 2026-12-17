package nl.melonstudios.create.loconautics;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.inventory.InventoryHelper;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.*;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.train.BlockTrack;
import nl.melonstudios.create.init.ItemInit;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Boiler Bogey (Loconautics content/boiler/bogey, MIT): a driven physics bogey that sits under a boiler body or firebox
 * and pulls with that boiler's steam - pressure x (1 + 0.25 per extra wheel pair), held back when the bogeys ask the
 * pool for more than the boiler gives. Train Wheels are put on / taken off by hand (0-4 pairs, sneak-wrench takes one
 * off), the wrench on a side flips the pistons to the other end. Narrow / wide gauge items place it with a narrower or
 * wider wheel spread. Bearing Axle: the same bogey driven by the shaft above it (Loconautics bearing_axle).
 */
public final class BoilerBogey {
    private BoilerBogey() { }

    public static final int MAX_PAIRS = 4;

    public static class BogeyBlock extends PhysBogey.Block implements nl.melonstudios.create.kinetics.contraption.IWrenchable {
        public final boolean axle;
        public BogeyBlock(boolean axle) { super(false); this.axle = axle; }   // no motor pull: both drive through the geared branch

        @Override public TileEntity createNewTileEntity(World w, int meta) { return new TE(); }

        @Override
        public void onBlockPlacedBy(World w, BlockPos pos, IBlockState s, EntityLivingBase placer, ItemStack st) {
            super.onBlockPlacedBy(w, pos, s, placer, st);
            TileEntity te = w.getTileEntity(pos);
            if (te instanceof TE) {
                ((TE) te).pairs = this.axle ? 1 : 0;   // a boiler bogey is built piece by piece (Loconautics bogey building)
                ((TE) te).built = true;
                ((TE) te).gauge = st.getItem() instanceof GaugeItem ? ((GaugeItem) st.getItem()).gauge : 0;
                te.markDirty();
            }
        }

        @Override
        public boolean onBlockActivated(World w, BlockPos pos, IBlockState s, EntityPlayer p, EnumHand hand, EnumFacing f, float hx, float hy, float hz) {
            ItemStack held = p.getHeldItem(hand);
            TileEntity te0 = w.getTileEntity(pos);
            if (!(te0 instanceof TE) || this.axle) return super.onBlockActivated(w, pos, s, p, hand, f, hx, hy, hz);
            TE te = (TE) te0;
            if (held.getItem() instanceof BogeyPieces.PieceItem && ((BogeyPieces.PieceItem) held.getItem()).piece != null) {
                if (w.isRemote) return true;
                BogeyPieces.PieceItem pi = (BogeyPieces.PieceItem) held.getItem();
                List<String> needs = pi.piece.needs(te);
                if (te.piece(pi.piece) != null) { p.sendStatusMessage(new TextComponentString("This bogey already has its " + pi.piece.title), true); return true; }
                if (!needs.isEmpty()) { p.sendStatusMessage(new TextComponentString("Needs first: " + String.join(", ", needs)), true); return true; }
                te.setPiece(pi.piece, pi.color); te.changed();
                if (!p.capabilities.isCreativeMode) held.shrink(1);
                w.playSound(null, pos, SoundEvents.BLOCK_ANVIL_PLACE, SoundCategory.BLOCKS, 0.5f, 1.3f);
                return true;
            }
            if (held.isEmpty() && !p.isSneaking()) {   // the Bogey Toolbox
                if (!w.isRemote) p.openGui("create", BogeyPieces.GUI_ID, w, pos.getX(), pos.getY(), pos.getZ());
                return true;
            }
            String wc = BogeyPieces.wheelColor(held);
            if (wc != null) {
                if (w.isRemote) return true;
                if (te.piece(BogeyPieces.Piece.CHASSIS) == null) { p.sendStatusMessage(new TextComponentString("Needs first: Bogey Chassis"), true); return true; }
                if (te.pairs >= MAX_PAIRS) { p.sendStatusMessage(new TextComponentString("This bogey has all its wheels"), true); return true; }
                if (te.pairs > 0 && !wc.equals(te.wheelColor)) { p.sendStatusMessage(new TextComponentString("All wheel pairs on a bogey share one colour"), true); return true; }
                te.wheelColor = wc;
                te.pairs++; te.changed();
                if (!p.capabilities.isCreativeMode) held.shrink(1);
                w.playSound(null, pos, SoundEvents.BLOCK_ANVIL_PLACE, SoundCategory.BLOCKS, 0.5f, 1.3f);
                return true;
            }
            if (held.getItem() == ItemInit.WRENCH) {
                if (p.isSneaking()) {
                    if (te.pairs == 0 && te.pieceCount() == 0) return super.onBlockActivated(w, pos, s, p, hand, f, hx, hy, hz);
                    if (w.isRemote) return true;
                    ItemStack back = te.removeLastPiece();   // pieces come off in reverse, then the wheels
                    if (back.isEmpty() && te.pairs > (te.piece(BogeyPieces.Piece.PISTONS) != null ? 1 : 0)) { back = BogeyPieces.stack(null, te.wheelColor, 1); te.pairs--; }
                    if (back.isEmpty()) back = te.removeChassis();
                    te.changed();
                    if (!back.isEmpty() && !p.capabilities.isCreativeMode) p.inventory.placeItemBackInInventory(w, back);
                    w.playSound(null, pos, SoundEvents.BLOCK_ANVIL_PLACE, SoundCategory.BLOCKS, 0.5f, 0.7f);
                    return true;
                }
                if (f.getAxis().isHorizontal()) {
                    if (w.isRemote) return true;
                    te.pistonsRear = !te.pistonsRear; te.changed();
                    w.playSound(null, pos, SoundEvents.BLOCK_ANVIL_PLACE, SoundCategory.BLOCKS, 0.4f, 0.8f);
                    return true;
                }
            }
            return super.onBlockActivated(w, pos, s, p, hand, f, hx, hy, hz);
        }

        /** non-sneak wrench clicks go through onBlockActivated (piston flip) */
        @Override
        public boolean onWrenched(World w, BlockPos pos, IBlockState s, EnumFacing side, float hx, float hy, float hz) { return false; }

        /**
         * sneak + wrench (a sneaking click never reaches onBlockActivated): the last fitted piece comes off, then a wheel
         * pair, then the chassis; with nothing left the wrench picks the bogey up as usual (returns false)
         */
        @Override
        public boolean onSneakWrenched(World w, BlockPos pos, IBlockState s, EntityPlayer p) {
            TileEntity te0 = w.getTileEntity(pos);
            if (!(te0 instanceof TE) || this.axle) return false;
            TE te = (TE) te0;
            if (te.pairs == 0 && te.pieceCount() == 0) return false;
            if (w.isRemote) return true;
            ItemStack back = te.removeLastPiece();
            if (back.isEmpty() && te.pairs > (te.piece(BogeyPieces.Piece.PISTONS) != null ? 1 : 0)) { back = BogeyPieces.stack(null, te.wheelColor, 1); te.pairs--; }
            if (back.isEmpty()) back = te.removeChassis();
            if (back.isEmpty()) { p.sendStatusMessage(new TextComponentString("Take the pistons off first (they hold the last wheel pair)"), true); return true; }
            te.changed();
            if (!p.capabilities.isCreativeMode) p.inventory.placeItemBackInInventory(w, back);
            w.playSound(null, pos, SoundEvents.BLOCK_ANVIL_PLACE, SoundCategory.BLOCKS, 0.5f, 0.7f);
            return true;
        }

        @Override
        public void breakBlock(World w, BlockPos pos, IBlockState s) {
            TileEntity te = w.getTileEntity(pos);
            if (!w.isRemote && te instanceof TE && !this.axle) {
                TE b = (TE) te;
                if (b.pairs > 0) InventoryHelper.spawnItemStack(w, pos.getX(), pos.getY(), pos.getZ(), BogeyPieces.stack(null, b.wheelColor, b.pairs));
                for (BogeyPieces.Piece pc : BogeyPieces.Piece.values()) if (b.piece(pc) != null)
                    InventoryHelper.spawnItemStack(w, pos.getX(), pos.getY(), pos.getZ(), BogeyPieces.stack(pc, b.piece(pc), 1));
            }
            super.breakBlock(w, pos, s);
        }

        @Override
        public void addInformation(ItemStack stack, @Nullable World w, List<String> tip, ITooltipFlag flag) {
            if (this.axle) {
                tip.add(TextFormatting.GRAY + "Loconautics physics bogey - " + TextFormatting.GOLD + "driven by the shaft above it");
                tip.add(TextFormatting.DARK_GRAY + "256 rpm = 48 km/h. Driver's notch = regulator + reverser");
            } else {
                tip.add(TextFormatting.GRAY + "Loconautics physics bogey - " + TextFormatting.GOLD + "steam driven");
                tip.add(TextFormatting.DARK_GRAY + "Put it under a boiler body / firebox. Pull = boiler pressure x wheels");
                tip.add(TextFormatting.DARK_GRAY + "Build it: chassis, piston frame, wheels, pistons, valve motion, coupling rods");
                tip.add(TextFormatting.DARK_GRAY + "Empty hand: Bogey Toolbox (colours, gauge). Sneak-wrench: take the last piece off. Wrench a side: flip pistons");
            }
            tip.add(TextFormatting.DARK_GRAY + "Two bogeys per car on straight track. Sneak + right-click (empty hand) to assemble");
        }
    }

    public static class TE extends PhysBogey.TE {
        public int pairs = 2, gauge;    // gauge 0 standard, 1 narrow, 2 wide
        public boolean pistonsRear;
        /** bogey building: each piece's colour (null = not fitted), the wheels' colour; built = saved with pieces (else a pre-building bogey) */
        final String[] pieces = new String[BogeyPieces.Piece.values().length];
        public String wheelColor = BogeyPieces.BASE;
        boolean built;

        @Nullable public String piece(BogeyPieces.Piece p) { return this.pieces[p.ordinal()]; }
        public void setPiece(BogeyPieces.Piece p, @Nullable String color) { this.pieces[p.ordinal()] = color; this.built = true; }
        int pieceCount() { int n = 0; for (String c : this.pieces) if (c != null) n++; return n; }
        public boolean complete() { return BogeyPieces.complete(this); }

        /** upstream removeLastPiece without the chassis: rods, valve, pistons, frame - the first one nothing holds */
        ItemStack removeLastPiece() {
            for (BogeyPieces.Piece p : new BogeyPieces.Piece[]{BogeyPieces.Piece.RODS, BogeyPieces.Piece.VALVE, BogeyPieces.Piece.PISTONS, BogeyPieces.Piece.FRAME}) {
                String c = this.piece(p);
                if (c == null || p.holds(this)) continue;
                this.setPiece(p, null);
                return BogeyPieces.stack(p, c, 1);
            }
            return ItemStack.EMPTY;
        }
        ItemStack removeChassis() {
            String c = this.piece(BogeyPieces.Piece.CHASSIS);
            if (c == null || BogeyPieces.Piece.CHASSIS.holds(this)) return ItemStack.EMPTY;
            this.setPiece(BogeyPieces.Piece.CHASSIS, null);
            return BogeyPieces.stack(BogeyPieces.Piece.CHASSIS, c, 1);
        }
        private void writePieces(NBTTagCompound t) {
            NBTTagCompound p = new NBTTagCompound();
            for (BogeyPieces.Piece pc : BogeyPieces.Piece.values()) if (this.piece(pc) != null) p.setString(pc.id, this.piece(pc));
            p.setString("WheelColor", this.wheelColor);
            if (this.built) t.setTag("Pieces", p);
        }
        /** a bogey saved before bogey building has every piece in industrial (migration: old locomotives keep driving) */
        private void readPieces(NBTTagCompound t) {
            this.built = t.hasKey("Pieces");
            NBTTagCompound p = t.getCompoundTag("Pieces");
            for (BogeyPieces.Piece pc : BogeyPieces.Piece.values()) this.pieces[pc.ordinal()] = this.built ? (p.hasKey(pc.id) ? p.getString(pc.id) : null) : BogeyPieces.BASE;
            this.wheelColor = p.hasKey("WheelColor") ? p.getString("WheelColor") : BogeyPieces.BASE;
            if (!this.built) this.built = true;
        }
        // server: cached boiler lookup
        private long looked = -100;
        @Nullable private BlockPos boiler;

        void changed() { this.markDirty(); IBlockState s = this.world.getBlockState(this.pos); this.world.notifyBlockUpdate(this.pos, s, s, 3); }

        @Nullable
        Boilers.FireboxTE boiler() {
            long now = this.world.getTotalWorldTime();
            if (now - this.looked >= 20) {
                this.looked = now;
                IBlockState up = this.world.getBlockState(this.pos.up());
                Boilers.FireboxTE c = up.getBlock() instanceof Boilers.Body || up.getBlock() instanceof Boilers.Firebox ? Boilers.controllerFor(this.world, this.pos.up()) : null;
                this.boiler = c == null ? null : c.getPos();
            }
            if (this.boiler == null) return null;
            TileEntity te = this.world.getTileEntity(this.boiler);
            return te instanceof Boilers.FireboxTE ? (Boilers.FireboxTE) te : null;
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound t) { super.writeToNBT(t); this.writePieces(t); t.setInteger("Wheels", this.pairs); t.setInteger("Gauge", this.gauge); t.setBoolean("PistonsRear", this.pistonsRear); return t; }

        @Override
        public void readFromNBT(NBTTagCompound t) {
            super.readFromNBT(t);
            if (t.hasKey("Wheels")) this.pairs = MathHelper.clamp(t.getInteger("Wheels"), 0, MAX_PAIRS);
            if (t.hasKey("Wheels")) this.readPieces(t);
            this.gauge = t.getInteger("Gauge"); this.pistonsRear = t.getBoolean("PistonsRear");
        }

        @Override
        public NBTTagCompound getUpdateTag() { NBTTagCompound t = super.getUpdateTag(); this.writePieces(t); t.setInteger("Wheels", this.pairs); t.setInteger("Gauge", this.gauge); t.setBoolean("PistonsRear", this.pistonsRear); return t; }

        @Override
        public void handleUpdateTag(NBTTagCompound t) {
            super.handleUpdateTag(t);
            if (t.hasKey("Wheels")) { this.readPieces(t); this.pairs = t.getInteger("Wheels"); this.gauge = t.getInteger("Gauge"); this.pistonsRear = t.getBoolean("PistonsRear"); }
        }

        @SideOnly(Side.CLIENT)
        @Override
        public net.minecraft.util.math.AxisAlignedBB getRenderBoundingBox() { return new net.minecraft.util.math.AxisAlignedBB(this.pos).grow(4); }
    }

    /**
     * server, every tick for each bogey of a physics car: the share of motor effort this bogey gives. 1 for a plain
     * Motor Bogey; for a Boiler Bogey its boiler's drive pressure x wheel factor, cut back when the pool is overdrawn;
     * it also books its steam demand with the boiler (traction power, like upstream's AxleImpact x rpm).
     */
    static double steam(World w, BlockPos pos, double tractionN, double throttle) {
        TileEntity te = w.getTileEntity(pos);
        if (!(te instanceof TE) || ((BogeyBlock) ((TE) te).getBlockType()).axle) return -1;   // not steam: motor / shaft drive
        TE b = (TE) te;
        if (b.pairs <= 0 || !b.complete()) return 0;   // an unfinished bogey does not drive
        Boilers.FireboxTE fire = b.boiler();
        if (fire == null) return 0;
        double wf = 1 + 0.25 * Math.max(0, b.pairs - 1);
        float demand = (float) (Math.max(tractionN / 1000.0 * 250.0, Math.abs(throttle) * 2048) * wf);
        fire.reportBogeyDemand(pos, Math.abs(throttle) < 0.01 ? 0 : demand);
        double pool = fire.poolMax(), total = fire.bogeyDemand();
        double scale = total <= 0 ? 1 : Math.min(1, pool / total);
        return wf * scale;
    }

    /** the boiler's drive pressure (0..1) under this boiler bogey */
    static double pressure(World w, BlockPos pos) {
        TileEntity te = w.getTileEntity(pos);
        Boilers.FireboxTE f = te instanceof TE ? ((TE) te).boiler() : null;
        return f == null ? 0 : Math.min(1, f.drivePressure());
    }

    /** a Bearing Axle's shaft: the kinetic block right above it */
    @Nullable
    static BlockPos axleShaft(World w, BlockPos pos) {
        IBlockState s = w.getBlockState(pos);
        if (!(s.getBlock() instanceof BogeyBlock) || !((BogeyBlock) s.getBlock()).axle) return null;
        return w.getTileEntity(pos.up()) instanceof nl.melonstudios.create.tileentity.TileEntityKinetic ? pos.up() : null;
    }

    /** boiler_bogey_narrow / boiler_bogey_wide: place the boiler bogey at that gauge */
    public static class GaugeItem extends ItemBlock {
        final int gauge;
        public GaugeItem(Block b, int gauge, String name) { super(b); this.gauge = gauge; this.setRegistryName("create", name); this.setUnlocalizedName("create." + name); this.setCreativeTab(ItemInit.TAB_CREATE); }
        @Override public String getUnlocalizedName(ItemStack s) { return this.getUnlocalizedName(); }
        @Override public String getUnlocalizedName() { return "tile.create." + this.getRegistryName().getResourcePath(); }
    }

    // ------------------------------------------------------------------ render-only parts (one model block, PART = meta)
    public enum Part implements IStringSerializable {
        WHEEL, ROD, PISTON, COAL, FLAME, DOOR, BEAM, WHEEL_PLAIN, CHASSIS, FRAME;
        @Override public String getName() { return this.name().toLowerCase(); }
    }

    public static class PartBlock extends Block {
        public static final PropertyEnum<Part> PART = PropertyEnum.create("part", Part.class);
        public PartBlock() { super(Material.IRON); }
        @Override protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, PART); }
        @Override public int getMetaFromState(IBlockState s) { return s.getValue(PART).ordinal(); }
        @Override @SuppressWarnings("deprecation") public IBlockState getStateFromMeta(int m) { return this.getDefaultState().withProperty(PART, Part.values()[m % Part.values().length]); }
    }

    @SideOnly(Side.CLIENT)
    static void draw(Part part) { draw(part, 1, 1, 1); }

    /** a bogey piece in its paint colour (industrial = as drawn) */
    @SideOnly(Side.CLIENT)
    static void tinted(Part part, @Nullable String color) {
        int c = BogeyPieces.tint(color);
        if (c == 0xFFFFFF) { draw(part); return; }
        // renderModelBrightnessColor only tints quads with a tint index; our part models have none, so colour every quad here
        IBlockState m = LocoExtras.STEAM_PART.getDefaultState().withProperty(PartBlock.PART, part);
        net.minecraft.client.renderer.block.model.IBakedModel model = Minecraft.getMinecraft().getBlockRendererDispatcher().getModelForState(m);
        float r = (c >> 16 & 255) / 255f, g = (c >> 8 & 255) / 255f, b = (c & 255) / 255f;
        for (EnumFacing f : new EnumFacing[]{EnumFacing.DOWN, EnumFacing.UP, EnumFacing.NORTH, EnumFacing.SOUTH, EnumFacing.WEST, EnumFacing.EAST, null}) {
            for (net.minecraft.client.renderer.block.model.BakedQuad q : model.getQuads(m, f, 0L)) {
                net.minecraft.client.renderer.Tessellator t = net.minecraft.client.renderer.Tessellator.getInstance();
                net.minecraft.client.renderer.BufferBuilder bb = t.getBuffer();
                bb.begin(7, net.minecraft.client.renderer.vertex.DefaultVertexFormats.ITEM);
                bb.addVertexData(q.getVertexData());
                bb.putColorRGB_F4(r, g, b);
                net.minecraft.util.math.Vec3i n = q.getFace().getDirectionVec();
                bb.putNormal(n.getX(), n.getY(), n.getZ());
                t.draw();
            }
        }
    }

    @SideOnly(Side.CLIENT)
    static void draw(Part part, float r, float g, float b) {
        IBlockState m = LocoExtras.STEAM_PART.getDefaultState().withProperty(PartBlock.PART, part);
        Minecraft.getMinecraft().getBlockRendererDispatcher().getBlockModelRenderer()
                .renderModelBrightnessColor(m, Minecraft.getMinecraft().getBlockRendererDispatcher().getModelForState(m), 1.0F, r, g, b);
    }

    /** big driving wheels (0.75 block radius) with crank pins, coupling rod, piston + connecting rod; all from part models */
    @SideOnly(Side.CLIENT)
    public static class Renderer extends TileEntitySpecialRenderer<TE> {
        /** rail head height above the render origin (track block bottom - 1/128), less a hair so the tyre touches */
        static final float RAIL_TOP = 5.5F / 16F;
        @Override
        public void render(TE te, double x, double y, double z, float pt, int destroyStage, float alpha) {
            IBlockState s = te.getWorld() == null ? null : te.getWorld().getBlockState(te.getPos());
            if (s == null || !(s.getBlock() instanceof BogeyBlock)) {   // in a Create train the block is gone: the TE keeps its type + meta
                if (!(te.getBlockType() instanceof BogeyBlock)) return;
                s = te.getBlockType().getStateFromMeta(te.getBlockMetadata());
            }
            boolean axleOnly = ((BogeyBlock) s.getBlock()).axle;
            EnumFacing.Axis axis = s.getValue(BlockTrack.AXIS);
            float angle = te.prevWheelAngle + (te.wheelAngle - te.prevWheelAngle) * pt;
            Minecraft.getMinecraft().getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
            GlStateManager.pushMatrix();
            GlStateManager.translate(x + 0.5, y + 0.5, z + 0.5);
            te.applySwivel(pt, false);
            if (axis == EnumFacing.Axis.X) GlStateManager.rotate(90, 0, 1, 0);
            GlStateManager.translate(0, -1.5 - 1 / 128F, 0);
            RenderHelper.disableStandardItemLighting();
            int n = axleOnly ? 1 : te.pairs;
            // Loconautics' boiler bogey: 12 px tyres 2 blocks apart, tyre on the rail head (5.54 px up the track block),
            // flange just inside it; narrow / wide gauge = the SnR rails 7 px in / 8 px out (Loconautics Gauge offsets)
            float r = axleOnly ? 0.5f : 0.75f, spacing = 2f, wheelAngle = angle * (12 / 16f) / r;
            float cyW = r + RAIL_TOP;
            float halfGauge = 0.935f + (te.gauge == 1 ? -0.4375f : te.gauge == 2 ? 0.5f : 0f);
            double rad = Math.toRadians(wheelAngle), crank = 0.35;
            float cy = (float) (Math.cos(rad) * crank), cz = (float) (Math.sin(rad) * crank);
            float first = -(n - 1) * spacing / 2f;
            // on a curve every axle sits on the rail (per-axle lateral play, like the middle drivers of a real rigid
            // wheelbase sliding sideways): each axle goes to the rail line where it is and turns along it (TileEntityBogey
            // .railSide, sampled from the train's path); the cylinders follow the end axle. Capped on very tight curves.
            int sgn = (int) (axis == EnumFacing.Axis.Z ? Math.signum(-te.pitchX) : Math.signum(te.pitchZ));
            float[] ax = new float[n], ayaw = new float[n];
            for (int i = 0; i < n && sgn != 0; i++) {
                float az = first + i * spacing;
                ax[i] = MathHelper.clamp(te.railSide(az, sgn, pt), -0.7f, 0.7f);
                float slope = (te.railSide(az + 0.25f, sgn, pt) - te.railSide(az - 0.25f, sgn, pt)) / 0.5f;
                ayaw[i] = MathHelper.clamp((float) Math.toDegrees(Math.atan(slope)), -35, 35);
            }
            for (int i = 0; i < n; i++) {   // axle through each wheel pair (a wheelset, not two loose wheels)
                GlStateManager.pushMatrix();
                GlStateManager.translate(ax[i], cyW, first + i * spacing);
                GlStateManager.rotate(ayaw[i] + 90, 0, 1, 0);
                GlStateManager.rotate(wheelAngle, 0, 0, 1);
                GlStateManager.scale(2.5f, 1.25f, 2 * halfGauge);
                GlStateManager.translate(-0.5, -0.5, -0.5);
                draw(Part.ROD);
                GlStateManager.popMatrix();
            }
            boolean chassis = !axleOnly && te.piece(BogeyPieces.Piece.CHASSIS) != null, frame = !axleOnly && te.piece(BogeyPieces.Piece.FRAME) != null;
            // chassis top meets the bogey block's underside (6 px up the block = render origin + 1 + 6/16)
            float chY = 1 + 6 / 16f - 2.5f / 16f, frameZ = te.pistonsRear ? -first + 1.6f : first - 1.6f;
            float chLen = Math.max(2, (n - 1) * spacing + 2.2f), chMid = 0;
            if (frame) { float far = Math.abs(frameZ) + 0.45f, near = chLen / 2; chMid = Math.signum(frameZ) * (far - near) / 2; chLen = far + near; }
            if (chassis) for (float bz : new float[]{0, chMid - chLen / 2 + 0.1f, chMid + chLen / 2 - 0.1f}) {   // bolster under the block + end beams tie the frames
                GlStateManager.pushMatrix();
                GlStateManager.translate(0, chY, bz);
                GlStateManager.rotate(90, 0, 1, 0);
                GlStateManager.scale(3, 1, 2 * (halfGauge - 0.3f));
                GlStateManager.translate(-0.5, -0.5, -0.5);
                tinted(Part.CHASSIS, te.piece(BogeyPieces.Piece.CHASSIS));
                GlStateManager.popMatrix();
            }
            for (int side : new int[]{1, -1}) {
                float sx = side * halfGauge;
                for (int i = 0; i < n; i++) {
                    GlStateManager.pushMatrix();
                    GlStateManager.translate(ax[i], 0, first + i * spacing);
                    GlStateManager.rotate(ayaw[i], 0, 1, 0);
                    GlStateManager.translate(sx, cyW, 0);
                    GlStateManager.rotate(wheelAngle, 1, 0, 0);
                    GlStateManager.scale(1, r / 0.5f, r / 0.5f);
                    if (side < 0) GlStateManager.rotate(180, 0, 1, 0);
                    GlStateManager.translate(-0.5, -0.5, -0.5);
                    if (axleOnly) draw(Part.WHEEL_PLAIN); else tinted(Part.WHEEL, te.wheelColor);
                    GlStateManager.popMatrix();
                }
                if (chassis) {   // bogey chassis: a side frame inside the wheels, out to the piston frame when there is one
                    GlStateManager.pushMatrix();
                    GlStateManager.translate(sx - side * 0.3f, 1 + 6 / 16f, chMid - chLen / 2);   // top under the block, deep enough to sit on the piston frame
                    GlStateManager.scale(1, 1.3f, chLen);
                    GlStateManager.translate(-0.5, -10.5 / 16f, 0);
                    tinted(Part.CHASSIS, te.piece(BogeyPieces.Piece.CHASSIS));
                    GlStateManager.popMatrix();
                }
                if (frame) {   // piston frame: the bracket the cylinders sit on, hung from the chassis frame
                    float fz = frameZ;
                    GlStateManager.pushMatrix();
                    GlStateManager.translate(sx - side * 0.05f, cyW - 0.19f, fz);   // cheeks up against the cylinder
                    if (te.pistonsRear) GlStateManager.rotate(180, 0, 1, 0);
                    GlStateManager.translate(-0.5, -0.5, -0.5);
                    tinted(Part.FRAME, te.piece(BogeyPieces.Piece.FRAME));
                    GlStateManager.popMatrix();
                }
                if (n >= 1 && !axleOnly) {
                    float px = sx + side * 0.18f;
                    String rodC = te.piece(BogeyPieces.Piece.RODS), pisC = te.piece(BogeyPieces.Piece.PISTONS), valC = te.piece(BogeyPieces.Piece.VALVE);
                    for (int i = 0; i + 1 < n && rodC != null; i++) {   // coupling rod pin to pin, level while it orbits; bends at the pins on curves
                        float z0 = first + i * spacing + cz, x0 = ax[i] + px, dz = spacing, dx = ax[i + 1] - ax[i];
                        GlStateManager.pushMatrix();
                        GlStateManager.translate(x0, cyW + cy, z0);
                        GlStateManager.rotate((float) Math.toDegrees(Math.atan2(dx, dz)), 0, 1, 0);
                        GlStateManager.scale(1, 1, (float) Math.sqrt(dx * dx + dz * dz));
                        GlStateManager.translate(-0.5, -0.5, 0);
                        tinted(Part.ROD, rodC);
                        GlStateManager.popMatrix();
                    }
                    if (pisC == null) continue;
                    int end = te.pistonsRear ? n - 1 : 0;
                    float fx = ax[end];   // cylinders on the frame, in line with the end axle
                    float pz = te.pistonsRear ? -(first) + 1.6f : first - 1.6f;   // cylinder past the end wheel
                    GlStateManager.pushMatrix();
                    GlStateManager.translate(px + fx, cyW, pz);
                    if (te.pistonsRear) GlStateManager.rotate(180, 0, 1, 0);
                    GlStateManager.translate(-0.5, -0.5, -0.5);
                    tinted(Part.PISTON, pisC);
                    GlStateManager.popMatrix();
                    // connecting rod: piston crosshead -> crank pin of the nearest wheel
                    float wz = te.pistonsRear ? -first : first, hz = pz + (te.pistonsRear ? -0.5f : 0.5f);
                    float tz = wz + cz, ty = cyW + cy, len = (float) Math.sqrt((tz - hz) * (tz - hz) + (ty - cyW) * (ty - cyW));
                    GlStateManager.pushMatrix();
                    GlStateManager.translate(px + fx + side * 0.06f, cyW, hz);
                    GlStateManager.rotate((float) -Math.toDegrees(Math.atan2(ty - cyW, tz - hz)), 1, 0, 0);
                    GlStateManager.scale(1, 1, len);
                    GlStateManager.translate(-0.5, -0.5, 0);
                    tinted(Part.ROD, pisC);
                    GlStateManager.popMatrix();
                    if (valC != null) {   // valve motion: radius rod from the crosshead up to a return crank over the driving wheel, swinging with it
                        float vy0 = cyW + 0.32f, vz1 = wz + cz * 0.4f, vy1 = cyW + 0.55f + cy * 0.25f, vl = (float) Math.sqrt((vz1 - hz) * (vz1 - hz) + (vy1 - vy0) * (vy1 - vy0));
                        GlStateManager.pushMatrix();
                        GlStateManager.translate(px + fx + side * 0.14f, vy0, hz);
                        GlStateManager.rotate((float) -Math.toDegrees(Math.atan2(vy1 - vy0, vz1 - hz)), 1, 0, 0);
                        GlStateManager.scale(0.7f, 0.7f, vl);
                        GlStateManager.translate(-0.5, -0.5, 0);
                        tinted(Part.ROD, valC);
                        GlStateManager.popMatrix();
                        GlStateManager.pushMatrix();   // eccentric rod: return crank down to the wheel's crank pin
                        GlStateManager.translate(px + fx + side * 0.14f, vy1, vz1);
                        GlStateManager.rotate(90 + (float) Math.toDegrees(Math.atan2(cz * 0.6f, 0.4f)), 1, 0, 0);
                        GlStateManager.scale(0.6f, 0.6f, 0.45f);
                        GlStateManager.translate(-0.5, -0.5, 0);
                        tinted(Part.ROD, valC);
                        GlStateManager.popMatrix();
                    }
                }
            }
            RenderHelper.enableStandardItemLighting();
            GlStateManager.popMatrix();
        }

        @Override public boolean isGlobalRenderer(TE te) { return true; }
    }

    /** the firebox interior seen through its window: coal pile by fuel, flames by fire, the doors swinging open */
    @SideOnly(Side.CLIENT)
    public static class FireboxRenderer extends TileEntitySpecialRenderer<Boilers.FireboxTE> {
        @Override
        public void render(Boilers.FireboxTE te, double x, double y, double z, float pt, int destroyStage, float alpha) {
            IBlockState s = te.getWorld().getBlockState(te.getPos());
            if (!(s.getBlock() instanceof Boilers.Firebox)) return;
            EnumFacing f = s.getValue(Boilers.Firebox.FACING);
            Minecraft.getMinecraft().getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
            GlStateManager.pushMatrix();
            GlStateManager.translate(x + 0.5, y, z + 0.5);
            GlStateManager.rotate(-f.getHorizontalAngle() + 180, 0, 1, 0);   // model space: door on north (-z)
            GlStateManager.translate(-0.5, 0, -0.5);
            RenderHelper.disableStandardItemLighting();
            int coal = te.clientFuel;
            if (coal > 0) {
                GlStateManager.pushMatrix();
                GlStateManager.translate(0, 0, 0);
                GlStateManager.scale(1, 0.4f + 0.6f * Math.min(1, coal / 64f), 1);
                draw(Part.COAL);
                GlStateManager.popMatrix();
            }
            if (s.getValue(Boilers.Firebox.LIT)) {
                GlStateManager.disableLighting();
                net.minecraft.client.renderer.OpenGlHelper.setLightmapTextureCoords(net.minecraft.client.renderer.OpenGlHelper.lightmapTexUnit, 240, 240);
                float flick = 0.85f + 0.15f * MathHelper.sin((te.getWorld().getTotalWorldTime() + pt) * 0.7f);
                GlStateManager.pushMatrix();
                GlStateManager.translate(0.5, 0.25, 0.5);
                GlStateManager.scale(1, flick * (0.6f + 0.4f * Math.max(0.2f, te.dFire)), 1);
                GlStateManager.translate(-0.5, 0, -0.5);
                draw(Part.FLAME);
                GlStateManager.popMatrix();
                GlStateManager.enableLighting();
            }
            float open = te.prevDoorAnim + (te.doorAnim - te.prevDoorAnim) * pt;
            for (int side : new int[]{-1, 1}) {   // two doors hinged at the window edges
                GlStateManager.pushMatrix();
                float hx = side < 0 ? 3 / 16f : 13 / 16f;
                GlStateManager.translate(hx, 0, 0);
                GlStateManager.rotate(-side * open * 105f, 0, 1, 0);
                if (side > 0) { GlStateManager.translate(-5 / 16f, 0, 0); }
                draw(Part.DOOR);
                GlStateManager.popMatrix();
            }
            RenderHelper.enableStandardItemLighting();
            GlStateManager.popMatrix();
        }
    }
}
