package nl.melonstudios.create.proxy;

import com.melonstudios.melonlib.recipe.RecipeRegistry;
import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPostInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.registry.GameRegistry;
import net.minecraftforge.fml.relauncher.Side;
import nl.melonstudios.create.recipe.sequence.SequencedRecipes;
import nl.melonstudios.create.recipe.server.CuttingRecipes;
import nl.melonstudios.create.recipe.server.DeployerRecipes;
import nl.melonstudios.create.recipe.server.MixingRecipes;
import nl.melonstudios.create.recipe.server.PressingRecipes;
import nl.melonstudios.create.tileentity.*;
import nl.melonstudios.create.tileentity.actor.*;
import nl.melonstudios.create.tileentity.funnel.TileEntityFunnelWall;
import nl.melonstudios.create.tileentity.funnel.TileEntityFunnelWallAdvanced;
import nl.melonstudios.create.tileentity.generator.*;
import nl.melonstudios.create.tileentity.redstone.TileEntityRedstoneLinker;

public class CommonProxy {
    public Side getSide() {
        return Side.SERVER;
    }

    protected static ResourceLocation create(String path) {
        return new ResourceLocation("create", path);
    }
    public void setItemModel(Item item, int meta, String file) {}
    public void setItemModel(Item item, String file) {
        this.setItemModel(item, 0, file);
    }
    public void setItemModel(Item item) {
        this.setItemModel(item, item.getRegistryName().getResourcePath());
    }

    public void setItemModel(Block item, int meta, String file) {
        this.setItemModel(Item.getItemFromBlock(item), meta, file);
    }
    public void setItemModel(Block item, String file) {
        this.setItemModel(Item.getItemFromBlock(item), file);
    }
    public void setItemModel(Block item) {
        this.setItemModel(Item.getItemFromBlock(item));
    }

    public void clientPreInit(FMLPreInitializationEvent event) {}
    public void clientInit(FMLInitializationEvent event) {}
    public void clientPostInit(FMLPostInitializationEvent event) {}

