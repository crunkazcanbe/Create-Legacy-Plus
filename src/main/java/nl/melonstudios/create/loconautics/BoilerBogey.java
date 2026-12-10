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

    public static class BogeyBlock extends PhysBogey.Block {
        public final boolean axle;
        public BogeyBlock(boolean axle) { super(false); this.axle = axle; }   // no motor pull: both drive through the geared branch

        @Override public TileEntity createNewTileEntity(World w, int meta) { return new TE(); }

        @Override
        public void onBlockPlacedBy(World w, BlockPos pos, IBlockState s, EntityLivingBase placer, ItemStack st) {
            super.onBlockPlacedBy(w, pos, s, placer, st);
            TileEntity te = w.getTileEntity(pos);
            if (te instanceof TE) {
                ((TE) te).pairs = this.axle ? 1 : 2;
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
            if (held.getItem() == LocoExtras.TRAIN_WHEEL) {
                if (w.isRemote) return true;
                if (te.pairs >= MAX_PAIRS) { p.sendStatusMessage(new TextComponentString("This bogey has all its wheels"), true); return true; }
                te.pairs++; te.changed();
                if (!p.capabilities.isCreativeMode) held.shrink(1);
                w.playSound(null, pos, SoundEvents.BLOCK_ANVIL_PLACE, SoundCategory.BLOCKS, 0.5f, 1.3f);
                return true;
            }
            if (held.getItem() == ItemInit.WRENCH) {
                if (p.isSneaking()) {
                    if (te.pairs == 0) return super.onBlockActivated(w, pos, s, p, hand, f, hx, hy, hz);
                    if (w.isRemote) return true;
                    te.pairs--; te.changed();
                    if (!p.capabilities.isCreativeMode) p.inventory.placeItemBackInInventory(w, new ItemStack(LocoExtras.TRAIN_WHEEL));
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

        @Override
        public void breakBlock(World w, BlockPos pos, IBlockState s) {
            TileEntity te = w.getTileEntity(pos);
            if (!w.isRemote && te instanceof TE && !this.axle && ((TE) te).pairs > 0)
                InventoryHelper.spawnItemStack(w, pos.getX(), pos.getY(), pos.getZ(), new ItemStack(LocoExtras.TRAIN_WHEEL, ((TE) te).pairs));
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
                tip.add(TextFormatting.DARK_GRAY + "Train Wheel: add a pair (max " + MAX_PAIRS + "). Sneak-wrench: take one off. Wrench a side: flip pistons");
            }
            tip.add(TextFormatting.DARK_GRAY + "Two bogeys per car on straight track. Sneak + right-click (empty hand) to assemble");
        }
    }

    public static class TE extends PhysBogey.TE {
        public int pairs = 2, gauge;    // gauge 0 standard, 1 narrow, 2 wide
        public boolean pistonsRear;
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
        public NBTTagCompound writeToNBT(NBTTagCompound t) { super.writeToNBT(t); t.setInteger("Wheels", this.pairs); t.setInteger("Gauge", this.gauge); t.setBoolean("PistonsRear", this.pistonsRear); return t; }

        @Override
        public void readFromNBT(NBTTagCompound t) {
            super.readFromNBT(t);
            if (t.hasKey("Wheels")) this.pairs = MathHelper.clamp(t.getInteger("Wheels"), 0, MAX_PAIRS);
            this.gauge = t.getInteger("Gauge"); this.pistonsRear = t.getBoolean("PistonsRear");
        }

        @Override
        public NBTTagCompound getUpdateTag() { NBTTagCompound t = super.getUpdateTag(); t.setInteger("Wheels", this.pairs); t.setInteger("Gauge", this.gauge); t.setBoolean("PistonsRear", this.pistonsRear); return t; }

        @Override
        public void handleUpdateTag(NBTTagCompound t) {
            super.handleUpdateTag(t);
            if (t.hasKey("Wheels")) { this.pairs = t.getInteger("Wheels"); this.gauge = t.getInteger("Gauge"); this.pistonsRear = t.getBoolean("PistonsRear"); }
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
        if (b.pairs <= 0) return 0;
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
        WHEEL, ROD, PISTON, COAL, FLAME, DOOR, BEAM;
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

    @SideOnly(Side.CLIENT)
    static void draw(Part part, float r, float g, float b) {
        IBlockState m = LocoExtras.STEAM_PART.getDefaultState().withProperty(PartBlock.PART, part);
        Minecraft.getMinecraft().getBlockRendererDispatcher().getBlockModelRenderer()
                .renderModelBrightnessColor(m, Minecraft.getMinecraft().getBlockRendererDispatcher().getModelForState(m), 1.0F, r, g, b);
    }

    /** big driving wheels (0.8 block radius) with crank pins, coupling rod, piston + connecting rod; all from part models */
    @SideOnly(Side.CLIENT)
    public static class Renderer extends TileEntitySpecialRenderer<TE> {
        @Override
        public void render(TE te, double x, double y, double z, float pt, int destroyStage, float alpha) {
            IBlockState s = te.getWorld().getBlockState(te.getPos());
            if (!(s.getBlock() instanceof BogeyBlock)) return;
            boolean axleOnly = ((BogeyBlock) s.getBlock()).axle;
            EnumFacing.Axis axis = s.getValue(BlockTrack.AXIS);
            float angle = te.prevWheelAngle + (te.wheelAngle - te.prevWheelAngle) * pt;
            Minecraft.getMinecraft().getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
            GlStateManager.pushMatrix();
            GlStateManager.translate(x + 0.5, y + 0.5, z + 0.5);
            float yaw = te.prevYaw + MathHelper.wrapDegrees(te.yaw - te.prevYaw) * pt;
            if (yaw != 0) GlStateManager.rotate(yaw, 0, 1, 0);
            if (axis == EnumFacing.Axis.X) GlStateManager.rotate(90, 0, 1, 0);
            GlStateManager.translate(0, -1.5 - 1 / 128F, 0);
            RenderHelper.disableStandardItemLighting();
            int n = axleOnly ? 1 : te.pairs;
            float r = axleOnly ? 0.5f : 0.8f, spacing = 1.7f, wheelAngle = angle * (12 / 16f) / r;
            float spread = te.gauge == 1 ? 0.75f : te.gauge == 2 ? 1.2f : 1f;
            double rad = Math.toRadians(wheelAngle), crank = 0.35;
            float cy = (float) (Math.cos(rad) * crank), cz = (float) (Math.sin(rad) * crank);
            float first = -(n - 1) * spacing / 2f;
            for (int side : new int[]{1, -1}) {
                float sx = side * 0.62f * spread;
                for (int i = 0; i < n; i++) {
                    GlStateManager.pushMatrix();
                    GlStateManager.translate(sx, r, first + i * spacing);
                    GlStateManager.rotate(wheelAngle, 1, 0, 0);
                    GlStateManager.scale(1, r / 0.5f, r / 0.5f);
                    if (side < 0) GlStateManager.rotate(180, 0, 1, 0);
                    GlStateManager.translate(-0.5, -0.5, -0.5);
                    draw(Part.WHEEL);
                    GlStateManager.popMatrix();
                }
                if (n >= 1 && !axleOnly) {
                    float px = sx + side * 0.18f;
                    if (n >= 2) {   // coupling rod between the crank pins, stays level while it orbits
                        GlStateManager.pushMatrix();
                        GlStateManager.translate(px, r + cy, first + cz);
                        GlStateManager.scale(1, 1, (n - 1) * spacing);
                        GlStateManager.translate(-0.5, -0.5, 0);
                        draw(Part.ROD);
                        GlStateManager.popMatrix();
                    }
                    float pz = te.pistonsRear ? -(first) + 1.6f : first - 1.6f;   // cylinder past the end wheel
                    GlStateManager.pushMatrix();
                    GlStateManager.translate(px, r, pz);
                    if (te.pistonsRear) GlStateManager.rotate(180, 0, 1, 0);
                    GlStateManager.translate(-0.5, -0.5, -0.5);
                    draw(Part.PISTON);
                    GlStateManager.popMatrix();
                    // connecting rod: piston crosshead -> crank pin of the nearest wheel
                    float wz = te.pistonsRear ? -first : first, hz = pz + (te.pistonsRear ? -0.5f : 0.5f);
                    float tz = wz + cz, ty = r + cy, len = (float) Math.sqrt((tz - hz) * (tz - hz) + (ty - r) * (ty - r));
                    GlStateManager.pushMatrix();
                    GlStateManager.translate(px + side * 0.06f, r, hz);
                    GlStateManager.rotate((float) -Math.toDegrees(Math.atan2(ty - r, tz - hz)), 1, 0, 0);
                    GlStateManager.scale(1, 1, len);
                    GlStateManager.translate(-0.5, -0.5, 0);
                    draw(Part.ROD);
                    GlStateManager.popMatrix();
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
