package nl.melonstudios.create.event;

import com.melonstudios.melonlib.blockdict.BlockDictionary;
import com.melonstudios.melonlib.render.RenderMelon;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.client.event.TextureStitchEvent;
import net.minecraftforge.common.config.Config;
import net.minecraftforge.common.config.ConfigManager;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.world.GetCollisionBoxesEvent;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.client.config.GuiUtils;
import net.minecraftforge.fml.client.event.ConfigChangedEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.Event;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.registry.EntityEntry;
import net.minecraftforge.fml.common.registry.EntityEntryBuilder;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.CreateLegacy;
import nl.melonstudios.create.cfg.ClientConfig;
import nl.melonstudios.create.cfg.CommonConfig;
import nl.melonstudios.create.entity.*;
import nl.melonstudios.create.extensions.IExtensionWorld;
import nl.melonstudios.create.init.BlockInit;
import nl.melonstudios.create.init.ItemInit;
import nl.melonstudios.create.init.OreDictInit;
import nl.melonstudios.create.init.PonderInit;
import nl.melonstudios.create.item.ItemGoggles;
import nl.melonstudios.create.kinetics.KNManager;
import nl.melonstudios.create.kinetics.contraption.Contraption;
import nl.melonstudios.create.kinetics.contraption.ContraptionRendering;
import nl.melonstudios.create.kinetics.contraption.ITileEntityWithContraption;
import nl.melonstudios.create.recipe.sequence.SequenceRecipe;
import nl.melonstudios.create.recipe.sequence.SequenceStep;
import nl.melonstudios.create.recipe.sequence.SequencedRecipes;
import nl.melonstudios.create.util.PerFrameDebugInfo;
import nl.melonstudios.create.util.TextBuilder;
import nl.melonstudios.create.util.interfaces.IBypassBlockUse;
import nl.melonstudios.create.util.interfaces.IGoggleInfo;
import nl.melonstudios.create.worldgen.CreateWorldGen;
import nl.melonstudios.ponder.event.RegisterPondersEvent;

import java.util.List;

@Mod.EventBusSubscriber(modid = "create")
public class CreateLegacyEventHandler {
    //Registration
    @SideOnly(Side.CLIENT)
    @SubscribeEvent
    public static void registerItemModels(ModelRegistryEvent event) {
        ItemInit.setItemModels();
    }

    @SubscribeEvent
    public static void registerBlocks(RegistryEvent.Register<Block> event) {
        event.getRegistry().registerAll(BlockInit.BLOCKS.toArray(new Block[0]));
        BlockInit.registerTileEntities();
    }
    @SubscribeEvent
    public static void registerItems(RegistryEvent.Register<Item> event) {
        event.getRegistry().registerAll(ItemInit.ITEMS.toArray(new Item[0]));
        OreDictInit.init();
    }
    @SubscribeEvent
    public static void registerEntities(RegistryEvent.Register<EntityEntry> event) {
        event.getRegistry().register(EntityEntryBuilder.create().entity(EntityGlue.class)
                .factory(EntityGlue::new).id("create:glue", 0).name("create.glue")
                .tracker(64, 10, false).build());
        event.getRegistry().register(EntityEntryBuilder.create().entity(nl.melonstudios.create.entity.EntityGlueBox.class)
                .factory(nl.melonstudios.create.entity.EntityGlueBox::new).id("create:glue_box", 71).name("create.glue_box")
                .tracker(128, 20, false).build());
        event.getRegistry().register(EntityEntryBuilder.create().entity(EntityPouf.class)
                .factory(EntityPouf::new).id("create:pouf", 1).name("create.pouf")
                .tracker(256, 1, false).build());
        event.getRegistry().register(EntityEntryBuilder.create().entity(EntityContraptionBearing.class)
                .factory(EntityContraptionBearing::new).id("create:contraption_bearing", 10).name("create.contraption")
                .tracker(256, 10, false).build());
        event.getRegistry().register(EntityEntryBuilder.create().entity(EntityContraptionPiston.class)
                .factory(EntityContraptionPiston::new).id("create:contraption_piston", 11).name("create.contraption")
                .tracker(256, 10, false).build());
        event.getRegistry().register(EntityEntryBuilder.create().entity(nl.melonstudios.create.entity.EntityContraptionTrain.class)
                .factory(nl.melonstudios.create.entity.EntityContraptionTrain::new).id("create:train", 12).name("create.train")
                .tracker(256, 20, false).build());
        event.getRegistry().register(EntityEntryBuilder.create().entity(nl.melonstudios.create.entity.EntityContraptionPulley.class)
                .factory(nl.melonstudios.create.entity.EntityContraptionPulley::new).id("create:contraption_pulley", 13).name("create.contraption")
                .tracker(256, 20, false).build());
        event.getRegistry().register(EntityEntryBuilder.create().entity(nl.melonstudios.create.entity.EntityContraptionGantry.class)
                .factory(nl.melonstudios.create.entity.EntityContraptionGantry::new).id("create:contraption_gantry", 14).name("create.contraption")
                .tracker(256, 2, false).build());
        event.getRegistry().register(EntityEntryBuilder.create().entity(nl.melonstudios.create.entity.EntityContraptionCart.class)
                .factory(nl.melonstudios.create.entity.EntityContraptionCart::new).id("create:contraption_minecart", 30).name("create.contraption")
                .tracker(160, 3, false).build());
        CreateLegacy.proxy.registerEntityRenderers();
    }

