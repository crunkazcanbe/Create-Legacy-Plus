package nl.melonstudios.create.equipment;

import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItemFrame;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumHand;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.client.event.MouseEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.client.registry.RenderingRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.network.CreateLegacyPacketManager;
import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Client side of the equipment group: renderers, the toolbelt key, Create's RemainingAirOverlay, the symmetry mirror
 * in the world (SymmetryHandler), diving boots for the local player, extendo grip long-range picking
 * (ExtendoGripItem.dontMissEntitiesWhenYouHaveHighReachDistance) and the blueprint overlay. MIT, simibubi/Create.
 */
@SideOnly(Side.CLIENT)
@Mod.EventBusSubscriber(modid = "create", value = Side.CLIENT)
public final class EquipmentClient {
    /** Create's AllKeys.TOOLBELT (default Left Alt) */
    public static KeyBinding TOOLBELT;
    private static ModelBacktank backtank;
    private static int ticks;

    static void registerEntityRenderers() {
        RenderingRegistry.registerEntityRenderingHandler(EntityPotatoProjectile.class, RenderPotatoProjectile::new);
        RenderingRegistry.registerEntityRenderingHandler(EntityBlueprint.class, RenderBlueprint::new);
        ClientRegistry.bindTileEntitySpecialRenderer(TileEntityBacktank.class, new TESRBacktank());
        TOOLBELT = new KeyBinding("key.create.toolbelt", Keyboard.KEY_LMENU, "key.categories.create");
        ClientRegistry.registerKeyBinding(TOOLBELT);
    }

    /** Create's BacktankArmorLayer: the tank as a box on the back plus shoulder straps */
    public static ModelBiped backtankModel(ModelBiped def) {
        if (backtank == null) backtank = new ModelBacktank();
        return backtank;
    }

    public static class ModelBacktank extends ModelBiped {
        public ModelBacktank() {
            super(0.6F, 0F, 64, 32);
            ModelRenderer tank = new ModelRenderer(this, 32, 0);
            tank.addBox(-4F, 1F, 2.6F, 8, 10, 4);
            this.bipedBody.addChild(tank);
        }
    }

    // ---------------- screens ----------------

    public static void openSymmetryWand(EnumHand hand) { Minecraft.getMinecraft().displayGuiScreen(new GuiSymmetryWand(hand)); }

    public static void openClipboard(ItemStack stack, @Nullable BlockPos pos, int slot) {
        Minecraft.getMinecraft().displayGuiScreen(new GuiClipboard(stack, pos, slot));
    }

    // ---------------- ticking: toolbelt key, symmetry particles ----------------

