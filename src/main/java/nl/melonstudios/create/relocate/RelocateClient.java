package nl.melonstudios.create.relocate;

import net.minecraft.block.BlockRailBase;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.Style;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.client.event.MouseEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import nl.melonstudios.create.CreateLegacy;
import nl.melonstudios.create.block.train.BlockTrack;
import nl.melonstudios.create.block.train.BlockTrackCurve;
import nl.melonstudios.create.entity.EntityContraptionBase;
import nl.melonstudios.create.entity.EntityContraptionTrain;
import nl.melonstudios.create.item.ItemWrench;
import nl.melonstudios.create.kinetics.contraption.Contraption;
import nl.melonstudios.create.legacyplus.LPClient;
import nl.melonstudios.create.network.CreateLegacyPacketManager;
import nl.melonstudios.create.tileentity.actor.ContraptionMover;
import nl.melonstudios.create.util.BlockRotationHelper;
import org.lwjgl.opengl.GL11;

import javax.annotation.Nullable;

/**
 * Client half of train relocation (Create's TrainRelocator: wrench a stopped train, a ghost follows valid track under
 * the crosshair, click to put it there, sneak-click / walk away / put the wrench away to cancel) and of the Creative
 * Mover (right-click any contraption, scroll turns it, right-click sets it down, left-click sets it down as blocks).
 */
@Mod.EventBusSubscriber(value = Side.CLIENT, modid = "create")
public final class RelocateClient {
    private RelocateClient() { }

    static final double WRENCH_REACH = 24, MOVER_REACH = 64;

    // what we are carrying: a train (wrench) or anything (mover)
    private static int carried = -1;
    private static boolean mover;
    private static BlockPos origin = BlockPos.ORIGIN, grabbed = BlockPos.ORIGIN;
    private static int turns;
    @Nullable private static Ghost ghost;

    /** where the carried thing would go this tick */
    private static final class Ghost {
        boolean ok, train, drawn = true;
        @Nullable BlockPos controller;
        String why;
        BlockPos target = BlockPos.ORIGIN, anchor = BlockPos.ORIGIN;
        EnumFacing dir = EnumFacing.NORTH;
        Vec3d pos = Vec3d.ZERO;
        float theta, pitch;
    }

    @SubscribeEvent
    public static void models(ModelRegistryEvent event) { CreateLegacy.proxy.setItemModel(RelocateInit.CREATIVE_MOVER); }

    private static void say(String key, TextFormatting color, Object... args) {
        Minecraft.getMinecraft().player.sendStatusMessage(new TextComponentTranslation(key, args).setStyle(new Style().setColor(color)), true);
    }

    private static void stop(@Nullable String key) {
        if (key != null) say(key, TextFormatting.RED);
        carried = -1;
        ghost = null;
    }

    private static boolean holding(EntityPlayer p) {
        return mover ? p.getHeldItemMainhand().getItem() == RelocateInit.CREATIVE_MOVER : p.getHeldItemMainhand().getItem() instanceof ItemWrench;
    }

    @Nullable
    private static EntityContraptionBase carriedEntity() {
        Entity e = Minecraft.getMinecraft().world.getEntityByID(carried);
        return e instanceof EntityContraptionBase && !e.isDead && ((EntityContraptionBase) e).attachedContraption() != null ? (EntityContraptionBase) e : null;
    }

    /** a track cell's own direction, pointing the way the player looks (flipped by scrolling with the mover) */
    @Nullable
    private static EnumFacing trackDir(IBlockState s, Vec3d look, boolean flip) {
        EnumFacing.Axis axis = s.getBlock() instanceof BlockTrack ? s.getValue(BlockTrack.AXIS)
                : s.getBlock() instanceof BlockTrackCurve ? s.getValue(BlockTrackCurve.FACING).getAxis() : null;
        if (axis == null) return null;
        EnumFacing pos = EnumFacing.getFacingFromAxis(EnumFacing.AxisDirection.POSITIVE, axis);
        boolean ahead = look.x * pos.getFrontOffsetX() + look.z * pos.getFrontOffsetZ() >= 0;
        return ahead != flip ? pos : pos.getOpposite();
    }

