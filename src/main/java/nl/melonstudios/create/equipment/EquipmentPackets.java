package nl.melonstudios.create.equipment;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.PacketBuffer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.network.internal.FMLProxyPacket;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.network.CPacketBase;
import nl.melonstudios.create.network.CreateLegacyPacketManager;
import nl.melonstudios.create.network.SPacketBase;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * The equipment group's packets (Create's ToolboxEquipPacket, ToolboxDisposeAllPacket, ConfigureSymmetryWandPacket,
 * ClipboardEditPacket, ExtendoGripInteractionPacket, SymmetryEffectPacket, PersistentDataPacket). Ids 40+ in
 * CreateLegacyPacketManager.
 */
public final class EquipmentPackets {
    public static final ToolboxEquip TOOLBOX_EQUIP = new ToolboxEquip();
    public static final ToolboxDispose TOOLBOX_DISPOSE = new ToolboxDispose();
    public static final SymmetryConfig SYMMETRY_CONFIG = new SymmetryConfig();
    public static final ClipboardEdit CLIPBOARD_EDIT = new ClipboardEdit();
    public static final ExtendoInteract EXTENDO_INTERACT = new ExtendoInteract();
    public static final ToolboxData TOOLBOX_DATA = new ToolboxData();
    public static final SymmetryEffect SYMMETRY_EFFECT = new SymmetryEffect();

    private static FMLProxyPacket pkt(PacketBuffer b) { return new FMLProxyPacket(b, CreateLegacyPacketManager.CHANNEL); }

    /** client -> server: link a hotbar slot to a toolbox compartment (no pos = unequip) */
    public static class ToolboxEquip extends SPacketBase {
        @Nullable
        @Override
        public FMLProxyPacket handle(PacketBuffer data, EntityPlayerMP player) {
            BlockPos pos = data.readBoolean() ? data.readBlockPos() : null;
            int slot = data.readVarInt(), hotbar = data.readVarInt();
            player.getServerWorld().addScheduledTask(() -> ToolboxHandler.equip(player, pos, slot, hotbar));
            return null;
        }

        public FMLProxyPacket create(@Nullable BlockPos pos, int slot, int hotbar) {
            PacketBuffer b = this.buf();
            b.writeBoolean(pos != null);
            if (pos != null) b.writeBlockPos(pos);
            b.writeVarInt(slot);
            b.writeVarInt(hotbar);
            return pkt(b);
        }
    }

    public static class ToolboxDispose extends SPacketBase {
        @Nullable
        @Override
        public FMLProxyPacket handle(PacketBuffer data, EntityPlayerMP player) {
            BlockPos pos = data.readBlockPos();
            player.getServerWorld().addScheduledTask(() -> ToolboxHandler.disposeAll(player, pos));
            return null;
        }

        public FMLProxyPacket create(BlockPos pos) {
            PacketBuffer b = this.buf();
            b.writeBlockPos(pos);
            return pkt(b);
        }
    }

    /** client -> server: the symmetry screen's mirror type / orientation for the wand in that hand */
    public static class SymmetryConfig extends SPacketBase {
        @Nullable
        @Override
        public FMLProxyPacket handle(PacketBuffer data, EntityPlayerMP player) {
            EnumHand hand = data.readBoolean() ? EnumHand.OFF_HAND : EnumHand.MAIN_HAND;
            int type = data.readVarInt(), orientation = data.readVarInt();
            player.getServerWorld().addScheduledTask(() -> {
                ItemStack wand = player.getHeldItem(hand);
                if (!(wand.getItem() instanceof ItemSymmetryWand)) return;
                SymmetryMirror m = ItemSymmetryWand.mirror(wand);
                m.type = Math.max(0, Math.min(2, type));
                m.orientation = Math.max(0, Math.min(SymmetryMirror.orientationNames(m.type).length - 1, orientation));
                ItemSymmetryWand.save(wand, m);
            });
            return null;
        }

        public FMLProxyPacket create(EnumHand hand, int type, int orientation) {
            PacketBuffer b = this.buf();
            b.writeBoolean(hand == EnumHand.OFF_HAND);
            b.writeVarInt(type);
            b.writeVarInt(orientation);
            return pkt(b);
        }
    }