    @SubscribeEvent
    public static void clientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.world == null || mc.player == null || mc.isGamePaused()) return;
        ticks++;
        if (TOOLBELT != null && TOOLBELT.isPressed() && mc.currentScreen == null) openToolbelt(mc);
        if (ticks % 10 == 0)
            for (int i = 0; i < 9; i++) {
                ItemStack s = mc.player.inventory.getStackInSlot(i);
                if (!(s.getItem() instanceof ItemSymmetryWand) || !ItemSymmetryWand.isEnabled(s)) continue;
                BlockPos p = ItemSymmetryWand.mirror(s).pos;
                mc.world.spawnParticle(EnumParticleTypes.END_ROD, p.getX() + .5 + (mc.world.rand.nextDouble() - .5) * .3, p.getY() + .25,
                        p.getZ() + .5 + (mc.world.rand.nextDouble() - .5) * .3, 0, mc.world.rand.nextDouble() / 8, 0);
            }
    }

    /** Create's ToolboxHandlerClient.onKeyInput */
    private static void openToolbelt(Minecraft mc) {
        EntityPlayerSP p = mc.player;
        List<TileEntityToolbox> boxes = nearbyToolboxes(mc, p);
        String key = String.valueOf(p.inventory.currentItem);
        net.minecraft.nbt.NBTTagCompound data = p.getEntityData().getCompoundTag(ToolboxHandler.KEY);
        if (data.hasKey(key)) {
            BlockPos linked = net.minecraft.nbt.NBTUtil.getPosFromTag(data.getCompoundTag(key).getCompoundTag("Pos"));
            for (TileEntityToolbox box : boxes)
                if (box.getPos().equals(linked)) {
                    mc.displayGuiScreen(new GuiToolboxRadial(boxes, GuiToolboxRadial.State.SELECT_ITEM_UNEQUIP, box));
                    return;
                }
            mc.displayGuiScreen(new GuiToolboxRadial(boxes, GuiToolboxRadial.State.DETACH, null));
            return;
        }
        if (boxes.isEmpty()) {
            p.sendStatusMessage(new TextComponentString(TextFormatting.GRAY + "No Toolboxes nearby"), true);
            return;
        }
        if (boxes.size() == 1) mc.displayGuiScreen(new GuiToolboxRadial(boxes, GuiToolboxRadial.State.SELECT_ITEM, boxes.get(0)));
        else mc.displayGuiScreen(new GuiToolboxRadial(boxes, GuiToolboxRadial.State.SELECT_BOX, null));
    }

    /** Create's ToolboxHandler.getNearest: up to 8 loaded toolboxes within range, nearest first */
    static List<TileEntityToolbox> nearbyToolboxes(Minecraft mc, EntityPlayer p) {
        List<TileEntityToolbox> l = new ArrayList<>();
        for (TileEntity te : mc.world.loadedTileEntityList)
            if (te instanceof TileEntityToolbox && !te.isInvalid() && ToolboxHandler.distanceSq(p, te.getPos()) < ToolboxHandler.RANGE * ToolboxHandler.RANGE)
                l.add((TileEntityToolbox) te);
        l.sort((a, b) -> Double.compare(ToolboxHandler.distanceSq(p, a.getPos()), ToolboxHandler.distanceSq(p, b.getPos())));
        return l.size() > 8 ? new ArrayList<>(l.subList(0, 8)) : l;
    }

    // ---------------- diving boots (the local player moves client-side) ----------------

    @SubscribeEvent
    public static void localPlayerBoots(LivingEvent.LivingUpdateEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (event.getEntityLiving() != mc.player || mc.player == null) return;
        EquipmentEvents.heavyBoots(mc.player, mc.player.movementInput != null && mc.player.movementInput.jump);
    }

    // ---------------- backtank air overlay (Create's RemainingAirOverlay) ----------------

    @SubscribeEvent
    public static void airOverlay(RenderGameOverlayEvent.Pre event) {
        if (event.getType() != RenderGameOverlayEvent.ElementType.AIR) return;
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayerSP p = mc.player;
        if (p == null || !EquipmentEvents.wearsHelmet(p)) return;
        boolean lava = p.isInLava();
        if (!p.isInsideOfMaterial(Material.WATER) && !lava) return;
        if (lava && !EquipmentEvents.wearsNetheriteSet(p)) return;
        List<ItemStack> tanks = AirUtil.getAllWithAir(p);
        if (tanks.isEmpty()) return;
        event.setCanceled(true);
        int air = 0;
        for (ItemStack t : tanks) air += AirUtil.getAir(t);
        ScaledResolution res = event.getResolution();
        ItemStack shown = tanks.get(0);
        int x = res.getScaledWidth() / 2 + 90, y = res.getScaledHeight() - 53 + (((ItemBacktank) shown.getItem()).netherite ? 9 : 0);
        RenderHelper.enableGUIStandardItemLighting();
        mc.getRenderItem().renderItemAndEffectIntoGUI(shown, x, y);
        RenderHelper.disableStandardItemLighting();
        int secs = Math.max(0, air - 1);
        String text = secs / 60 + ":" + (secs % 60 < 10 ? "0" : "") + secs % 60;
        int color = 0xFFFFFF;
        if (air < 60 && air % 2 == 0) {
            float f = Math.max(air / 60F, .25F);
            color = 0xFF << 16 | (int) (0xFF * f) << 8 | (int) (0xFF * f);   // Create: mix towards red
        }
        mc.fontRenderer.drawStringWithShadow(text, x + 16, y + 5, color);
        GlStateManager.color(1, 1, 1, 1);
    }

    /** Create's netherite diving helmet: improved vision in lava */
    @SubscribeEvent
    public static void lavaVision(net.minecraftforge.client.event.EntityViewRenderEvent.FogDensity event) {
        if (event.getState().getMaterial() != Material.LAVA || !(event.getEntity() instanceof EntityLivingBase)) return;
        ItemStack head = ((EntityLivingBase) event.getEntity()).getItemStackFromSlot(net.minecraft.inventory.EntityEquipmentSlot.HEAD);
        if (!(head.getItem() instanceof ItemDivingArmor) || !((ItemDivingArmor) head.getItem()).netherite) return;
        event.setDensity(0.15F);
        event.setCanceled(true);
    }

    // ---------------- extendo grip: pick entities past 3 blocks ----------------

    @SubscribeEvent
    public static void extendoPick(MouseEvent event) {
        if (!event.isButtonstate() || event.getButton() != 0 && event.getButton() != 1) return;
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayerSP p = mc.player;
        if (p == null || mc.world == null || mc.currentScreen != null || !ItemExtendoGrip.isHolding(p)) return;
        if (mc.objectMouseOver != null && mc.objectMouseOver.typeOfHit == RayTraceResult.Type.BLOCK) return;
        double reach = mc.playerController.getBlockReachDistance();
        Vec3d eye = p.getPositionEyes(1F), look = p.getLook(1F), end = eye.add(look.scale(reach));
        Entity best = null;
        Vec3d bestHit = null;
        double bestD = reach * reach;
        for (Entity e : mc.world.getEntitiesInAABBexcluding(p, p.getEntityBoundingBox().expand(look.x * reach, look.y * reach, look.z * reach).grow(1),
                e -> e != null && e.canBeCollidedWith() && !(e instanceof EntityPlayer && ((EntityPlayer) e).isSpectator()))) {
            AxisAlignedBB bb = e.getEntityBoundingBox().grow(e.getCollisionBorderSize());
            RayTraceResult r = bb.calculateIntercept(eye, end);
            if (bb.contains(eye)) { best = e; bestHit = eye; break; }
            if (r == null) continue;
            double d = eye.squareDistanceTo(r.hitVec);
            if (d < bestD) { bestD = d; best = e; bestHit = r.hitVec; }
        }
        if (best == null) return;
        mc.objectMouseOver = new RayTraceResult(best, bestHit);
        if (best instanceof EntityLivingBase || best instanceof EntityItemFrame) mc.pointedEntity = best;
    }

    /** Create's notifyServerOfLongRangeAttacks / Interactions: the server ignores entity clicks past 6 blocks */
    private static boolean uncaught(EntityPlayer p, Entity target) {
        return p.world.isRemote && p.getDistanceSq(target) >= 36 && ItemExtendoGrip.isHolding(p);
    }

    @SubscribeEvent
    public static void extendoAttack(AttackEntityEvent event) {
        if (uncaught(event.getEntityPlayer(), event.getTarget()))
            CreateLegacyPacketManager.sendToServer(EquipmentPackets.EXTENDO_INTERACT.create(event.getTarget(), 0));
    }

    @SubscribeEvent
    public static void extendoInteract(PlayerInteractEvent.EntityInteract event) {
        if (uncaught(event.getEntityPlayer(), event.getTarget()))
            CreateLegacyPacketManager.sendToServer(EquipmentPackets.EXTENDO_INTERACT.create(event.getTarget(), event.getHand() == EnumHand.OFF_HAND ? 2 : 1));
    }

    // ---------------- symmetry mirror in the world (Create's SymmetryHandler.onRenderWorld) ----------------

    @SubscribeEvent
    public static void renderMirrors(RenderWorldLastEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null) return;
        Entity view = mc.getRenderViewEntity();
        if (view == null) return;
        float pt = event.getPartialTicks();
        double vx = view.lastTickPosX + (view.posX - view.lastTickPosX) * pt, vy = view.lastTickPosY + (view.posY - view.lastTickPosY) * pt,
                vz = view.lastTickPosZ + (view.posZ - view.lastTickPosZ) * pt;
        for (int i = 0; i < 9; i++) {
            ItemStack s = mc.player.inventory.getStackInSlot(i);
            if (!(s.getItem() instanceof ItemSymmetryWand) || !ItemSymmetryWand.isEnabled(s)) continue;
            SymmetryMirror m = ItemSymmetryWand.mirror(s);
            float bob = MathHelper.sin((ticks + pt) / 16F) / 5F;
            double cx = m.pos.getX() + .5 - vx, cy = m.pos.getY() + .5 + bob - vy, cz = m.pos.getZ() + .5 - vz;
            GlStateManager.pushMatrix();
            GlStateManager.translate(cx, cy, cz);
            GlStateManager.disableTexture2D();
            GlStateManager.disableLighting();
            GlStateManager.disableCull();
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                    GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
            GlStateManager.depthMask(false);
            if (m.type == SymmetryMirror.PLANE) plane(m.orientation == 0 ? 0 : 90);
            else if (m.type == SymmetryMirror.CROSS) {
                plane(m.orientation == 0 ? 0 : 45);
                plane(m.orientation == 0 ? 90 : 135);
            } else {
                for (int a = 0; a < 180; a += 45) plane(a);
            }
            GlStateManager.depthMask(true);
            GlStateManager.enableCull();
            GlStateManager.enableTexture2D();
            GlStateManager.disableBlend();
            GlStateManager.popMatrix();
        }
    }

    /** a translucent vertical 3x2 pane through the mirror block, rotated yaw degrees about Y (0 = XY plane) */
    private static void plane(float yaw) {
        GlStateManager.pushMatrix();
        GlStateManager.rotate(yaw, 0, 1, 0);
        Tessellator t = Tessellator.getInstance();
        BufferBuilder b = t.getBuffer();
        double w = 1.5, h = 1;
        b.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        b.pos(-w, -h, 0).color(.55F, .85F, 1F, .22F).endVertex();
        b.pos(w, -h, 0).color(.55F, .85F, 1F, .22F).endVertex();
        b.pos(w, h, 0).color(.75F, .95F, 1F, .32F).endVertex();
        b.pos(-w, h, 0).color(.75F, .95F, 1F, .32F).endVertex();
        t.draw();
        b.begin(GL11.GL_LINE_LOOP, DefaultVertexFormats.POSITION_COLOR);
        b.pos(-w, -h, 0).color(.85F, 1F, 1F, .8F).endVertex();
        b.pos(w, -h, 0).color(.85F, 1F, 1F, .8F).endVertex();
        b.pos(w, h, 0).color(.85F, 1F, 1F, .8F).endVertex();
        b.pos(-w, h, 0).color(.85F, 1F, 1F, .8F).endVertex();
        t.draw();
        GlStateManager.popMatrix();
    }

    /** Create's SymmetryHandler.drawEffect: a dust line from the mirror to each mirrored block */
    public static void symmetryEffect(BlockPos from, BlockPos to) {
        net.minecraft.world.World w = Minecraft.getMinecraft().world;
        if (w == null) return;
        Vec3d start = new Vec3d(from).addVector(.5, .5, .5), end = new Vec3d(to).addVector(.5, .5, .5), diff = end.subtract(start);
        if (diff.lengthSquared() < 1e-4) return;
        Vec3d step = diff.normalize().scale(.8);
        int steps = (int) (diff.lengthVector() / .8);
        for (int i = 3; i < steps - 1; i++) {
            Vec3d p = start.add(step.scale(i));
            w.spawnParticle(EnumParticleTypes.REDSTONE, p.x, p.y, p.z, 1, 1, 1);
        }
        Vec3d a = start.add(step.scale(2)), b = start.add(step.scale(steps));
        w.spawnParticle(EnumParticleTypes.END_ROD, a.x, a.y, a.z, 0, w.rand.nextDouble() / 32, 0);
        w.spawnParticle(EnumParticleTypes.END_ROD, b.x, b.y, b.z, 0, w.rand.nextDouble() / 32, 0);
    }

    // ---------------- blueprint overlay (Create's BlueprintOverlayRenderer, simplified) ----------------

    @SubscribeEvent
    public static void blueprintOverlay(RenderGameOverlayEvent.Post event) {
        if (event.getType() != RenderGameOverlayEvent.ElementType.HOTBAR) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.currentScreen != null || mc.objectMouseOver == null || !(mc.objectMouseOver.entityHit instanceof EntityBlueprint)) return;
        net.minecraftforge.items.ItemStackHandler items = ((EntityBlueprint) mc.objectMouseOver.entityHit).items();
        ItemStack result = items.getStackInSlot(9);
        if (result.isEmpty()) return;
        // ingredients merged by kind, each with what the inventory can cover
        List<ItemStack> need = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            ItemStack want = items.getStackInSlot(i);
            if (want.isEmpty()) continue;
            boolean merged = false;
            for (ItemStack n : need)
                if (ItemStack.areItemsEqual(n, want) && ItemStack.areItemStackTagsEqual(n, want)) { n.grow(1); merged = true; break; }
            if (!merged) { ItemStack c = want.copy(); c.setCount(1); need.add(c); }
        }
        ScaledResolution res = event.getResolution();
        int w = need.size() * 18 + 30, x = res.getScaledWidth() / 2 - w / 2, y = res.getScaledHeight() - 66;
        RenderHelper.enableGUIStandardItemLighting();
        for (ItemStack n : need) {
            int have = 0;
            for (ItemStack s : mc.player.inventory.mainInventory) if (EntityBlueprint.matches(n, s)) have += s.getCount();
            net.minecraft.client.gui.Gui.drawRect(x, y, x + 18, y + 18, have >= n.getCount() ? 0x8030C030 : 0x80C03030);
            mc.getRenderItem().renderItemAndEffectIntoGUI(n, x + 1, y + 1);
            mc.getRenderItem().renderItemOverlayIntoGUI(mc.fontRenderer, n, x + 1, y + 1, n.getCount() > 1 ? String.valueOf(n.getCount()) : null);
            x += 18;
        }
        mc.fontRenderer.drawStringWithShadow("→", x + 3, y + 5, 0xFFFFFF);
        mc.getRenderItem().renderItemAndEffectIntoGUI(result, x + 13, y + 1);
        mc.getRenderItem().renderItemOverlayIntoGUI(mc.fontRenderer, result, x + 13, y + 1, null);
        RenderHelper.disableStandardItemLighting();
        GlStateManager.color(1, 1, 1, 1);
    }

    private EquipmentClient() { }
}