    @SideOnly(Side.CLIENT)
    @SubscribeEvent
    public static void registerPonders(RegisterPondersEvent event) {
        PonderInit.register(event.getRegistrar());
    }

    @SideOnly(Side.CLIENT)
    @SubscribeEvent
    public static void stitchTerrain(TextureStitchEvent.Pre event) {
        TextureMap map = event.getMap();
        if ("textures".equals(map.getBasePath())) {
            CreateLegacy.logger.info("Adding fluid textures to texture atlas");
            map.registerSprite(new ResourceLocation("create:fluid/milk_still"));
            for (String c : new String[]{"andesite", "brass"}) {   // encased belts draw the casing CT sheets themselves
                map.registerSprite(new ResourceLocation("create:block/casing/casing_" + c));
                map.registerSprite(new ResourceLocation("create:block/casing/casing_" + c + "_ctm"));
            }
            map.registerSprite(new ResourceLocation("create:fluid/milk_flowing"));
            map.registerSprite(new ResourceLocation("create:fluid/chocolate_still"));
            map.registerSprite(new ResourceLocation("create:fluid/chocolate_flowing"));
            map.registerSprite(new ResourceLocation("create:fluid/tea_still"));
            map.registerSprite(new ResourceLocation("create:fluid/tea_flowing"));
            map.registerSprite(new ResourceLocation("create:fluid/honey_still"));
            map.registerSprite(new ResourceLocation("create:fluid/honey_flowing"));
            map.registerSprite(new ResourceLocation("create:fluid/potion_still"));
            map.registerSprite(new ResourceLocation("create:fluid/potion_flowing"));
            CreateLegacy.logger.info("Adding scrolling belt textures to texture atlas");
            map.registerSprite(new ResourceLocation("create:block/belt_scroll"));
            nl.melonstudios.create.util.ParticleAirFlow.SOUL_FLAME = map.registerSprite(new ResourceLocation("create:particle/soul_flame"));   // fan haunting
            for (int i = 0; i < 16; i++)       // Create's soul flame (Haunted Bell)
                nl.melonstudios.create.util.ParticleSoul.FRAMES[i] = map.registerSprite(new ResourceLocation("create:particle/soul_sprite_anim_" + (i + 1)));
            for (EnumDyeColor color : EnumDyeColor.values()) {
                map.registerSprite(new ResourceLocation("create:block/belt_scroll_" + color.getDyeColorName()));
            }
        }
    }

    @SubscribeEvent
    public static void reloadConfig(ConfigChangedEvent.OnConfigChangedEvent event) {
        if (event.getModID().equals(CreateLegacy.MODID)) {
            ConfigManager.sync(CreateLegacy.MODID, Config.Type.INSTANCE);
            CreateWorldGen.setGenerationFlags(CommonConfig.generateOres, CommonConfig.generateStones);
            event.setResult(Event.Result.ALLOW);
        }
    }

