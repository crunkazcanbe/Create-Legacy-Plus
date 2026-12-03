package nl.melonstudios.create.equipment;

import io.netty.buffer.ByteBuf;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityHanging;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.datasync.DataParameter;
import net.minecraft.network.datasync.DataSerializers;
import net.minecraft.network.datasync.EntityDataManager;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.NonNullList;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.registry.IEntityAdditionalSpawnData;
import net.minecraftforge.items.ItemStackHandler;
import nl.melonstudios.create.CreateLegacy;
import nl.melonstudios.create.gui.CreateGuiHandler;
import nl.melonstudios.create.item.ItemWrench;
import nl.melonstudios.create.util.filter.FilterHelper;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;

/**
 * Create's BlueprintEntity (MIT, simibubi/Create), 1x1 section: a blueprint hung on a wall holding a 3x3 recipe and
 * its result. R-click with the recipe set crafts it from your inventory (Sneak: up to a stack); R-click an empty one
 * (or with a wrench) opens the recipe screen. The recipe lives in a holder stack ("Items" = 11 slots: 0-8 grid,
 * 9 result, 10 secondary display; "InferredIcon").
 */
public class EntityBlueprint extends EntityHanging implements IEntityAdditionalSpawnData {
    private static final DataParameter<ItemStack> RECIPE = EntityDataManager.createKey(EntityBlueprint.class, DataSerializers.ITEM_STACK);

    public EntityBlueprint(World world) { super(world); }

    public EntityBlueprint(World world, BlockPos hanging, EnumFacing facing) {
        super(world, hanging);
        this.updateFacingWithBoundingBox(facing);
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataManager.register(RECIPE, new ItemStack(EquipmentInit.CRAFTING_BLUEPRINT));
    }

    /** the holder stack the screen edits (a blueprint item carrying the recipe tag) */
    public ItemStack holder() { return this.dataManager.get(RECIPE); }

    public void setHolder(ItemStack s) {
        this.dataManager.set(RECIPE, s.copy());
        this.dataManager.setDirty(RECIPE);
    }

    public ItemStackHandler items() { return FilterHelper.items(this.holder(), 11); }

    @Override public int getWidthPixels() { return 16; }
    @Override public int getHeightPixels() { return 16; }

    @Override
    public void onBroken(@Nullable Entity breaker) {
        if (!this.world.getGameRules().getBoolean("doEntityDrops")) return;
        this.playSound(SoundEvents.ENTITY_PAINTING_BREAK, 1F, 1F);
        if (breaker instanceof EntityPlayer && ((EntityPlayer) breaker).capabilities.isCreativeMode) return;
        this.entityDropItem(new ItemStack(EquipmentInit.CRAFTING_BLUEPRINT), 0F);
    }

    @Override
    public void playPlaceSound() { this.playSound(SoundEvents.ENTITY_PAINTING_PLACE, 1F, 1F); }

    @Override
    public boolean processInitialInteract(EntityPlayer player, EnumHand hand) {
        if (hand != EnumHand.MAIN_HAND) return false;
        boolean wrench = player.getHeldItem(hand).getItem() instanceof ItemWrench;
        if (this.world.isRemote) return true;
        ItemStackHandler items = this.items();
        if (!wrench && !items.getStackInSlot(9).isEmpty()) {
            this.craft(player, items);
            return true;
        }
        player.openGui(CreateLegacy.MODID, CreateGuiHandler.BLUEPRINT, this.world, this.getEntityId(), 0, 0);
        return true;
    }

    static boolean matches(ItemStack want, ItemStack have) {
        if (have.isEmpty()) return false;
        if (FilterHelper.isFilter(want)) return FilterHelper.test(want, have);
        if (!ItemStack.areItemsEqual(want, have) && !(want.getItem() == have.getItem() && !want.getHasSubtypes())) return false;
        return !want.hasTagCompound() || ItemStack.areItemStackTagsEqual(want, have);
    }

