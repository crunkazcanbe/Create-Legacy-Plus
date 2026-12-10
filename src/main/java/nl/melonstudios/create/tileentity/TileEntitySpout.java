package nl.melonstudios.create.tileentity;

import com.melonstudios.melonlib.network.TrackedByteBuf;
import com.melonstudios.melonlib.recipe.FluidIngredient;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** Spout (Create): fills the item on the depot/belt two blocks below with the fluid in its tank */
public class TileEntitySpout extends TileEntityOptimizedBase implements nl.melonstudios.create.tileentity.marker.IHaltBeltContents {
	public static final int FILLING_TIME = 20;
	public int processingTicks = -1;
	public final FluidTank tank = new FluidTank(1000);

	public TileEntitySpout() {
		this.tank.setTileEntity(this);
		this.setTickRateLazy(20);
	}

	@Override
	public void tick() {
		if (this.processingTicks >= 0) this.processingTicks--;
		if (this.world.isRemote) {   // Create FluidFX: drops along the stream, a splash when it hits the item
			FluidStack fs = this.tank.getFluid();
			if (fs != null && this.processingTicks >= 5) nl.melonstudios.create.client.FluidFX.drip(new net.minecraft.util.math.Vec3d(this.pos.getX() + 0.5, this.pos.getY() - 0.2, this.pos.getZ() + 0.5), fs);
			if (fs != null && this.processingTicks == 5) nl.melonstudios.create.client.FluidFX.splash(new net.minecraft.util.math.Vec3d(this.pos.getX() + 0.5, this.pos.getY() - 1.1, this.pos.getZ() + 0.5), fs, 10);
			return;
		}
		nl.melonstudios.create.tileentity.marker.IDepot depot = nl.melonstudios.create.tileentity.marker.IDepot.get(this.world, this.pos.down(2));
		if (depot == null) { if (this.processingTicks >= 0) { this.processingTicks = -1; this.sync(); } return; }
		net.minecraft.item.ItemStack item = depot.getPresentedItem();
		if (this.processingTicks == -1) {
			if (fillAmount(item, this.tank.getFluid()) > 0) {           // start pouring
				this.processingTicks = FILLING_TIME;
				this.world.playSound(null, this.pos, nl.melonstudios.create.init.SoundInit.spouting, net.minecraft.util.SoundCategory.BLOCKS, 0.75F, 0.9F + 0.2F * this.world.rand.nextFloat());
				this.sync();
			}
			return;
		}
		if (this.processingTicks == 5) {                                // the stream reaches the item
			net.minecraft.item.ItemStack out = this.fill(item);
			if (!out.isEmpty()) depot.decreasePresentedAndAddOutput(out);
			this.sync();
		}
	}

	/** Create Legacy+ hook (add-ons, e.g. Enchantment Industry Legacy): extra spout fillings, asked before Create's own */
	public interface FillHook {
		/** fluid this item takes from this fluid (0 = not handled by this hook) */
		int amount(net.minecraft.item.ItemStack item, net.minecraftforge.fluids.FluidStack fluid);
		/** the filled single item; the spout then drains amount() */
		net.minecraft.item.ItemStack fill(net.minecraft.item.ItemStack item, net.minecraftforge.fluids.FluidStack fluid);
	}
	public static final java.util.List<FillHook> FILL_HOOKS = new java.util.ArrayList<>();

	/** how much this item takes to fill, from this fluid (0 = can't) */
	public static int fillAmount(net.minecraft.item.ItemStack item, @javax.annotation.Nullable net.minecraftforge.fluids.FluidStack fluid) {
		if (item.isEmpty() || fluid == null || fluid.amount <= 0) return 0;
		for (FillHook h : FILL_HOOKS) { int a = h.amount(item, fluid); if (a > 0) return a <= fluid.amount ? a : 0; }
		int recipe = nl.melonstudios.create.legacyplus.LPInit.fillAmount(item, fluid);   // Create's filling recipes (tea, honeyed apple...)
		if (recipe > 0) return recipe;
		if (item.getItem() == net.minecraft.init.Items.GLASS_BOTTLE)                   // water / potion bottles, like Create
			return (fluid.getFluid() == net.minecraftforge.fluids.FluidRegistry.WATER || fluid.getFluid() == nl.melonstudios.create.init.FluidInit.potion()) && fluid.amount >= 250 ? 250 : 0;
		net.minecraft.item.ItemStack one = item.copy(); one.setCount(1);
		net.minecraftforge.fluids.capability.IFluidHandlerItem h = net.minecraftforge.fluids.FluidUtil.getFluidHandler(one);
		if (h == null) return 0;
		return h.fill(fluid.copy(), false);
	}

