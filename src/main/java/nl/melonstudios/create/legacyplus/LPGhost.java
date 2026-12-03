package nl.melonstudios.create.legacyplus;

import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.ClickType;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.network.IGuiHandler;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.items.SlotItemHandler;
import nl.melonstudios.create.gui.container.ContainerGhost;
import nl.melonstudios.create.gui.style.CreateGui;
import nl.melonstudios.create.network.CreateLegacyPacketManager;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import javax.annotation.Nullable;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The order screen of the Redstone Requester and the Factory Gauge (Create's RedstoneRequesterScreen /
 * FactoryPanelScreen layout on our own art, tools/gen_create_gui.py gen_legacyplus): 9 ghost slots for the order,
 * scroll on a slot to set its amount (Shift = x10), an address field, and for the gauge the target item + amount.
 * Ghost slots go through vanilla window clicks like Create's GhostItemMenu; amounts and address through LPConfig.
 */
public final class LPGhost {
    public static final int GUI_ID = 7;
    public static final int BG_W = 200, BG_H = 98;

    private LPGhost() { }

    /** CreateGuiHandler delegates id 7 here */
    public static final IGuiHandler HANDLER = new IGuiHandler() {
        @Nullable
        @Override
        public Object getServerGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
            TileEntity te = world.getTileEntity(new BlockPos(x, y, z));
            return te instanceof LPLogistics.OrderTE ? new Menu(player, (LPLogistics.OrderTE) te) : null;
        }