    private static final Container DUMMY = new Container() {
        @Override public boolean canInteractWith(EntityPlayer p) { return false; }
    };

    /** Create's interactAt crafting loop */
    private void craft(EntityPlayer player, ItemStackHandler items) {
        int crafted = 0;
        boolean first = true;
        IRecipe recipe = null;
        ForgeHooks.setCraftingPlayer(player);
        try {
            do {
                Map<Integer, ItemStack> taken = new HashMap<>();
                InventoryCrafting grid = new InventoryCrafting(DUMMY, 3, 3);
                boolean ok = true;
                search:
                for (int i = 0; i < 9; i++) {
                    ItemStack want = items.getStackInSlot(i);
                    if (want.isEmpty()) continue;
                    for (int slot = 0; slot < player.inventory.mainInventory.size(); slot++) {
                        ItemStack have = player.inventory.mainInventory.get(slot);
                        if (!matches(want, have)) continue;
                        ItemStack one = have.splitStack(1);
                        if (taken.containsKey(slot)) taken.get(slot).grow(1);
                        else taken.put(slot, one.copy());
                        grid.setInventorySlotContents(i, one);
                        continue search;
                    }
                    ok = false;
                    break;
                }
                if (ok) {
                    if (recipe == null) recipe = CraftingManager.findMatchingRecipe(grid, this.world);
                    ItemStack result = recipe != null && recipe.matches(grid, this.world) ? recipe.getCraftingResult(grid) : ItemStack.EMPTY;
                    if (result.isEmpty() || result.getCount() + crafted > 64) ok = false;
                    else {
                        crafted += result.getCount();
                        result.onCrafting(this.world, player, result.getCount());
                        FMLCommonHandler.instance().firePlayerCraftingEvent(player, result, grid);
                        NonNullList<ItemStack> remaining = recipe.getRemainingItems(grid);
                        if (first) this.world.playSound(null, player.getPosition(), SoundEvents.ENTITY_ITEM_PICKUP, SoundCategory.PLAYERS, .2F, 1F + this.rand.nextFloat());
                        if (!player.inventory.addItemStackToInventory(result)) player.dropItem(result, false);
                        for (ItemStack r : remaining) if (!r.isEmpty() && !player.inventory.addItemStackToInventory(r)) player.dropItem(r, false);
                        first = false;
                    }
                }
                if (!ok) {
                    for (Map.Entry<Integer, ItemStack> e : taken.entrySet()) {
                        ItemStack in = player.inventory.mainInventory.get(e.getKey());
                        if (in.isEmpty()) player.inventory.mainInventory.set(e.getKey(), e.getValue());
                        else in.grow(e.getValue().getCount());
                    }
                    break;
                }
            } while (player.isSneaking());
        } finally {
            ForgeHooks.setCraftingPlayer(null);
        }
        player.inventoryContainer.detectAndSendChanges();
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound c) {
        super.writeEntityToNBT(c);
        c.setByte("Facing", (byte) this.facingDirection.getHorizontalIndex());
        c.setTag("Recipe", this.holder().writeToNBT(new NBTTagCompound()));
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound c) {
        super.readEntityFromNBT(c);
        this.updateFacingWithBoundingBox(EnumFacing.getHorizontal(c.getByte("Facing")));
        if (c.hasKey("Recipe")) this.setHolder(new ItemStack(c.getCompoundTag("Recipe")));
    }

    @Override
    public void writeSpawnData(ByteBuf buf) {
        buf.writeLong(this.hangingPosition.toLong());
        buf.writeByte(this.facingDirection.getHorizontalIndex());
    }

    @Override
    public void readSpawnData(ByteBuf buf) {
        this.hangingPosition = BlockPos.fromLong(buf.readLong());
        this.updateFacingWithBoundingBox(EnumFacing.getHorizontal(buf.readByte()));
    }
}