	private net.minecraft.item.ItemStack fill(net.minecraft.item.ItemStack item) {
		net.minecraftforge.fluids.FluidStack fluid = this.tank.getFluid();
		int need = fillAmount(item, fluid);
		if (need <= 0) return net.minecraft.item.ItemStack.EMPTY;
		for (FillHook h : FILL_HOOKS) {
			if (h.amount(item, fluid) <= 0) continue;
			net.minecraft.item.ItemStack one = item.copy(); one.setCount(1);
			net.minecraft.item.ItemStack out = h.fill(one, fluid.copy());
			if (!out.isEmpty()) this.tank.drainInternal(need, true);
			return out;
		}
		net.minecraft.item.ItemStack recipe = nl.melonstudios.create.legacyplus.LPInit.fillResult(item, fluid);
		if (!recipe.isEmpty()) { this.tank.drainInternal(need, true); return recipe; }
		if (item.getItem() == net.minecraft.init.Items.GLASS_BOTTLE) {
			net.minecraftforge.fluids.FluidStack drawn = this.tank.drainInternal(250, true);
			if (drawn != null && drawn.getFluid() == nl.melonstudios.create.init.FluidInit.potion())
				return nl.melonstudios.create.init.FluidInit.PotionFluid.bottleOf(drawn);
			return net.minecraft.potion.PotionUtils.addPotionToItemStack(new net.minecraft.item.ItemStack(net.minecraft.init.Items.POTIONITEM), net.minecraft.init.PotionTypes.WATER);
		}
		net.minecraft.item.ItemStack one = item.copy(); one.setCount(1);
		net.minecraftforge.fluids.capability.IFluidHandlerItem h = net.minecraftforge.fluids.FluidUtil.getFluidHandler(one);
		if (h == null) return net.minecraft.item.ItemStack.EMPTY;
		net.minecraftforge.fluids.FluidStack offer = fluid.copy(); offer.amount = need;
		int done = h.fill(offer, true);
		this.tank.drainInternal(done, true);
		return h.getContainer();
	}

	/** belts wait under the spout while the item can still be filled */
	@Override
	public boolean shouldHaltItem(net.minecraft.item.ItemStack stack) { return fillAmount(stack, this.tank.getFluid()) > 0 || this.processingTicks >= 0; }

	@Override
	public boolean hasCapability(net.minecraftforge.common.capabilities.Capability<?> cap, @javax.annotation.Nullable net.minecraft.util.EnumFacing f) {
		return cap == net.minecraftforge.fluids.capability.CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY || super.hasCapability(cap, f);
	}

	@Override
	public <T> T getCapability(net.minecraftforge.common.capabilities.Capability<T> cap, @javax.annotation.Nullable net.minecraft.util.EnumFacing f) {
		if (cap == net.minecraftforge.fluids.capability.CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY)
			return net.minecraftforge.fluids.capability.CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY.cast(this.tank);
		return super.getCapability(cap, f);
	}
	@Override
	public void tickLazy() {
		if (!this.world.isRemote) this.sync();                       // keep the client's fluid level fresh
	}

	@Override
	public void readFromNBT(NBTTagCompound compound) {
		super.readFromNBT(compound);

		this.tank.readFromNBT(compound.getCompoundTag("Tank"));
	}

	@Override
	public NBTTagCompound writeToNBT(NBTTagCompound compound) {
		super.writeToNBT(compound);

		compound.setTag("Tank", this.tank.writeToNBT(new NBTTagCompound()));

		return compound;
	}

	@Override
	public void writePacket(TrackedByteBuf buf) throws IOException {
		buf.writeInt(this.processingTicks);
		{
			FluidStack tank = this.tank.getFluid();
			if (tank != null) {
				buf.writeBoolean(true);
				String id = FluidRegistry.getFluidName(tank.getFluid());
				int amount = tank.amount;
				NBTTagCompound tag = tank.tag;
				buf.writeInt(id.length());
				buf.internal().writeCharSequence(id, StandardCharsets.UTF_8);
				buf.append(id.length());
				buf.writeInt(amount);
				if (tag != null) {
					buf.writeBoolean(true);
					ByteBuf temp = Unpooled.buffer();
					new PacketBuffer(temp).writeCompoundTag(tag);
					buf.writeBytes(temp);
				} else {
					buf.writeBoolean(false);
				}
			} else buf.writeBoolean(false);
		}
	}
	@Override
	public void readPacket(ByteBuf buf) throws IOException {
		this.processingTicks = buf.readInt();
		{
			FluidStack tank;
			if (buf.readBoolean()) {
				int len = buf.readInt();
				String id = buf.readCharSequence(len, StandardCharsets.UTF_8).toString();
				int amount = buf.readInt();
				NBTTagCompound nbt = buf.readBoolean() ? new PacketBuffer(buf).readCompoundTag() : null;
				tank = new FluidStack(FluidRegistry.getFluid(id), amount, nbt);
			} else tank = null;
			this.tank.setFluid(tank);
		}
	}
}