    public void registerTileEntities() {
        this.registerTE(TileEntityShaft.class, "shaft");
        this.registerTE(TileEntityCogwheel.class, "cogwheel");
        this.registerTE(TileEntityGearbox.class, "gearbox");
        this.registerTE(TileEntityGearshift.class, "gearshift");
        this.registerTE(TileEntityClutch.class, "clutch");
        this.registerTE(TileEntityHandCrank.class, "hand_crank");
        this.registerTE(TileEntityWaterWheel.class, "water_wheel");
        this.registerTE(TileEntityWaterWheelTemp.class, "water_wheel_temp");
        this.registerTE(TileEntityFurnaceEngine.class, "furnace_engine");
        this.registerTE(TileEntityFurnaceFlywheel.class, "furnace_flywheel");
        this.registerTE(TileEntityCreativeMotor.class, "creative_motor");
        this.registerTE(TileEntityTurntable.class, "turntable");
        this.registerTE(TileEntityBearing.class, "bearing");
        this.registerTE(TileEntityBearingWindmill.class, "bearing_windmill");
        this.registerTE(TileEntityDistanceController.class, "distance_controller");
        this.registerTE(TileEntityMechanicalPiston.class, "mechanical_piston");
        this.registerTE(TileEntitySpeedometer.class, "speedometer");
        this.registerTE(TileEntityStressometer.class, "stressometer");
        this.registerTE(TileEntityPress.class, "press");
        this.registerTE(TileEntityMixer.class, "mixer");
        this.registerTE(TileEntityDrill.class, "drill");
        this.registerTE(TileEntityEncasedFan.class, "encased_fan");
        this.registerTE(TileEntityCrushingWheel.class, "crushing_wheel");
        this.registerTE(TileEntityMechanicalArm.class, "mechanical_arm");
        this.registerTE(TileEntityFluidTank.class, "fluid_tank");
        this.registerTE(TileEntityMechanicalPump.class, "mechanical_pump");
        this.registerTE(TileEntitySteamEngine.class, "steam_engine");
        this.registerTE(TileEntityPackager.class, "packager");
        this.registerTE(TileEntityChainConveyor.class, "chain_conveyor");
        this.registerTE(TileEntityFrogport.class, "package_frogport");
        this.registerTE(TileEntityStockLink.class, "stock_link");
        this.registerTE(TileEntitySteamWhistle.class, "steam_whistle");
        this.registerTE(TileEntityItemVault.class, "item_vault");
        this.registerTE(TileEntityWeightedEjector.class, "weighted_ejector");
        this.registerTE(TileEntityNixieTube.class, "nixie_tube");
        this.registerTE(TileEntityRotationSpeedController.class, "rotation_speed_controller");
        this.registerTE(TileEntityClockworkBearing.class, "clockwork_bearing");
        this.registerTE(TileEntityHosePulley.class, "hose_pulley");
        this.registerTE(TileEntityPortableStorageInterface.class, "portable_storage_interface");
        this.registerTE(TileEntityCuckooClock.class, "cuckoo_clock");
        this.registerTE(nl.melonstudios.create.tileentity.train.TileEntityTrainObserver.class, "track_observer");
        this.registerTE(nl.melonstudios.create.tileentity.train.TileEntityTrackSignal.class, "track_signal");
        this.registerTE(nl.melonstudios.create.tileentity.TileEntitySpout.class, "spout");
        this.registerTE(nl.melonstudios.create.tileentity.TileEntityAnalogLever.class, "analog_lever");
        this.registerTE(nl.melonstudios.create.tileentity.train.TileEntityTrainControls.class, "train_controls");
        this.registerTE(nl.melonstudios.create.tileentity.TileEntityBrassDiode.class, "brass_diode");
        this.registerTE(nl.melonstudios.create.tileentity.TileEntityPlacard.class, "placard");
        this.registerTE(nl.melonstudios.create.tileentity.TileEntityDeskBell.class, "desk_bell");
        this.registerTE(nl.melonstudios.create.tileentity.actor.TileEntityRopePulley.class, "rope_pulley");
        this.registerTE(nl.melonstudios.create.tileentity.TileEntityChainDrive.class, "encased_chain_drive");
        this.registerTE(nl.melonstudios.create.tileentity.TileEntityFlywheel.class, "flywheel");
        this.registerTE(nl.melonstudios.create.tileentity.actor.TileEntityGantryShaft.class, "gantry_shaft");
        this.registerTE(nl.melonstudios.create.tileentity.TileEntitySequencedGearshift.class, "sequenced_gearshift");
        this.registerTE(nl.melonstudios.create.tileentity.generator.TileEntityLargeWaterWheel.class, "large_water_wheel");
        this.registerTE(nl.melonstudios.create.tileentity.TileEntityCreateBell.class, "create_bell");
        this.registerTE(nl.melonstudios.create.tileentity.actor.TileEntityGantryCarriage.class, "gantry_carriage");
        this.registerTE(nl.melonstudios.create.tileentity.TileEntityChainGearshift.class, "adjustable_chain_gearshift");
        this.registerTE(TileEntityFlapDisplay.class, "display_board");
        this.registerTE(TileEntityDisplayLink.class, "display_link");
        this.registerTE(nl.melonstudios.create.tileentity.train.TileEntityBogey.class, "small_bogey");
        this.registerTE(nl.melonstudios.create.tileentity.train.TileEntityTrainStation.class, "track_station");
        this.registerTE(nl.melonstudios.create.tileentity.train.TileEntityTrackCurve.class, "track_curve");
        this.registerTE(nl.melonstudios.create.tileentity.train.TileEntityTrackCurveEnd.class, "track_curve_end");
        this.registerTE(TileEntitySaw.class, "saw");
        this.registerTE(TileEntitySawProcessing.class, "saw_processing");
        this.registerTE(TileEntityDeployer.class, "deployer");
        this.registerTE(TileEntityPlough.class, "plough");
        this.registerTE(TileEntityHarvester.class, "harvester");
        this.registerTE(TileEntityStorageInterface.class, "storage_interface");
        this.registerTE(TileEntityMillstone.class, "millstone");
        this.registerTE(TileEntityCrafter.class, "crafter");
        this.registerTE(TileEntityBlazeBurner.class, "blaze_burner");
        this.registerTE(TileEntityDepot.class, "depot");
        this.registerTE(TileEntityBasin.class, "basin");
        this.registerTE(TileEntityChute.class, "chute");
        this.registerTE(TileEntityBeltStraight.class, "belt_straight");
        this.registerTE(TileEntityBeltDiagonal.class, "belt_diagonal");
        this.registerTE(TileEntityItemDrain.class, "item_drain");
        this.registerTE(TileEntityFunnelWall.class, "funnel_wall");
        this.registerTE(TileEntityFunnelWallAdvanced.class, "funnel_wall_advanced");
        this.registerTE(nl.melonstudios.create.tileentity.funnel.TileEntityFunnelVertical.class, "funnel_vertical");
        this.registerTE(nl.melonstudios.create.tileentity.funnel.TileEntityFunnelVerticalAdvanced.class, "funnel_vertical_advanced");
        this.registerTE(nl.melonstudios.create.tileentity.TileEntityBeltTunnel.class, "andesite_tunnel");
        this.registerTE(nl.melonstudios.create.tileentity.TileEntityBrassTunnel.class, "brass_tunnel");
        this.registerTE(nl.melonstudios.create.tileentity.TileEntityEncasedCogwheel.class, "encased_cogwheel");
        this.registerTE(TileEntityRedstoneLinker.class, "redstone_linker");
        this.registerTE(nl.melonstudios.create.tileentity.redstone.TileEntityLecternController.class, "lectern_controller");
        this.registerTE(nl.melonstudios.create.tileentity.redstone.TileEntitySmartObserver.class, "content_observer");
        this.registerTE(nl.melonstudios.create.tileentity.redstone.TileEntityThresholdSwitch.class, "stockpile_switch");
        this.registerTE(nl.melonstudios.create.tileentity.redstone.TileEntityRedstoneContact.class, "redstone_contact");
        this.registerTE(nl.melonstudios.create.tileentity.redstone.TileEntityControllerRail.class, "controller_rail");
        this.registerTE(nl.melonstudios.create.tileentity.actor.TileEntityCartAssembler.class, "cart_assembler");
        // Create Legacy+ fluid extras + copycats
        this.registerTE(nl.melonstudios.create.tileentity.fluid.TileEntityFluidValve.class, "fluid_valve");
        this.registerTE(nl.melonstudios.create.tileentity.fluid.TileEntitySmartFluidPipe.class, "smart_fluid_pipe");
        this.registerTE(nl.melonstudios.create.tileentity.fluid.TileEntityEncasedFluidPipe.class, "encased_fluid_pipe");
        this.registerTE(nl.melonstudios.create.tileentity.fluid.TileEntityGlassFluidPipe.class, "glass_fluid_pipe");
        this.registerTE(nl.melonstudios.create.tileentity.fluid.TileEntityCopycat.class, "copycat");
        this.registerTE(nl.melonstudios.create.schematics.TileEntitySchematicTable.class, "schematic_table");
        this.registerTE(nl.melonstudios.create.schematics.TileEntitySchematicannon.class, "schematicannon");
    }
    public void registerEntityRenderers() {}