    //Other
    @SubscribeEvent
    public static void gatherExtraCollisions(GetCollisionBoxesEvent event) {
        AxisAlignedBB aabb = event.getAabb();
        if (aabb == null) return;
        List<AxisAlignedBB> collisions = event.getCollisionBoxesList();
        for (ITileEntityWithContraption contraption : ((IExtensionWorld)event.getWorld()).create$getContraptionTileEntities()) {
            contraption.collectCollisions(aabb, collisions);
        }
    }

    @SubscribeEvent
    public static void glueBypassBlockUse(PlayerInteractEvent.RightClickBlock event) {
        if (event.getUseBlock() == Event.Result.DENY) return;
        ItemStack stack = event.getItemStack();
        if (stack.getItem() instanceof IBypassBlockUse) {
            if (((IBypassBlockUse)stack.getItem()).bypass(stack)) {
                if (!BlockDictionary.isBlockTagged(event.getWorld().getBlockState(event.getPos()), "create:bypassGlue")) {
                    event.setUseBlock(Event.Result.DENY);
                }
            }
        }
    }

    @SubscribeEvent
    public static void onWorldLoad(WorldEvent.Load event) {
        KNManager.loadWorld(event.getWorld());
    }
    @SubscribeEvent
    public static void onWorldUnload(WorldEvent.Unload event) {
        KNManager.unloadWorld(event.getWorld());
    }

    @SubscribeEvent
    public static void registerStressValues(RegisterStressValuesEvent event) {
        event.registerCapacity(BlockInit.HAND_CRANK, 8.0F);
        event.registerCapacity(BlockInit.WATER_WHEEL, 32.0F);
        event.registerCapacity(BlockInit.LARGE_WATER_WHEEL, 128.0F);
        event.registerCapacity(BlockInit.FURNACE_ENGINE, 64.0F);
        event.registerCapacity(BlockInit.CREATIVE_MOTOR, 16384.0F);
        event.registerCapacity(BlockInit.BEARING_WINDMILL, 512.0F);
        event.registerStress(BlockInit.TURNTABLE, 4.0F);
        event.registerStress(BlockInit.BEARING, 4.0F);
        event.registerStress(BlockInit.CLOCKWORK_BEARING, 4.0F);
        event.registerStress(BlockInit.HOSE_PULLEY, 4.0F);
                event.registerStress(BlockInit.MECHANICAL_PISTON, 4.0F);
        event.registerStress(BlockInit.MECHANICAL_PISTON_EXTENDED, 4.0F);
        event.registerStress(BlockInit.MECHANICAL_PISTON_STICKY, 4.0F);
        event.registerStress(BlockInit.MECHANICAL_PISTON_STICKY_EXTENDED, 4.0F);
        event.registerStress(BlockInit.PRESS, 8.0F);
        event.registerStress(BlockInit.MIXER, 4.0F);
        event.registerStress(BlockInit.DRILL, 4.0F);
        event.registerStress(BlockInit.ENCASED_FAN, 2.0F);
        event.registerStress(BlockInit.CRUSHING_WHEEL, 8.0F);
        event.registerStress(BlockInit.MECHANICAL_ARM, 2.0F);
        event.registerStress(BlockInit.MECHANICAL_PUMP, 4.0F);
        event.registerStress(BlockInit.CHAIN_CONVEYOR, 1.0F);
        event.registerStress(BlockInit.WEIGHTED_EJECTOR, 2.0F);
                event.registerStress(BlockInit.SAW, 4.0F);
        event.registerStress(BlockInit.DEPLOYER, 4.0F);
        event.registerStress(BlockInit.MILLSTONE, 4.0F);
        event.registerStress(BlockInit.CRAFTER, 2.0F);   // Create: mechanical crafter impact 2
    }