        @Nullable
        @Override
        public Object getClientGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
            Object m = this.getServerGuiElement(id, player, world, x, y, z);
            return m instanceof Menu ? new Screen((Menu) m) : null;
        }
    };

    public static class Menu extends Container {
        public final LPLogistics.OrderTE te;
        final int ghostCount;

        Menu(EntityPlayer player, LPLogistics.OrderTE te) {
            this.te = te;
            int x = (BG_W - ContainerGhost.INV_W) / 2 + 8, y = BG_H + 4 + 18;
            for (int row = 0; row < 3; row++)
                for (int col = 0; col < 9; col++) this.addSlotToContainer(new Slot(player.inventory, col + row * 9 + 9, x + col * 18, y + row * 18));
            for (int i = 0; i < 9; i++) this.addSlotToContainer(new Slot(player.inventory, i, x + i * 18, y + 58));
            for (int i = 0; i < 9; i++) this.addSlotToContainer(new SlotItemHandler(te.ghost, i, 20 + i * 18, 28));
            if (te.hasTarget()) this.addSlotToContainer(new SlotItemHandler(te.ghost, 9, 20, 70));
            this.ghostCount = te.hasTarget() ? 10 : 9;
        }

        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return !this.te.isInvalid() && nl.melonstudios.create.util.ShipSpace.distSq(player, this.te.getPos()) <= 64;
        }

        /** Create's GhostItemMenu: clicking a ghost slot copies one of the held item into it, never takes anything */
        @Override
        public ItemStack slotClick(int slotId, int dragType, ClickType type, EntityPlayer player) {
            if (slotId < 36) return super.slotClick(slotId, dragType, type, player);
            int slot = slotId - 36;
            if (slot >= this.ghostCount || type == ClickType.THROW || type == ClickType.QUICK_CRAFT || type == ClickType.PICKUP_ALL) return ItemStack.EMPTY;
            ItemStack held = type == ClickType.QUICK_MOVE ? ItemStack.EMPTY
                    : type == ClickType.SWAP ? player.inventory.getStackInSlot(dragType) : player.inventory.getItemStack();
            ItemStack in = held.copy();
            if (!in.isEmpty()) in.setCount(1);
            this.te.ghost.setStackInSlot(slot, in);
            if (!in.isEmpty() && type != ClickType.QUICK_MOVE) this.te.counts[slot] = Math.max(1, Math.min(held.getCount(), 9999));
            this.te.markDirty();
            return ItemStack.EMPTY;
        }

        @Override
        public ItemStack transferStackInSlot(EntityPlayer player, int index) {
            if (index >= 36) return ItemStack.EMPTY;
            ItemStack s = this.inventorySlots.get(index).getStack();
            if (s.isEmpty()) return ItemStack.EMPTY;
            for (int i = 0; i < 9; i++) if (this.te.ghost.getStackInSlot(i).isEmpty()) {
                ItemStack c = s.copy(); c.setCount(1);
                this.te.ghost.setStackInSlot(i, c);
                this.te.counts[i] = s.getCount();
                break;
            }
            return ItemStack.EMPTY;
        }

        @Override
        public boolean canMergeSlot(ItemStack stack, Slot slot) { return slot.slotNumber < 36; }

        @Override
        public boolean canDragIntoSlot(Slot slot) { return slot.slotNumber < 36; }

        @Override
        public void onContainerClosed(EntityPlayer player) {
            super.onContainerClosed(player);
            if (!player.world.isRemote && this.te instanceof LPTileBase) ((LPTileBase) this.te).sync();
        }
    }

    @SideOnly(Side.CLIENT)
    public static class Screen extends GuiContainer {
        private final Menu menu;
        private GuiTextField address;

        Screen(Menu menu) {
            super(menu);
            this.menu = menu;
        }

        @Override
        public void initGui() {
            this.xSize = BG_W;
            this.ySize = BG_H + 4 + ContainerGhost.INV_H;
            super.initGui();
            Keyboard.enableRepeatEvents(true);
            int ax = this.menu.te.hasTarget() ? 104 : 46;
            this.address = new GuiTextField(0, this.fontRenderer, this.guiLeft + ax, this.guiTop + 72, 186 - ax, 12);
            this.address.setMaxStringLength(32);
            this.address.setEnableBackgroundDrawing(false);
            this.address.setTextColor(0xFFFFFF);
            this.address.setText(this.menu.te.address);
        }

        @Override
        public void onGuiClosed() {
            super.onGuiClosed();
            Keyboard.enableRepeatEvents(false);
            NBTTagCompound t = new NBTTagCompound();
            t.setIntArray("Counts", this.menu.te.counts.clone());
            t.setString("Address", this.address.getText());
            CreateLegacyPacketManager.sendToServer(LPConfig.PACKET.toBlock(this.menu.te.getPos(), t));
        }

        @Override
        public void drawScreen(int mx, int my, float pt) {
            this.drawDefaultBackground();
            super.drawScreen(mx, my, pt);
            this.renderHoveredToolTip(mx, my);
            Slot s = this.getSlotUnderMouse();
            if (s != null && s.slotNumber >= 36 && !s.getHasStack())
                CreateGui.tooltip(this, Arrays.asList(this.menu.te.hasTarget() && s.slotNumber == 45 ? "Target item" : "Requested item",
                        TextFormatting.GRAY + "Click with an item to set it", TextFormatting.GRAY + "Scroll to change the amount"), mx, my);
        }

        @Override
        protected void drawGuiContainerBackgroundLayer(float pt, int mx, int my) {
            int invX = this.guiLeft + (this.xSize - ContainerGhost.INV_W) / 2, invY = this.guiTop + BG_H + 4;
            CreateGui.blit(CreateGui.PLAYER_INVENTORY, invX, invY, 0, 0, ContainerGhost.INV_W, ContainerGhost.INV_H);
            this.fontRenderer.drawString("Inventory", invX + 8, invY + 6, 0x404040);
            CreateGui.blit(LPClient.SHEET, this.guiLeft, this.guiTop, 0, this.menu.te.hasTarget() ? 100 : 0, BG_W, BG_H);
            String title = this.menu.te.hasTarget() ? "Factory Gauge" : "Redstone Requester";
            this.fontRenderer.drawString(title, this.guiLeft + (BG_W - this.fontRenderer.getStringWidth(title)) / 2, this.guiTop + 3, CreateGui.TITLE);
            this.fontRenderer.drawString(this.menu.te.hasTarget() ? "Ingredients to order" : "Order", this.guiLeft + 20, this.guiTop + 17, CreateGui.LABEL);
            if (this.menu.te.hasTarget()) this.fontRenderer.drawString("Keep", this.guiLeft + 20, this.guiTop + 59, CreateGui.LABEL);
            this.fontRenderer.drawString("To", this.guiLeft + (this.menu.te.hasTarget() ? 104 : 46) - 14, this.guiTop + 72, CreateGui.LABEL);
            this.address.drawTextBox();
            if (this.address.getText().isEmpty() && !this.address.isFocused())
                this.fontRenderer.drawString(TextFormatting.ITALIC + "address", this.address.x, this.address.y, 0x9A9A9A);
        }

        /** Create draws the amount over each ghost item */
        @Override
        protected void drawGuiContainerForegroundLayer(int mx, int my) {
            for (int i = 0; i < this.menu.ghostCount; i++) {
                if (this.menu.te.ghost.getStackInSlot(i).isEmpty()) continue;
                Slot s = this.inventorySlots.getSlot(36 + i);
                String n = String.valueOf(this.menu.te.counts[i]);
                net.minecraft.client.renderer.GlStateManager.disableDepth();
                this.fontRenderer.drawStringWithShadow(n, s.xPos + 17 - this.fontRenderer.getStringWidth(n), s.yPos + 9, 0xFFFFFF);
                net.minecraft.client.renderer.GlStateManager.enableDepth();
            }
        }

        @Override
        public void handleMouseInput() throws IOException {
            super.handleMouseInput();
            int wheel = Mouse.getEventDWheel();
            if (wheel == 0) return;
            Slot s = this.getSlotUnderMouse();
            if (s == null || s.slotNumber < 36 || !s.getHasStack()) return;
            int i = s.slotNumber - 36, step = isShiftKeyDown() ? 10 : 1;
            this.menu.te.counts[i] = Math.max(1, Math.min(i == 9 ? 99999 : 9999, this.menu.te.counts[i] + (wheel > 0 ? step : -step)));
        }

        @Override
        protected void keyTyped(char c, int key) throws IOException {
            if (this.address.isFocused()) {
                if (key == Keyboard.KEY_ESCAPE || key == Keyboard.KEY_RETURN) { this.address.setFocused(false); if (key == Keyboard.KEY_ESCAPE) super.keyTyped(c, key); return; }
                this.address.textboxKeyTyped(c, key);
                return;
            }
            super.keyTyped(c, key);
        }

        @Override
        protected void mouseClicked(int mx, int my, int button) throws IOException {
            this.address.mouseClicked(mx, my, button);
            super.mouseClicked(mx, my, button);
        }

        @Override
        public void updateScreen() {
            super.updateScreen();
            this.address.updateCursorCounter();
        }
    }

    static List<String> none() { return new ArrayList<>(); }
}