    /** client -> server: edited clipboard pages, for the held clipboard (hotbar slot) or a placed one (pos) */
    public static class ClipboardEdit extends SPacketBase {
        @Nullable
        @Override
        public FMLProxyPacket handle(PacketBuffer data, EntityPlayerMP player) throws Exception {
            int slot = data.readVarInt();
            BlockPos pos = data.readBoolean() ? data.readBlockPos() : null;
            NBTTagCompound tag = data.readCompoundTag();
            player.getServerWorld().addScheduledTask(() -> {
                NBTTagList pages = tag == null ? new NBTTagList() : tag.getTagList("Pages", 10);
                while (pages.tagCount() > ItemClipboard.MAX_PAGES) pages.removeTag(pages.tagCount() - 1);
                int previous = tag == null ? 0 : tag.getInteger("PreviousPage");
                if (pos != null) {
                    if (nl.melonstudios.create.util.ShipSpace.distSq(player, pos) > 64) return;
                    TileEntity te = player.world.getTileEntity(pos);
                    if (!(te instanceof TileEntityClipboard)) return;
                    ItemStack s = ((TileEntityClipboard) te).item.isEmpty() ? new ItemStack(EquipmentInit.CLIPBOARD) : ((TileEntityClipboard) te).item.copy();
                    apply(s, pages, previous);
                    ((TileEntityClipboard) te).setItem(s);
                    return;
                }
                if (slot < 0 || slot > 8) return;
                ItemStack s = player.inventory.getStackInSlot(slot);
                if (s.getItem() instanceof ItemClipboard) apply(s, pages, previous);
            });
            return null;
        }

        private static void apply(ItemStack s, NBTTagList pages, int previous) {
            if (!s.hasTagCompound()) s.setTagCompound(new NBTTagCompound());
            s.getTagCompound().setTag("Pages", pages);
            s.getTagCompound().setInteger("PreviousPage", previous);
        }

        public FMLProxyPacket create(int slot, @Nullable BlockPos pos, NBTTagCompound pages) {
            PacketBuffer b = this.buf();
            b.writeVarInt(slot);
            b.writeBoolean(pos != null);
            if (pos != null) b.writeBlockPos(pos);
            b.writeCompoundTag(pages);
            return pkt(b);
        }
    }

    /** client -> server: attack / use an entity beyond vanilla's 6-block server check, while holding an extendo grip */
    public static class ExtendoInteract extends SPacketBase {
        @Nullable
        @Override
        public FMLProxyPacket handle(PacketBuffer data, EntityPlayerMP player) {
            int id = data.readVarInt();
            int action = data.readByte();
            player.getServerWorld().addScheduledTask(() -> {
                Entity target = player.world.getEntityByID(id);
                if (target == null || !ItemExtendoGrip.isHolding(player)) return;
                double reach = player.interactionManager.getBlockReachDistance() + 2;
                if (player.getDistanceSq(target) > reach * reach) return;
                player.markPlayerActive();
                if (action == 0) player.attackTargetEntityWithCurrentItem(target);
                else player.interactOn(target, action == 2 ? EnumHand.OFF_HAND : EnumHand.MAIN_HAND);
            });
            return null;
        }

        /** action 0 attack, 1 main hand use, 2 off hand use */
        public FMLProxyPacket create(Entity target, int action) {
            PacketBuffer b = this.buf();
            b.writeVarInt(target.getEntityId());
            b.writeByte(action);
            return pkt(b);
        }
    }

    /** server -> client: the player's toolbox links ("CreateToolboxData") */
    public static class ToolboxData extends CPacketBase {
        @SideOnly(Side.CLIENT)
        @Nullable
        @Override
        public FMLProxyPacket handle(PacketBuffer data) throws Exception {
            NBTTagCompound tag = data.readCompoundTag();
            net.minecraft.client.Minecraft.getMinecraft().addScheduledTask(() -> {
                if (net.minecraft.client.Minecraft.getMinecraft().player != null && tag != null)
                    net.minecraft.client.Minecraft.getMinecraft().player.getEntityData().setTag(ToolboxHandler.KEY, tag);
            });
            return null;
        }

        public FMLProxyPacket create(NBTTagCompound tag) {
            PacketBuffer b = this.buf();
            b.writeCompoundTag(tag);
            return pkt(b);
        }
    }

    /** server -> client: Create's SymmetryEffectPacket (particle lines from the mirror to each placed copy) */
    public static class SymmetryEffect extends CPacketBase {
        @SideOnly(Side.CLIENT)
        @Nullable
        @Override
        public FMLProxyPacket handle(PacketBuffer data) {
            BlockPos mirror = data.readBlockPos();
            int n = data.readVarInt();
            List<BlockPos> targets = new ArrayList<>();
            for (int i = 0; i < n; i++) targets.add(data.readBlockPos());
            net.minecraft.client.Minecraft.getMinecraft().addScheduledTask(() -> {
                for (BlockPos t : targets) EquipmentClient.symmetryEffect(mirror, t);
            });
            return null;
        }

        public FMLProxyPacket create(BlockPos mirror, List<BlockPos> targets) {
            PacketBuffer b = this.buf();
            b.writeBlockPos(mirror);
            b.writeVarInt(targets.size());
            for (BlockPos t : targets) b.writeBlockPos(t);
            return pkt(b);
        }
    }

    private EquipmentPackets() { }
}