    /**
     * Create's TrackBlockOutline: tracks show a thin flat outline at rail height instead of the block box - 40% black
     * (looks grey), white while holding a track to connect (requested feature).
     */
    @SideOnly(Side.CLIENT)
    @SubscribeEvent
    public static void trackOutline(net.minecraftforge.client.event.DrawBlockHighlightEvent event) {
        RayTraceResult hit = event.getTarget();
        if (hit == null || hit.typeOfHit != RayTraceResult.Type.BLOCK) return;
        net.minecraft.entity.player.EntityPlayer player = event.getPlayer();
        BlockPos pos = hit.getBlockPos();
        IBlockState state = player.world.getBlockState(pos);
        if (!(state.getBlock() instanceof nl.melonstudios.create.block.train.BlockTrack)
                && !(state.getBlock() instanceof nl.melonstudios.create.block.train.BlockTrackCurve)) return;
        event.setCanceled(true);
        float pt = event.getPartialTicks();
        double dx = player.lastTickPosX + (player.posX - player.lastTickPosX) * pt;
        double dy = player.lastTickPosY + (player.posY - player.lastTickPosY) * pt;
        double dz = player.lastTickPosZ + (player.posZ - player.lastTickPosZ) * pt;
        net.minecraft.item.Item held = player.getHeldItemMainhand().getItem();
        boolean holdingTrack = held == net.minecraft.item.Item.getItemFromBlock(BlockInit.TRACK);
        float c = holdingTrack ? 1F : 0F;
        net.minecraft.util.math.AxisAlignedBB box = new net.minecraft.util.math.AxisAlignedBB(pos.getX(), pos.getY(), pos.getZ(),
                pos.getX() + 1, pos.getY() + 4 / 16.0, pos.getZ() + 1).grow(0.002).offset(-dx, -dy, -dz);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        GlStateManager.glLineWidth(2.0F);
        GlStateManager.disableTexture2D();
        GlStateManager.depthMask(false);
        net.minecraft.client.renderer.RenderGlobal.drawSelectionBoundingBox(box, c, c, c, 0.4F);
        GlStateManager.depthMask(true);
        GlStateManager.enableTexture2D();
        GlStateManager.disableBlend();
    }

    private static final ItemStack goggles = new ItemStack(ItemInit.GOGGLES);
    /** ticks the goggle info has been showing (Create's GoggleOverlayRenderer.hoverTicks: 24-tick slide + fade in) */
    private static int goggleHoverTicks;

    @SideOnly(Side.CLIENT)
    private static List<String> goggleInfo(Minecraft mc) {
        if (mc.player == null || mc.world == null) return java.util.Collections.emptyList();
        if (!(mc.player.inventory.armorInventory.get(3).getItem() instanceof ItemGoggles)) return java.util.Collections.emptyList();
        RayTraceResult result = mc.objectMouseOver;
        if (result == null || result.typeOfHit != RayTraceResult.Type.BLOCK) return java.util.Collections.emptyList();
        IBlockState state = mc.world.getBlockState(result.getBlockPos());
        if (!(state.getBlock() instanceof IGoggleInfo)) return java.util.Collections.emptyList();
        return ((IGoggleInfo) state.getBlock()).getGoggleInfo(mc.world, result.getBlockPos(), state);
    }

    @SideOnly(Side.CLIENT)
    @SubscribeEvent
    public static void goggleHoverTick(net.minecraftforge.fml.common.gameevent.TickEvent.ClientTickEvent event) {
        if (event.phase != net.minecraftforge.fml.common.gameevent.TickEvent.Phase.END) return;
        if (goggleInfo(Minecraft.getMinecraft()).isEmpty()) goggleHoverTicks = 0;
        else goggleHoverTicks++;
    }