    // ------------------------------------------------------------------ every tick: follow the crosshair
    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || carried < 0) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null) { carried = -1; ghost = null; return; }
        if (mc.isGamePaused()) return;
        EntityContraptionBase e = carriedEntity();
        if (e == null) { stop(null); return; }
        if (!holding(mc.player)) { stop("create.relocate.abort"); return; }
        if (!mover) {
            if (((EntityContraptionTrain) e).speed != 0) { stop("create.relocate.why.moving"); return; }
            if (mc.player.getDistanceSq(origin) > WRENCH_REACH * WRENCH_REACH) { say("create.relocate.too_far", TextFormatting.RED); ghost = null; return; }
        }
        ghost = aim(mc, e);
        if (ghost == null) say(mover ? "create.mover.hint" : "create.relocate", TextFormatting.GOLD);
        else if (ghost.ok) say(ghost.train ? "create.relocate.valid" : "create.mover.valid", TextFormatting.GREEN);
        else say(ghost.why, TextFormatting.RED);
    }

    @Nullable
    private static Ghost aim(Minecraft mc, EntityContraptionBase e) {
        RayTraceResult hit = mc.player.rayTrace(mover ? MOVER_REACH : WRENCH_REACH, mc.getRenderPartialTicks());
        if (hit == null || hit.typeOfHit != RayTraceResult.Type.BLOCK) return null;
        IBlockState s = mc.world.getBlockState(hit.getBlockPos());
        Ghost g = new Ghost();
        EnumFacing dir = e instanceof EntityContraptionTrain ? trackDir(s, mc.player.getLookVec(), mover && (turns & 1) != 0) : null;
        if (dir != null) {    // a train over track: snap onto it
            EntityContraptionTrain.Relocation r = ((EntityContraptionTrain) e).relocate(hit.getBlockPos(), dir, true, mover);
            g.train = true; g.ok = r.ok(); g.why = r.why; g.target = hit.getBlockPos(); g.dir = dir;
            g.pos = r.pos; g.theta = r.theta; g.pitch = r.pitch;
            g.drawn = r.ok() || "create.relocate.why.train".equals(r.why) || "create.relocate.why.obstructed".equals(r.why);   // else nothing was placed
            return g;
        }
        if (!mover) return null;
        // anything else: the grabbed block lands in front of the face we look at (carts: on the rail itself)
        boolean rail = BlockRailBase.isRailBlock(s);
        g.target = rail ? hit.getBlockPos() : hit.getBlockPos().offset(hit.sideHit);
        g.anchor = ContraptionMover.anchor(g.target, grabbed, turns);
        g.controller = ContraptionMover.controllerTarget(mc.world, e, g.target, grabbed, turns);
        g.ok = ContraptionMover.fitsAt(mc.world, e, g.target, grabbed, turns);
        g.why = "create.mover.why.obstructed";
        return g;
    }

    // ------------------------------------------------------------------ clicks + scroll
    @SubscribeEvent
    public static void mouse(MouseEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayer p = mc.player;
        if (mc.currentScreen != null || p == null) return;
        if (carried >= 0 && mover && event.getDwheel() != 0) {          // scroll: quarter turn
            turns = (turns + (event.getDwheel() > 0 ? 1 : 3)) & 3;
            event.setCanceled(true);
            return;
        }
        if (!event.isButtonstate()) return;
        boolean use = event.getButton() - 100 == mc.gameSettings.keyBindUseItem.getKeyCode();
        boolean attack = event.getButton() - 100 == mc.gameSettings.keyBindAttack.getKeyCode();
        if ((use || attack) && click(p, use)) { event.setCanceled(true); clickedTick = clientTicks; }
    }

    private static long clientTicks, clickedTick = -9;
    private static boolean useWasDown, attackWasDown;

    /** "use" / "attack" bound to a key (or pressed by an input mod) never fires a MouseEvent: catch the press here */
    @SubscribeEvent
    public static void keys(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.START) return;
        clientTicks++;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.currentScreen != null) return;
        if (carried >= 0 && mover) while (mc.gameSettings.keyBindSwapHands.isPressed()) turns = (turns + 1) & 3;   // F turns too (no wheel)
        boolean use = mc.gameSettings.keyBindUseItem.isKeyDown(), attack = mc.gameSettings.keyBindAttack.isKeyDown();
        boolean fresh = clientTicks - clickedTick > 2;
        if (fresh && (use && !useWasDown || attack && !attackWasDown) && click(mc.player, use && !useWasDown)) {
            while (mc.gameSettings.keyBindUseItem.isPressed()) { }      // swallow it so vanilla does not use / hit too
            while (mc.gameSettings.keyBindAttack.isPressed()) { }
            clickedTick = clientTicks;
        }
        useWasDown = use; attackWasDown = attack;
    }

    /** a use (true) or attack (false) click: pick up, put down or cancel. true = we took the click */
    private static boolean click(EntityPlayer p, boolean use) {
        if (carried >= 0) {
            if (!use && !mover) return false;
            if (p.isSneaking()) { stop("create.relocate.abort"); return true; }
            place(!use);
            return true;
        }
        if (!use || p.isRiding()) return false;
        boolean wrench = p.getHeldItemMainhand().getItem() instanceof ItemWrench, wand = p.getHeldItemMainhand().getItem() == RelocateInit.CREATIVE_MOVER;
        if (!wrench && !wand) return false;
        LPClient.Hit hit = LPClient.pick(1F);
        if (hit == null || wrench && !(hit.entity instanceof EntityContraptionTrain)) return false;
        p.swingArm(EnumHand.MAIN_HAND);
        if (wrench && ((EntityContraptionTrain) hit.entity).speed != 0) { say("create.relocate.why.moving", TextFormatting.RED); return true; }
        carried = hit.entity.getEntityId();
        mover = wand;
        grabbed = hit.local;
        turns = 0;
        origin = new BlockPos(p.getPositionEyes(1F).add(p.getLookVec().scale(hit.dist)));
        ghost = null;
        return true;
    }

    private static void place(boolean asBlocks) {
        Ghost g = ghost;
        if (g == null) return;
        if (asBlocks && g.train) {              // left-click over track: free placement instead of snapping
            EntityContraptionBase e = carriedEntity();
            if (e == null) return;
            BlockPos target = g.target.up();
            if (!ContraptionMover.fitsAt(Minecraft.getMinecraft().world, e, target, grabbed, turns)) {
                say("create.mover.why.obstructed", TextFormatting.RED); return;
            }
            send(RelocatePacket.MOVER_BLOCKS, target, turns);
            return;
        }
        if (!g.ok) { say(g.why, TextFormatting.RED); return; }
        if (g.train) send(mover ? RelocatePacket.MOVER_TRAIN : RelocatePacket.WRENCH_TRAIN, g.target, g.dir.getHorizontalIndex());
        else send(asBlocks ? RelocatePacket.MOVER_BLOCKS : RelocatePacket.MOVER_KEEP, g.target, turns);
    }

    private static void send(int kind, BlockPos target, int arg) {
        CreateLegacyPacketManager.sendToServer(RelocatePacket.INSTANCE.create(carried, kind, target, grabbed, arg));
        Minecraft.getMinecraft().player.swingArm(EnumHand.MAIN_HAND);
        carried = -1;
        ghost = null;
    }

    // ------------------------------------------------------------------ ghost outline
    @SubscribeEvent
    public static void render(RenderWorldLastEvent event) {
        Ghost g = ghost;
        EntityContraptionBase e = carried >= 0 ? carriedEntity() : null;
        Contraption c = e == null ? null : e.attachedContraption();
        if (g == null || c == null || !g.drawn) return;
        float r = g.ok ? 0.58F : 0.92F, gr = g.ok ? 0.8F : 0.36F, b = g.ok ? 0.25F : 0.17F;   // Create's 0x95CD41 / 0xEA5C2B
        GlStateManager.pushMatrix();
        GlStateManager.translate(-TileEntityRendererDispatcher.staticPlayerX, -TileEntityRendererDispatcher.staticPlayerY, -TileEntityRendererDispatcher.staticPlayerZ);
        GlStateManager.disableTexture2D();
        GlStateManager.disableLighting();
        GlStateManager.disableCull();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        GlStateManager.depthMask(false);
        GL11.glLineWidth(2F);
        if (g.train) {    // the train's own render transform at the new spot
            EntityContraptionTrain t = (EntityContraptionTrain) e;
            GlStateManager.translate(g.pos.x, g.pos.y, g.pos.z);
            GlStateManager.rotate(g.theta, 0, 1, 0);
            GlStateManager.rotate(g.pitch, (float) t.assemblyForward().z, 0, (float) -t.assemblyForward().x);
            GlStateManager.translate(-0.5F, -0.5F, -0.5F);
        }
        int n = 0;
        for (BlockPos l : c.blocks.keySet()) {
            if (++n > 4096) break;   // ponytail: huge contraptions show their first 4096 blocks
            BlockPos at = g.train ? l : BlockRotationHelper.transform(g.anchor, EnumFacing.Axis.Y, ContraptionMover.TURNS[turns], l);
            AxisAlignedBB box = new AxisAlignedBB(at).grow(0.002);
            RenderGlobal.renderFilledBox(box, r, gr, b, 0.18F);
            GlStateManager.disableDepth();
            RenderGlobal.drawSelectionBoundingBox(box, r, gr, b, 0.55F);
            GlStateManager.enableDepth();
        }
        if (g.controller != null) {   // the bearing / piston / pulley comes along
            AxisAlignedBB box = new AxisAlignedBB(g.controller).grow(0.002);
            RenderGlobal.renderFilledBox(box, 0.35F, 0.6F, 0.95F, 0.22F);
            GlStateManager.disableDepth();
            RenderGlobal.drawSelectionBoundingBox(box, 0.35F, 0.6F, 0.95F, 0.7F);
            GlStateManager.enableDepth();
        }
        GlStateManager.depthMask(true);
        GlStateManager.disableBlend();
        GlStateManager.enableCull();
        GlStateManager.enableTexture2D();
        GlStateManager.popMatrix();
    }
}
