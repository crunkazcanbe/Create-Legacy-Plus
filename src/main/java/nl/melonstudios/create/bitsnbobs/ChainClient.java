package nl.melonstudios.create.bitsnbobs;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import nl.melonstudios.create.init.ItemInit;
import nl.melonstudios.create.network.CreateLegacyPacketManager;
import nl.melonstudios.create.tileentity.TileEntityCogwheel;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Client side of chain drive placing: click cogs one after another with a chain / belt / rope, click the first one
 * again to close the loop; click the last one again to undo it, sneak-click to cancel. Sneak + wrench on a chain (or
 * on one of its cogs) takes it off. Based on Create: Bits 'n' Bobs by Industrialists of Create (MIT):
 * CogwheelChainPlacementInteraction, CogwheelChainPlacementEffect and CogwheelChainInteractionHandler.
 */
@Mod.EventBusSubscriber(value = Side.CLIENT, modid = "create")
public final class ChainClient {
    private ChainClient() { }

    @SubscribeEvent
    public static void models(net.minecraftforge.client.event.ModelRegistryEvent event) {
        for (net.minecraft.item.Item i : BnbInit.items())
            if (i != net.minecraft.item.Item.getItemFromBlock(BnbInit.TILES)) nl.melonstudios.create.CreateLegacy.proxy.setItemModel(i);
        net.minecraftforge.fml.client.registry.ClientRegistry.bindTileEntitySpecialRenderer(BlockFlangedCog.TE.class, new FlangedRenderer());
        net.minecraftforge.fml.client.registry.ClientRegistry.bindTileEntitySpecialRenderer(ChainPulley.TE.class, new ChainPulley.Renderer());
        net.minecraftforge.fml.client.registry.ClientRegistry.bindTileEntitySpecialRenderer(EncasedFlangedCog.TE.class, new EncasedFlangedCog.Renderer());
        net.minecraftforge.fml.client.registry.ClientRegistry.bindTileEntitySpecialRenderer(Gigantic.TE.class, new Gigantic.Renderer());
        net.minecraftforge.fml.client.registry.ClientRegistry.bindTileEntitySpecialRenderer(FlywheelBearing.TE.class, new nl.melonstudios.create.tesr.actor.TESRBearing());
        net.minecraftforge.fml.client.registry.ClientRegistry.bindTileEntitySpecialRenderer(Throttle.TE.class, new Throttle.Renderer());
        net.minecraftforge.fml.client.registry.ClientRegistry.bindTileEntitySpecialRenderer(Lights.TE.class, new Lights.HeadlampRenderer());
        net.minecraftforge.fml.client.registry.ClientRegistry.bindTileEntitySpecialRenderer(Nixie.TE.class, new Nixie.Renderer());
        net.minecraftforge.fml.client.registry.ClientRegistry.bindTileEntitySpecialRenderer(Struts.TE.class, new Struts.Renderer());
        net.minecraftforge.fml.client.registry.RenderingRegistry.registerEntityRenderingHandler(Carriage.EntityCarriage.class, nl.melonstudios.create.entity.RenderNone::new);
        // the tiles item has one model per stone
        net.minecraft.item.Item tiles = net.minecraft.item.Item.getItemFromBlock(BnbInit.TILES);
        for (Deco.Stone st : Deco.Stone.values()) nl.melonstudios.create.CreateLegacy.proxy.setItemModel(tiles, st.ordinal(), st.getName() + "_tiles");
    }

    /** spins the flanged cogwheel's own model (TESRCogwheel only knows the two Create cogs) + its chain */
    static class FlangedRenderer extends nl.melonstudios.create.tesr.TESRCogwheel {
        @Override
        protected void render(TileEntityCogwheel te, float pt, float alpha) {
            net.minecraft.block.state.IBlockState state = te.material >= 0 ? CogMaterial.state(te, te.getRenderAxis()) : te.getState();
            this.spinModel(te, pt, te.getRenderAxis(), this.mc.getBlockRendererDispatcher().getModelForState(state), state, 1.0F);
            this.renderChain(te, pt);
        }
    }

    @Nullable private static Placement placing;
    @Nullable private static World placingWorld;
    @Nullable private static ItemStack placingItem;

    static final float[] VALID = {0.58F, 0.84F, 0.29F}, INVALID = {0.92F, 0.27F, 0.25F};

    @Nullable
    static ItemStack chainItemInHand(EntityPlayerSP p) {
        if (ChainType.forItem(p.getHeldItemMainhand()) != null) return p.getHeldItemMainhand();
        if (ChainType.forItem(p.getHeldItemOffhand()) != null) return p.getHeldItemOffhand();
        return null;
    }

    static boolean holdsWrench(EntityPlayerSP p) {
        return p.getHeldItemMainhand().getItem() == ItemInit.WRENCH || p.getHeldItemOffhand().getItem() == ItemInit.WRENCH;
    }