    /** Create's goggle overlay: box 20 px right of the crosshair, goggles above it, 75% vanilla tooltip colours, slide + fade in */
    @SideOnly(Side.CLIENT)
    @SubscribeEvent
    public static void renderGoggleOverlay(RenderGameOverlayEvent.Pre event) {
        final Minecraft mc = Minecraft.getMinecraft();
        if (mc.getRenderManager().options == null) return;
        if (event.getType() != RenderGameOverlayEvent.ElementType.ALL || mc.getRenderManager().options.hideGUI
                || mc.getRenderViewEntity() != mc.player) return;
        List<String> info = new java.util.ArrayList<>(goggleInfo(mc));
        if (info.isEmpty()) return;
        info.set(0, "    " + info.get(0));   // Create indents the title so the goggles icon sits in front of it
        final FontRenderer font = RenderMelon.getDefaultFontRenderer();
        int width = event.getResolution().getScaledWidth(), height = event.getResolution().getScaledHeight();
        int textW = 0;
        for (String line : info) textW = Math.max(textW, font.getStringWidth(line));
        int boxH = 8 + (info.size() > 1 ? 2 + (info.size() - 1) * 10 : 0);
        int posX = Math.min(width / 2 + 20, width - textW - 20);
        int posY = Math.min(height / 2, height - boxH - 20);
        float fade = Math.max(0F, Math.min(1F, (goggleHoverTicks + event.getPartialTicks()) / 24F));
        int a = (int) (0xF0 * 0.75F * fade), ab = (int) (0x50 * fade);
        int bg = (a << 24) | 0x100010, borderTop = (ab << 24) | 0x5000FF, borderBot = (ab << 24) | 0x28007F;
        GlStateManager.pushMatrix();
        if (fade < 1) GlStateManager.translate((float) Math.pow(1 - fade, 3) * 8, 0, 0);
        if (fade > 0.05F) {   // vanilla tooltip box, drawn here so the colours can be Create's (1.12 GuiUtils has no colour overload)
            int x = posX + 12, y = posY - 12, z = 300;
            GlStateManager.disableDepth();
            GuiUtils.drawGradientRect(z, x - 3, y - 4, x + textW + 3, y - 3, bg, bg);
            GuiUtils.drawGradientRect(z, x - 3, y + boxH + 3, x + textW + 3, y + boxH + 4, bg, bg);
            GuiUtils.drawGradientRect(z, x - 3, y - 3, x + textW + 3, y + boxH + 3, bg, bg);
            GuiUtils.drawGradientRect(z, x - 4, y - 3, x - 3, y + boxH + 3, bg, bg);
            GuiUtils.drawGradientRect(z, x + textW + 3, y - 3, x + textW + 4, y + boxH + 3, bg, bg);
            GuiUtils.drawGradientRect(z, x - 3, y - 2, x - 2, y + boxH + 2, borderTop, borderBot);
            GuiUtils.drawGradientRect(z, x + textW + 2, y - 2, x + textW + 3, y + boxH + 2, borderTop, borderBot);
            GuiUtils.drawGradientRect(z, x - 3, y - 3, x + textW + 3, y - 2, borderTop, borderTop);
            GuiUtils.drawGradientRect(z, x - 3, y + boxH + 2, x + textW + 3, y + boxH + 3, borderBot, borderBot);
            int ty = y;
            int textAlpha = Math.max(4, (int) (255 * fade)) << 24;
            for (int i = 0; i < info.size(); i++) {
                font.drawStringWithShadow(info.get(i), x, ty, 0xFFFFFF | textAlpha);
                ty += i == 0 ? 12 : 10;
            }
            GlStateManager.enableDepth();
        }
        // goggles perched on the box, drawn last so they sit on top (Create renders them at z 450)
        GlStateManager.pushMatrix();
        GlStateManager.translate(0, 0, 400);
        GlStateManager.enableRescaleNormal();
        net.minecraft.client.renderer.RenderHelper.enableGUIStandardItemLighting();
        mc.getRenderItem().renderItemAndEffectIntoGUI(goggles, posX + 10, posY - 16);
        net.minecraft.client.renderer.RenderHelper.disableStandardItemLighting();
        GlStateManager.disableRescaleNormal();
        GlStateManager.popMatrix();
        GlStateManager.disableLighting();
        GlStateManager.popMatrix();
    }

