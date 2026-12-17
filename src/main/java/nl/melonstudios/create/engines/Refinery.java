package nl.melonstudios.create.engines;

import com.createengines.engine.sim.Heat;
import com.createengines.engine.sim.RefiningColumn;
import com.createengines.engine.sim.RefiningRoute;
import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.InventoryHelper;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import nl.melonstudios.create.util.interfaces.IGoggleInfo;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * The Refining Column (Create: Engine Engineer, MIT): a square of Reboilers 1 to 3 wide on Blaze Burners, layers of Column
 * Sections (up to 32), Condensers on top. Feed goes into any Reboiler, product comes out of any Condenser. Rates and yields
 * are the original's ({@link RefiningColumn}, data/create_engines/recipe/refining). Leaning columns, the Catalyst Section,
 * Compression Condenser and Flare Stack are not ported.
 */
@SuppressWarnings("deprecation")
public final class Refinery {
    private Refinery() { }

    static final class Route {
        final Fluid feed, product; final Item catalyst; final RefiningRoute route; final String name;
        Route(String name, Fluid feed, Fluid product, int productMb, Heat heat, Item catalyst, double speed) {
            this.name = name; this.feed = feed; this.product = product; this.catalyst = catalyst;
            this.route = new RefiningRoute(1000, productMb, heat, 1000, speed);
        }
    }
    static final List<Route> ROUTES = new ArrayList<>();
    static List<Route> routes() {
        if (ROUTES.isEmpty()) {
            ROUTES.add(new Route("Diesel", Engines.PLANT_OIL, Engines.DIESEL, 1100, Heat.HEATED, Items.COAL, 1.0));
            ROUTES.add(new Route("Gasoline", Engines.DIESEL, Engines.GASOLINE, 1100, Heat.HEATED, Items.BLAZE_POWDER, 0.75));
            ROUTES.add(new Route("Kerosene", Engines.DIESEL, Engines.KEROSENE, 1100, Heat.HEATED, Items.GLOWSTONE_DUST, 0.85));
            ROUTES.add(new Route("Ethanol", Engines.SUGAR_MASH, Engines.ETHANOL, 340, Heat.SUPERHEATED, Items.NETHER_WART, 0.5));
            ROUTES.add(new Route("Ethanol", Engines.SUGAR_MASH, Engines.ETHANOL, 170, Heat.HEATED, Items.NETHER_WART, 0.5));
        }
        return ROUTES;
    }