    public void pork() {}

    /** Create Simulated nameplate: open the name editor (client only) */
    public void openNameplateEditor(net.minecraft.util.math.BlockPos pos, String name) {}

    /** Clockwork combobulator: open its function screen (client only) */
    public void openCombobulator(net.minecraft.util.math.BlockPos pos) {}

    /** Clockwork plotting table: list the thinkable devices around it (client only) */
    public void openPlottingTable(net.minecraft.util.math.BlockPos pos) {}

    private void registerTE(Class<? extends TileEntity> te, String name) {
        GameRegistry.registerTileEntity(te, create(name));
    }

    public void spawnSoul(net.minecraft.world.World world, double x, double y, double z) {}
    /** Create AirFlowParticle for the encased fan at fanPos */
    public void spawnAirFlow(net.minecraft.world.World world, net.minecraft.util.math.BlockPos fanPos, double x, double y, double z) {}
    /** small cyan soul fire flame (1.12 has no SOUL_FIRE_FLAME particle) */
    public void spawnSoulFlame(net.minecraft.world.World world, double x, double y, double z, double mx, double my, double mz) {}

    public void spawnRedstoneFX(double x, double y, double z, double mx, double my, double mz, float size, float r, float g, float b) {

    }
    public void spawnItemFX(double x, double y, double z, double mx, double my, double mz, ItemStack stack) {
        this.spawnItemFX(x, y, z, mx, my, mz, Item.getIdFromItem(stack.getItem()), stack.getMetadata());
    }
    public void spawnItemFX(double x, double y, double z, double mx, double my, double mz, int id, int meta) {

    }
    public void millstoneFX(TileEntityMillstone millstone) {

    }
    public void mixerFX(TileEntityBasin basin, double x, double y, double z) {

    }

    public void initiatePonders() {}

    public void registerRecipeTypes() {
        RecipeRegistry.registerServer("create:pressing", PressingRecipes.instance);
        RecipeRegistry.registerServer("create:cutting", CuttingRecipes.instance);
        RecipeRegistry.registerServer("create:mixing", MixingRecipes.instance);
        RecipeRegistry.registerServer("create:deploying", DeployerRecipes.instance);
        RecipeRegistry.registerServer("create:sequence", SequencedRecipes.instance);
    }
}