    @SideOnly(Side.CLIENT)
    @SubscribeEvent
    public static void renderDebugGoggleOverlay(RenderGameOverlayEvent.Post event) {
        if (PerFrameDebugInfo.renderAgain) {
            PerFrameDebugInfo.renderAgain = false;
            final Minecraft mc = Minecraft.getMinecraft();
            final FontRenderer font = RenderMelon.getDefaultFontRenderer();
            if (mc.world != null && mc.getRenderManager().options != null && mc.getRenderManager().options.hideGUI) {
                font.drawStringWithShadow("CREATE LEGACY DEBUG INTERFACE", 2, 2, -1);
                font.drawStringWithShadow("TESRKinetics rendered: " + PerFrameDebugInfo.kineticTileEntitiesRendered,
                        2, 12, -1);
                font.drawStringWithShadow("Total contraption TEs in client world: " +
                                ((IExtensionWorld)mc.world).create$getContraptionTileEntities().size(),
                        2, 22, -1);
                font.drawStringWithShadow("Rendered contraptions (by layer): " +
                        ContraptionRendering.formatList(PerFrameDebugInfo.contraptionsRendered),
                        2, 32, -1);
                font.drawStringWithShadow("Skipped contraptions (by layer): " +
                                ContraptionRendering.formatList(PerFrameDebugInfo.contraptionsSkipped),
                        2, 41, -1);
                font.drawStringWithShadow("Model render time ms: " + (PerFrameDebugInfo.renderTimeMs()),
                        2, 51, -1);
                font.drawStringWithShadow("Fast model renderer: " + ClientConfig.fastKineticRendering,
                        2, 60, -1);
                PerFrameDebugInfo.reset();
            }
        }
    }

    @SideOnly(Side.CLIENT)
    @SubscribeEvent
    public static void renderCardboardPlayer(RenderPlayerEvent.Pre event) {
        EntityPlayer player = event.getEntityPlayer();
        if (player.isSneaking()) {
            ItemStack boots = player.inventory.armorInventory.get(0);
            ItemStack leggings = player.inventory.armorInventory.get(1);
            ItemStack chestplate = player.inventory.armorInventory.get(2);
            ItemStack helmet = player.inventory.armorInventory.get(3);
            if (boots.isEmpty() || boots.getItem() != ItemInit.BOOTS_CARDBOARD) return;
            if (leggings.isEmpty() || leggings.getItem() != ItemInit.LEGGINGS_CARDBOARD) return;
            if (chestplate.isEmpty() || chestplate.getItem() != ItemInit.CHESTPLATE_CARDBOARD) return;
            if (helmet.isEmpty() || helmet.getItem() != ItemInit.HELMET_CARDBOARD) return;
            event.setCanceled(true);

            //TODO: render cardboard buddy
        }
    }