    @Nullable private static BlockPos editController;
    private static int editStart;
    @Nullable private static World editWorld;

    static void clearEdit() {
        editController = null;
        editWorld = null;
    }

    @Nullable
    static EnumHand cogInHand(EntityPlayerSP p) {
        for (EnumHand h : EnumHand.values()) {
            ItemStack s = p.getHeldItem(h);
            if (s.getItem() instanceof net.minecraft.item.ItemBlock
                    && ((net.minecraft.item.ItemBlock) s.getItem()).getBlock() instanceof nl.melonstudios.create.block.BlockCogwheel) return h;
        }
        return null;
    }

    /** the chain node a straight run leaves from, or -1 for an arc round a cog */
    static int startNodeOfRun(CogChain c, int run) {
        if (!c.isStraightRun(run)) return -1;
        BlockPos a = c.path.get(run).rel, b = c.path.get((run + 1) % c.path.size()).rel;
        int n = c.nodes.size();
        for (int i = 0; i < n; i++)
            if (c.nodes.get(i).pos.equals(a) && c.nodes.get((i + 1) % n).pos.equals(b)) return i;
        return -1;
    }

    static void clear() {
        placing = null;
        placingWorld = null;
        placingItem = null;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void rightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!event.getWorld().isRemote || event.getHand() != EnumHand.MAIN_HAND) return;
        EntityPlayerSP player = Minecraft.getMinecraft().player;
        if (event.getEntityPlayer() != player) return;
        if (handle(player, event.getPos(), event.getFace())) {
            CreateLegacyPacketManager.sendToServer(BnbPackets.SUPPRESS.create());
            event.setCanceled(true);
            event.setCancellationResult(EnumActionResult.SUCCESS);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void rightClickAir(PlayerInteractEvent.RightClickItem event) {
        if (!event.getWorld().isRemote || event.getHand() != EnumHand.MAIN_HAND) return;
        EntityPlayerSP player = Minecraft.getMinecraft().player;
        if (event.getEntityPlayer() != player) return;
        if (handle(player, null, null)) {
            event.setCanceled(true);
            event.setCancellationResult(EnumActionResult.SUCCESS);
        }
    }

    /** true = the click was ours */
    private static boolean handle(EntityPlayerSP player, @Nullable BlockPos hit, @Nullable net.minecraft.util.EnumFacing face) {
        World world = player.world;
        // inserting a cogwheel into a chain: second click = where it goes
        if (editController != null) {
            if (player.isSneaking() || world != editWorld) { clearEdit(); return true; }
            if (hit == null || face == null) return true;
            BlockPos at = world.getBlockState(hit).getBlock().isReplaceable(world, hit) ? hit : hit.offset(face);
            EnumHand hand = cogInHand(player);
            if (hand != null) CreateLegacyPacketManager.sendToServer(BnbPackets.INSERT_COG.create(editController, editStart, at, hand));
            clearEdit();
            return true;
        }
        // wrench on a chain: ride it (sneak + wrench takes it off, below)
        if (!player.isSneaking() && holdsWrench(player) && placing == null && !ChainRide.isRiding(player)) {
            Pick pick = pick(player);
            if (pick != null && (hit == null || pick.dist < hitDistance(player, hit))) {
                ChainRide.start(player, pick.controller, pick.chainDist);
                CreateLegacyPacketManager.sendToServer(BnbPackets.RIDE_CHAIN.create(pick.controller, pick.chainDist));
                return true;
            }
        }
        // a cogwheel in hand on a straight run of a chain: start inserting it
        if (!player.isSneaking() && placing == null && cogInHand(player) != null) {
            Pick pick = pick(player);
            if (pick != null && (hit == null || pick.dist < hitDistance(player, hit))) {
                ChainLink l = ChainLink.at(world, pick.controller);
                CogChain c = l == null ? null : l.chain();
                int start = c == null ? -1 : startNodeOfRun(c, c.runAt(pick.chainDist));
                if (start >= 0) {
                    editController = pick.controller;
                    editStart = start;
                    editWorld = world;
                    player.sendStatusMessage(new TextComponentTranslation("create.bitsnbobs.chain.partial_edit_hint"), true);
                    return true;
                }
            }
        }
        // wrench: take a chain off
        if (player.isSneaking() && holdsWrench(player)) {
            Pick pick = pick(player);
            if (pick != null && (hit == null || pick.dist < hitDistance(player, hit))) {
                CreateLegacyPacketManager.sendToServer(BnbPackets.WRENCH_CHAIN.create(pick.controller));
                return true;
            }
            if (hit != null) {
                ChainLink l = ChainLink.at(world, hit);
                if (l != null && l.isPart()) {
                    BlockPos c = l.controllerPos();
                    if (c != null) CreateLegacyPacketManager.sendToServer(BnbPackets.WRENCH_CHAIN.create(c));
                    return true;
                }
            }
            return false;
        }

        ItemStack held = chainItemInHand(player);
        if (held == null) return false;
        ChainType type = ChainType.forItem(held);
        if (placing != null && (player.isSneaking() || placing.type != type)) {
            clear();
            return true;
        }
        if (hit == null) return placing != null;
        ChainNode target = ChainLink.candidate(world, hit);
        if (target == null) return placing != null;
        if (!type.acceptsCog(world.getBlockState(hit).getBlock())) {
            player.sendStatusMessage(new ChainException("invalid_cogwheel_type." + type.id).text(), true);
            return true;
        }
        if (placing == null || placingWorld != world) {
            placing = new Placement(target, type);
            placingWorld = world;
            placingItem = held.copy();
            player.sendStatusMessage(new TextComponentTranslation("create.bitsnbobs.chain.placing_hint"), true);
            return true;
        }
        if (placing.last().pos.equals(hit)) {
            placing.nodes.remove(placing.nodes.size() - 1);
            if (placing.nodes.isEmpty()) clear();
            return true;
        }
        try {
            if (!placing.tryAdd(world, hit)) return true;
            boolean done;
            try {
                done = placing.tryCompleteLoop();
            } catch (ChainException e) {
                player.sendStatusMessage(e.text(), true);
                clear();
                return true;
            }
            if (done) {
                int cost = Placement.chainsRequiredInLoop(placing.nodes);
                if (!player.capabilities.isCreativeMode && !CogChain.takeFromInventory(player, placingItem, cost, true)) {
                    placing.nodes.add(placing.first());   // undo the closing click so they can try again
                    throw new ChainException("not_enough_material");
                }
                CreateLegacyPacketManager.sendToServer(BnbPackets.PLACE_CHAIN.create(placing, placingItem));
                clear();
            }
        } catch (ChainException e) {
            if (placing != null && placing.nodes.size() > 1 && placing.last().pos.equals(placing.first().pos)) placing.nodes.remove(placing.nodes.size() - 1);
            player.sendStatusMessage(e.text(), true);
        }
        return true;
    }

    private static double hitDistance(EntityPlayerSP p, BlockPos hit) {
        RayTraceResult r = Minecraft.getMinecraft().objectMouseOver;
        Vec3d eye = p.getPositionEyes(1F);
        if (r != null && r.typeOfHit == RayTraceResult.Type.BLOCK && hit.equals(r.getBlockPos())) return eye.distanceTo(r.hitVec);
        return eye.distanceTo(new Vec3d(hit).addVector(0.5, 0.5, 0.5));
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (placing != null && (mc.world == null || mc.world != placingWorld || mc.player == null)) clear();
        if (editController != null && (mc.world == null || mc.world != editWorld || mc.player == null || cogInHand(mc.player) == null)) clearEdit();
    }

    // ------------------------------------------------------------------ picking a chain with the wrench
    static final class Pick {
        final BlockPos controller;
        final double dist, chainDist;

        Pick(BlockPos controller, double dist, double chainDist) {
            this.controller = controller;
            this.dist = dist;
            this.chainDist = chainDist;
        }
    }

    @Nullable
    static Pick pick(EntityPlayerSP p) {
        Vec3d eye = p.getPositionEyes(1F);
        double reach = Minecraft.getMinecraft().playerController.getBlockReachDistance();
        Vec3d end = eye.add(p.getLook(1F).scale(reach));
        Pick best = null;
        for (TileEntityCogwheel te : new ArrayList<>(ChainLink.CLIENT_CONTROLLERS)) {
            if (te.getWorld() != p.world || te.isInvalid()) continue;
            CogChain c = te.chain.chain();
            if (c == null || te.getPos().distanceSq(eye.x, eye.y, eye.z) > (ChainGeometry.maxBounds() + reach) * (ChainGeometry.maxBounds() + reach)) continue;
            Vec3d o = new Vec3d(te.getPos());
            int n = c.path.size();
            for (int i = 0; i < n; i++) {
                Vec3d a = c.path.get(i).position().add(o), b = c.path.get((i + 1) % n).position().add(o);
                double[] st = closest(eye, end, a, b);
                if (st == null) continue;
                Vec3d onRay = ChainGeometry.lerp(eye, end, st[0]), onChain = ChainGeometry.lerp(a, b, st[1]);
                if (onRay.squareDistanceTo(onChain) > 0.2 * 0.2) continue;
                double d = eye.distanceTo(onRay);
                if (best == null || d < best.dist) best = new Pick(te.getPos(), d, c.closestDistance(onChain.subtract(o)));
            }
        }
        return best;
    }

    /** parameters (s on p0-p1, t on q0-q1) of the closest points of two segments */
    @Nullable
    private static double[] closest(Vec3d p0, Vec3d p1, Vec3d q0, Vec3d q1) {
        Vec3d d1 = p1.subtract(p0), d2 = q1.subtract(q0), r = p0.subtract(q0);
        double a = d1.dotProduct(d1), e = d2.dotProduct(d2), f = d2.dotProduct(r);
        if (a < 1e-9 || e < 1e-9) return null;
        double c = d1.dotProduct(r), b = d1.dotProduct(d2), denom = a * e - b * b;
        double s = denom > 1e-9 ? ChainGeometry.clamp((b * f - c * e) / denom, 0, 1) : 0;
        double t = (b * s + f) / e;
        if (t < 0) { t = 0; s = ChainGeometry.clamp(-c / a, 0, 1); }
        else if (t > 1) { t = 1; s = ChainGeometry.clamp((b - c) / a, 0, 1); }
        return new double[]{s, t};
    }

    // ------------------------------------------------------------------ preview + wrench outline
    @SubscribeEvent
    public static void renderWorld(RenderWorldLastEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayerSP p = mc.player;
        if (p == null || mc.world == null) return;
        boolean wrench = holdsWrench(p);
        if (placing == null && !wrench && editController == null) return;
        Entity cam = mc.getRenderViewEntity();
        if (cam == null) return;
        float pt = event.getPartialTicks();
        double cx = cam.lastTickPosX + (cam.posX - cam.lastTickPosX) * pt, cy = cam.lastTickPosY + (cam.posY - cam.lastTickPosY) * pt, cz = cam.lastTickPosZ + (cam.posZ - cam.lastTickPosZ) * pt;

        GlStateManager.pushMatrix();
        GlStateManager.translate(-cx, -cy, -cz);
        GlStateManager.disableTexture2D();
        GlStateManager.disableLighting();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        GlStateManager.glLineWidth(3F);
        GlStateManager.depthMask(false);

        if (editController != null) {
            ChainLink l = ChainLink.at(mc.world, editController);
            if (l != null && l.chain() != null) outline(l.chain(), editController);
        } else if (placing != null && placingWorld == mc.world) preview(mc);
        else if (wrench) {
            Pick pick = pick(p);
            ChainLink l = pick == null ? null : ChainLink.at(mc.world, pick.controller);
            if (l != null && l.chain() != null) outline(l.chain(), pick.controller);
        }

        GlStateManager.depthMask(true);
        GlStateManager.glLineWidth(1F);
        GlStateManager.disableBlend();
        GlStateManager.enableTexture2D();
        GlStateManager.enableLighting();
        GlStateManager.popMatrix();
    }

    private static void preview(Minecraft mc) {
        List<ChainNode> nodes = placing.nodes;
        for (ChainNode n : nodes) box(n.pos, n.large, VALID);
        BufferBuilder buf = Tessellator.getInstance().getBuffer();
        buf.begin(3, DefaultVertexFormats.POSITION_COLOR);
        for (ChainNode n : nodes) line(buf, n.center(), VALID);
        Tessellator.getInstance().draw();

        RayTraceResult r = mc.objectMouseOver;
        if (r == null || r.typeOfHit != RayTraceResult.Type.BLOCK) return;
        BlockPos t = r.getBlockPos();
        ChainNode target = ChainLink.candidate(mc.world, t);
        if (target == null || t.equals(placing.last().pos)) return;
        boolean ok = placing.type.acceptsCog(mc.world.getBlockState(t).getBlock()) && placing.check(mc.world, t) == null;
        float[] col = ok ? VALID : INVALID;
        box(t, target.large, col);
        buf.begin(1, DefaultVertexFormats.POSITION_COLOR);
        line(buf, placing.last().center(), col);
        line(buf, target.center(), col);
        Tessellator.getInstance().draw();
    }

    private static void outline(CogChain c, BlockPos origin) {
        BufferBuilder buf = Tessellator.getInstance().getBuffer();
        buf.begin(2, DefaultVertexFormats.POSITION_COLOR);
        Vec3d o = new Vec3d(origin);
        for (ChainGeometry.PathPoint pt : c.path) line(buf, pt.position().add(o), new float[]{1F, 1F, 1F});
        Tessellator.getInstance().draw();
    }

    private static void line(BufferBuilder buf, Vec3d v, float[] c) {
        buf.pos(v.x, v.y, v.z).color(c[0], c[1], c[2], 0.9F).endVertex();
    }

    private static void box(BlockPos p, boolean large, float[] c) {
        AxisAlignedBB bb = new AxisAlignedBB(p).grow(large ? 0.02 : -0.1);
        RenderGlobal.drawSelectionBoundingBox(bb, c[0], c[1], c[2], 0.9F);
    }
}