    /** kind 0 Reboiler, 1 Column Section, 2 Condenser */
    public static class Part extends Block implements ITileEntityProvider, IGoggleInfo {
        public static final PropertyBool ACTIVE = PropertyBool.create("active");
        final int kind;
        Part(int kind) { super(Material.IRON); this.kind = kind; this.setSoundType(SoundType.METAL); this.setHardness(3F); }
        @Override public int getMetaFromState(IBlockState s) { return this.kind == 1 && s.getValue(ACTIVE) ? 1 : 0; }
        @Override public IBlockState getStateFromMeta(int m) { return this.kind == 1 ? this.getDefaultState().withProperty(ACTIVE, m == 1) : this.getDefaultState(); }
        @Override public boolean hasTileEntity(IBlockState s) { return this.kind != 1; }
        @Nullable @Override public TileEntity createNewTileEntity(World w, int meta) { return this.kind == 0 ? new ReboilerTE() : this.kind == 2 ? new CondenserTE() : null; }
        @Override public boolean isOpaqueCube(IBlockState s) { return false; }
        @Override public boolean isFullCube(IBlockState s) { return false; }
        @Override public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }
        @Override public int getLightValue(IBlockState s) { return this.kind == 1 && s.getValue(ACTIVE) ? 9 : 0; }
        @Override public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) { EngBlocks.tip(this, tip); }

        @Override
        public boolean onBlockActivated(World w, BlockPos pos, IBlockState s, EntityPlayer p, EnumHand hand, EnumFacing f, float hx, float hy, float hz) {
            ReboilerTE m = master(w, pos);
            ItemStack held = p.getHeldItem(hand);
            if (m == null || held.isEmpty()) return false;
            if (this.kind == 0) for (Route r : routes()) if (r.catalyst == held.getItem() && (m.catalyst.isEmpty() || m.catalyst.getItem() == held.getItem()) && m.catalyst.getCount() < 64) {
                if (w.isRemote) return true;
                if (m.catalyst.isEmpty()) m.catalyst = new ItemStack(held.getItem(), 0, held.getMetadata());
                int n = Math.min(held.getCount(), 64 - m.catalyst.getCount());
                m.catalyst.grow(n);
                if (!p.capabilities.isCreativeMode) held.shrink(n);
                m.changed();
                return true;
            }
            return this.kind != 1 && FluidUtil.interactWithFluidHandler(p, hand, this.kind == 0 ? m.feed : m.product);
        }
        @Override
        public void breakBlock(World w, BlockPos pos, IBlockState s) {
            TileEntity te = w.getTileEntity(pos);
            if (te instanceof ReboilerTE && !((ReboilerTE) te).catalyst.isEmpty()) InventoryHelper.spawnItemStack(w, pos.getX(), pos.getY(), pos.getZ(), ((ReboilerTE) te).catalyst);
            super.breakBlock(w, pos, s);
        }
        @Override
        public List<String> getGoggleInfo(World w, BlockPos pos, IBlockState s) {
            List<String> l = new ArrayList<>();
            ReboilerTE m = master(w, pos);
            if (m == null) { l.add(TextFormatting.RED + "No Reboiler under this column"); return l; }
            l.add(TextFormatting.GOLD + "Refining Column: " + (m.fault.isEmpty() ? TextFormatting.GREEN + "Formed" + TextFormatting.GRAY + " (" + m.width + " wide, " + m.height + " tall)" : TextFormatting.RED + m.fault));
            if (!m.status.isEmpty()) l.add(TextFormatting.GRAY + m.status);
            l.add(TextFormatting.GRAY + "Feed: " + TextFormatting.WHITE + fluid(m.feed) + TextFormatting.GRAY + "  Product: " + TextFormatting.WHITE + fluid(m.product));
            l.add(TextFormatting.GRAY + "Catalyst: " + TextFormatting.WHITE + (m.catalyst.isEmpty() ? "none" : m.catalyst.getCount() + " x " + m.catalyst.getDisplayName()));
            return l;
        }
        private static String fluid(FluidTank t) { return t.getFluid() == null ? "empty" : t.getFluidAmount() + " mB " + t.getFluid().getLocalizedName(); }
    }

    public static class Section extends Part {
        Section() { super(1); }
        @Override protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, ACTIVE); }
    }

    /** the column's first Reboiler (lowest x and z of the base square), which holds its tanks */
    @Nullable
    static ReboilerTE master(World w, BlockPos pos) {
        BlockPos p = pos;
        for (int i = 0; i < 40 && w.getBlockState(p).getBlock() != Engines.REBOILER; i++) {
            Block b = w.getBlockState(p).getBlock();
            if (b != Engines.COLUMN_SECTION && b != Engines.CONDENSER) return null;
            p = p.down();
        }
        for (int i = 0; i < 3 && w.getBlockState(p.west()).getBlock() == Engines.REBOILER; i++) p = p.west();
        for (int i = 0; i < 3 && w.getBlockState(p.north()).getBlock() == Engines.REBOILER; i++) p = p.north();
        TileEntity te = w.getTileEntity(p);
        return te instanceof ReboilerTE ? (ReboilerTE) te : null;
    }

    public static class ReboilerTE extends EngTiles.Synced implements ITickable {
        final FluidTank feed = new FluidTank(8000) {
            @Override public boolean canFillFluidType(FluidStack f) { for (Route r : routes()) if (r.feed == f.getFluid()) return true; return false; }
            @Override protected void onContentsChanged() { ReboilerTE.this.markDirty(); }
        };
        final FluidTank product = new FluidTank(8000) { @Override protected void onContentsChanged() { ReboilerTE.this.markDirty(); } };
        ItemStack catalyst = ItemStack.EMPTY;
        final RefiningColumn column = new RefiningColumn();
        int width, height; String fault = "", status = "";
        private boolean active; private int sinceSync;

        boolean isMaster() { return this.world.getBlockState(this.pos.west()).getBlock() != Engines.REBOILER && this.world.getBlockState(this.pos.north()).getBlock() != Engines.REBOILER; }

        /** the original's ColumnShape faults, for an upright column */
        private String shape() {
            int w = 1;
            while (w < 4 && this.world.getBlockState(this.pos.east(w)).getBlock() == Engines.REBOILER) w++;
            if (w > 3 || !this.layer(this.pos, w, Engines.REBOILER)) return "The Reboilers are not one square 1 to 3 blocks wide";
            int h = 0;
            while (h < 33 && this.world.getBlockState(this.pos.up(h + 1)).getBlock() == Engines.COLUMN_SECTION) h++;
            if (h == 0) return "No Column Section between the Reboilers and the Condenser";
            if (h > 32) return "Too tall: 32 sections is the most";
            for (int y = 1; y <= h; y++) if (!this.layer(this.pos.up(y), w, Engines.COLUMN_SECTION)) return "A layer is missing a block, or has the wrong part in it";
            if (this.world.getBlockState(this.pos.up(h + 1)).getBlock() != Engines.CONDENSER) return "No Condenser on top";
            if (!this.layer(this.pos.up(h + 1), w, Engines.CONDENSER)) return "A layer is missing a block, or has the wrong part in it";
            this.width = w; this.height = h;
            return "";
        }
        private boolean layer(BlockPos corner, int w, Block b) {
            for (int x = 0; x < w; x++) for (int z = 0; z < w; z++) if (this.world.getBlockState(corner.add(x, 0, z)).getBlock() != b) return false;
            return true;
        }
        private Heat heat() {
            Heat best = Heat.NONE;
            for (int x = 0; x < this.width; x++) for (int z = 0; z < this.width; z++) {
                IBlockState below = this.world.getBlockState(this.pos.add(x, -1, z));
                if (!(below.getBlock() instanceof nl.melonstudios.create.block.BlockBlazeBurner)) continue;
                String v = below.getValue(nl.melonstudios.create.block.BlockBlazeBurner.VARIANT).getName();
                Heat h = v.equals("superheated") ? Heat.SUPERHEATED : v.equals("heated") ? Heat.HEATED : Heat.NONE;
                if (h.ordinal() > best.ordinal() && h != Heat.LOW) best = h;
            }
            return best;
        }

        @Override
        public void update() {
            if (this.world.isRemote || !this.isMaster()) return;
            String was = this.status + this.fault;
            if (this.world.getTotalWorldTime() % 20 == 0 || this.width == 0) this.fault = this.shape();
            boolean working = false;
            if (!this.fault.isEmpty()) this.status = "";
            else {
                Heat heat = this.heat();
                Route route = null;
                FluidStack in = this.feed.getFluid();
                // the catalyst and the heat under the base pick the route
                for (Route r : routes()) if (in != null && r.feed == in.getFluid() && heat.satisfies(r.route.heat()) && (this.catalyst.isEmpty() || r.catalyst == this.catalyst.getItem())
                        && (this.product.getFluid() == null || this.product.getFluid().getFluid() == r.product)) { route = r; break; }
                if (in == null) this.status = "No feed";
                else if (route == null) this.status = heat == Heat.NONE ? "Too cold: needs a lit Blaze Burner under the base" : "Nothing to make from this feed with this catalyst and heat";
                else {
                    RefiningColumn.Step step = this.column.tick(route.route, this.width, this.height, heat, this.feed.getFluidAmount(), this.product.getCapacity() - this.product.getFluidAmount(), this.catalyst.getCount());
                    if (step.feedUsed() > 0) this.feed.drainInternal(step.feedUsed(), true);
                    if (step.productMade() > 0) this.product.fillInternal(new FluidStack(route.product, step.productMade()), true);
                    if (step.catalystUsed() > 0) this.catalyst.shrink(step.catalystUsed());
                    working = step.limit() == RefiningColumn.Limit.NONE;
                    switch (step.limit()) {
                        case NONE: this.status = "Making " + route.name + String.format(" (%.1f mB/t of feed)", RefiningColumn.ratePerTick(this.width, this.height) * route.route.speed()); break;
                        case NO_FEED: this.status = "No feed"; break;
                        case COLD: this.status = "Too cold"; break;
                        case NO_CATALYST: this.status = "No catalyst: " + route.name + " needs " + new ItemStack(route.catalyst).getDisplayName(); break;
                        case PRODUCT_FULL: this.status = "Product full"; break;
                        default: this.status = step.limit().name();
                    }
                }
            }
            if (working != this.active) {   // the sight windows glow while it works
                this.active = working;
                for (int y = 1; y <= this.height; y++) for (int x = 0; x < this.width; x++) for (int z = 0; z < this.width; z++) {
                    BlockPos p = this.pos.add(x, y, z);
                    if (this.world.getBlockState(p).getBlock() == Engines.COLUMN_SECTION) this.world.setBlockState(p, Engines.COLUMN_SECTION.getDefaultState().withProperty(Part.ACTIVE, working), 2);
                }
            }
            if (!was.equals(this.status + this.fault) || ++this.sinceSync >= 20) { this.sinceSync = 0; this.changed(); }
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound t) {
            super.writeToNBT(t);
            t.setTag("Feed", this.feed.writeToNBT(new NBTTagCompound())); t.setTag("Product", this.product.writeToNBT(new NBTTagCompound()));
            t.setTag("Catalyst", this.catalyst.writeToNBT(new NBTTagCompound()));
            t.setInteger("W", this.width); t.setInteger("H", this.height); t.setString("Fault", this.fault); t.setString("Status", this.status);
            return t;
        }
        @Override
        public void readFromNBT(NBTTagCompound t) {
            super.readFromNBT(t);
            this.feed.readFromNBT(t.getCompoundTag("Feed")); this.product.readFromNBT(t.getCompoundTag("Product"));
            this.catalyst = new ItemStack(t.getCompoundTag("Catalyst"));
            this.width = t.getInteger("W"); this.height = t.getInteger("H"); this.fault = t.getString("Fault"); this.status = t.getString("Status");
        }
        /** Reboilers only fill: a pipe cannot run the column backwards */
        @Override public boolean hasCapability(Capability<?> c, @Nullable EnumFacing f) { return c == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY || super.hasCapability(c, f); }
        @Nullable @Override public <T> T getCapability(Capability<T> c, @Nullable EnumFacing f) {
            if (c != CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY) return super.getCapability(c, f);
            ReboilerTE m = master(this.world, this.pos);
            return CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY.cast(new Side((m == null ? this : m).feed, true));
        }
    }

    /** Condensers only drain */
    public static class CondenserTE extends TileEntity {
        @Override public boolean hasCapability(Capability<?> c, @Nullable EnumFacing f) { return c == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY || super.hasCapability(c, f); }
        @Nullable @Override public <T> T getCapability(Capability<T> c, @Nullable EnumFacing f) {
            if (c != CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY) return super.getCapability(c, f);
            ReboilerTE m = master(this.world, this.pos);
            return CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY.cast(new Side(m == null ? new FluidTank(0) : m.product, false));
        }
    }

    static final class Side implements net.minecraftforge.fluids.capability.IFluidHandler {
        final FluidTank tank; final boolean fill;
        Side(FluidTank tank, boolean fill) { this.tank = tank; this.fill = fill; }
        @Override public net.minecraftforge.fluids.capability.IFluidTankProperties[] getTankProperties() { return this.tank.getTankProperties(); }
        @Override public int fill(FluidStack r, boolean doFill) { return this.fill ? this.tank.fill(r, doFill) : 0; }
        @Nullable @Override public FluidStack drain(FluidStack r, boolean doDrain) { return this.fill ? null : this.tank.drain(r, doDrain); }
        @Nullable @Override public FluidStack drain(int max, boolean doDrain) { return this.fill ? null : this.tank.drain(max, doDrain); }
    }
}