    @SideOnly(Side.CLIENT)
    @SubscribeEvent
    public static void renderTickEvent(TickEvent.RenderTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            for (EntityContraptionBase entity : ContraptionRendering.CONTRAPTIONS_TO_REMOVE) {
                Contraption contraption = entity.attachedContraption();
                if (contraption != null && ContraptionRendering.available(contraption)) {
                    ContraptionRendering.contraptionFinalized(contraption);
                }
            }
            ContraptionRendering.CONTRAPTIONS_TO_REMOVE.clear();
        }
        if (event.phase == TickEvent.Phase.END) {
            PerFrameDebugInfo.renderAgain = true;
            for (EntityContraptionBase entity : ContraptionRendering.getCollectedContraptions()) {
                Contraption contraption = entity.attachedContraption();
                if (contraption != null && !ContraptionRendering.available(contraption)) {
                    ContraptionRendering.getList(contraption);
                }
            }
        }
    }

    @SideOnly(Side.CLIENT)
    @SubscribeEvent
    public static void addTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        if (SequenceRecipe.isInSequence(stack)) {
            NBTTagCompound data = stack.getSubCompound("SequencedAssembly");
            if (data == null) {
                event.getToolTip().add("[sequence error]");
                return;
            }
            String id = data.getString("id");
            int step = data.getInteger("step");
            SequenceRecipe recipe = SequencedRecipes.instance.getRecipe(id);
            List<String> tooltips = event.getToolTip();
            TextBuilder builder = new TextBuilder();
            builder.formatting(TextFormatting.GOLD);
            builder.translate("sequence.next_steps");
            int max = recipe.steps.size() * recipe.repetitions;
            for (int i = 0; i < 3; i++) {
                int s = step+i;
                if (s < max) {
                    String pre = s == step ? "->" : "  ";
                    SequenceStep next = recipe.getStep(s);
                    builder.enter().formatting(TextFormatting.AQUA).text(pre).text(SequenceRecipe.getFormat(next.name).getDisplayName(next));
                }
            }
            int remaining = max - (step+3);
            if (remaining > 0) {
                if (remaining > 1) {
                    builder.enter().formatting(TextFormatting.DARK_AQUA).translate("sequence.remaining_steps", remaining);
                } else {
                    builder.enter().formatting(TextFormatting.DARK_AQUA).translate("sequence.remaining_step");
                }
            }
            tooltips.addAll(builder.build());
        }
    }

    /** Mechanical Arm: right-click chests/depots with the arm item: input -> output -> removed (Pride addition) */
    @SubscribeEvent
    public static void onArmSelect(net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock event) {
        net.minecraft.item.ItemStack stack = event.getItemStack();
        if (stack.isEmpty() || stack.getItem() != net.minecraft.item.Item.getItemFromBlock(BlockInit.MECHANICAL_ARM)) return;
        net.minecraft.tileentity.TileEntity te = event.getWorld().getTileEntity(event.getPos());
        if (te == null || !(te.hasCapability(net.minecraftforge.items.CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, net.minecraft.util.EnumFacing.UP)
                || te.hasCapability(net.minecraftforge.items.CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null))) return;
        event.setCanceled(true);
        event.setCancellationResult(net.minecraft.util.EnumActionResult.SUCCESS);
        if (event.getWorld().isRemote) return;
        net.minecraft.nbt.NBTTagCompound tag = stack.hasTagCompound() ? stack.getTagCompound() : new net.minecraft.nbt.NBTTagCompound();
        net.minecraft.nbt.NBTTagList list = tag.getTagList("ArmPoints", 10);
        long key = event.getPos().toLong();
        String msg = null;
        for (int i = 0; i < list.tagCount(); i++) {
            net.minecraft.nbt.NBTTagCompound t = list.getCompoundTagAt(i);
            if (t.getLong("Pos") != key) continue;
            if (!t.getBoolean("Output")) { t.setBoolean("Output", true); msg = "\u00a76Output selected"; }
            else { list.removeTag(i); msg = "\u00a77Removed"; }
            break;
        }
        if (msg == null) {
            net.minecraft.nbt.NBTTagCompound t = new net.minecraft.nbt.NBTTagCompound();
            t.setLong("Pos", key);
            list.appendTag(t);
            msg = "\u00a79Input selected";
        }
        tag.setTag("ArmPoints", list);
        stack.setTagCompound(tag);
        event.getEntityPlayer().sendStatusMessage(new net.minecraft.util.text.TextComponentString(msg), true);
    }

    @SubscribeEvent
    public static void onDisplayLinkSelect(net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock event) {
        net.minecraft.item.ItemStack held = event.getItemStack();
        if (held.getItem() != net.minecraft.item.Item.getItemFromBlock(BlockInit.DISPLAY_LINK)) return;
        if (event.getWorld().getBlockState(event.getPos()).getBlock() != BlockInit.DISPLAY_BOARD
                && !(event.getWorld().getBlockState(event.getPos()).getBlock() instanceof nl.melonstudios.create.bitsnbobs.Nixie.NixieBlock)) return;   // + Bits 'n' Bobs nixies
        if (!held.hasTagCompound()) held.setTagCompound(new net.minecraft.nbt.NBTTagCompound());
        held.getTagCompound().setLong("Target", event.getPos().toLong());
        if (!event.getWorld().isRemote)
            event.getEntityPlayer().sendStatusMessage(new net.minecraft.util.text.TextComponentString("Display Link will show on this board - now place it on a source block"), true);
        event.setCanceled(true);
        event.setCancellationResult(net.minecraft.util.EnumActionResult.SUCCESS);
    }
}
