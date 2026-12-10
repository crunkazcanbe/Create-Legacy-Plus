package nl.melonstudios.create.init;

import com.melonstudios.melonlib.item.ItemBlockVariants;
import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.registries.GameData;
import nl.melonstudios.create.CreateLegacy;
import nl.melonstudios.create.block.*;
import nl.melonstudios.create.block.actor.*;
import nl.melonstudios.create.block.deco.*;
import nl.melonstudios.create.block.funnel.BlockFunnelWall;
import nl.melonstudios.create.block.generator.*;
import nl.melonstudios.create.block.redstone.BlockRedstoneLatch;
import nl.melonstudios.create.block.redstone.BlockRedstoneLinker;
import nl.melonstudios.create.block.redstone.BlockRedstoneToggleLatch;
import nl.melonstudios.create.item.ItemBlockBlazeBurner;
import nl.melonstudios.create.item.ItemBlockDepotActor;
import nl.melonstudios.create.item.ItemBlockSail;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.Objects;
import java.util.function.Function;

public final class BlockInit {
    public static void load() {}

    public static final ArrayList<Block> BLOCKS = new ArrayList<>();

    public static final BlockRender RENDER = registerBlock(new BlockRender());

    public static final BlockOre ORE = registerBlockWithItem(new BlockOre(), true);
    public static final BlockMetal METAL = registerBlockWithItem(BlockMetal.get(), true);

    //region Kinetics
    public static final BlockCasing CASING = registerBlockWithItem(new BlockCasing(), true);

    public static final BlockShaft SHAFT = registerBlockWithItem(new BlockShaft(Material.ROCK, MapColor.STONE));
    public static final BlockCogwheel COG_SMALL = registerBlockWithItem(new BlockCogwheel(MapColor.WOOD, SoundType.WOOD, false));
    public static final BlockCogwheel COG_LARGE = registerBlockWithItem(new BlockCogwheel(MapColor.WOOD, SoundType.WOOD, true));

    public static final BlockGearbox GEARBOX = registerBlockWithItem(new BlockGearbox(MapColor.WOOD, SoundType.WOOD), true);
    public static final BlockGearshift GEARSHIFT = (BlockGearshift)
            registerBlockWithItem(new BlockGearshift(MapColor.WOOD, SoundType.WOOD)
            .setRegistryName("gearshift").setUnlocalizedName("create.gearshift"));
    public static final BlockClutch CLUTCH = (BlockClutch)
            registerBlockWithItem(new BlockClutch(MapColor.WOOD, SoundType.WOOD)
            .setRegistryName("clutch").setUnlocalizedName("create.clutch"));
    // Encased shafts / cogwheels (Create Legacy+): made by right-clicking a shaft / cog with a casing, no item of their own
    public static final BlockEncasedShaft ANDESITE_ENCASED_SHAFT = registerBlock(new BlockEncasedShaft(false));
    public static final BlockEncasedShaft BRASS_ENCASED_SHAFT = registerBlock(new BlockEncasedShaft(true));
    public static final BlockEncasedCogwheel ANDESITE_ENCASED_COGWHEEL = registerBlock(new BlockEncasedCogwheel(false, false));
    public static final BlockEncasedCogwheel BRASS_ENCASED_COGWHEEL = registerBlock(new BlockEncasedCogwheel(true, false));
    public static final BlockEncasedCogwheel ANDESITE_ENCASED_LARGE_COGWHEEL = registerBlock(new BlockEncasedCogwheel(false, true));
    public static final BlockEncasedCogwheel BRASS_ENCASED_LARGE_COGWHEEL = registerBlock(new BlockEncasedCogwheel(true, true));

    public static final BlockHandCrank HAND_CRANK = registerBlockWithItem(new BlockHandCrank(MapColor.WOOD, SoundType.WOOD));
    public static final BlockWaterWheel WATER_WHEEL = registerBlockWithItem(new BlockWaterWheel(MapColor.WOOD, SoundType.WOOD));
    public static final BlockFurnaceEngine FURNACE_ENGINE = (BlockFurnaceEngine)
            registerBlockWithItem(new BlockFurnaceEngine()
            .setRegistryName("furnace_engine").setUnlocalizedName("create.furnace_engine"), true);
    public static final BlockCreativeMotor CREATIVE_MOTOR = (BlockCreativeMotor)
            registerBlockWithItem(new BlockCreativeMotor()
            .setRegistryName("creative_motor").setUnlocalizedName("create.creative_motor"));

    public static final BlockTurntable TURNTABLE = (BlockTurntable)
            registerBlockWithItem(new BlockTurntable(MapColor.WOOD, SoundType.WOOD)
            .setRegistryName("turntable").setUnlocalizedName("create.turntable"));
    public static final BlockBearing BEARING = (BlockBearing)
            registerBlockWithItem(new BlockBearing()
            .setRegistryName("bearing").setUnlocalizedName("create.bearing"));
    public static final BlockClockworkBearing CLOCKWORK_BEARING = (BlockClockworkBearing)
            registerBlockWithItem(new BlockClockworkBearing()
            .setRegistryName("clockwork_bearing").setUnlocalizedName("create.clockwork_bearing"));
    public static final BlockBearingWindmill BEARING_WINDMILL = (BlockBearingWindmill)
            registerBlockWithItem(new BlockBearingWindmill()
                    .setRegistryName("bearing_windmill").setUnlocalizedName("create.bearing_windmill"));

    public static final BlockChassisLinear CHASSIS_LINEAR = (BlockChassisLinear)
            registerBlockWithItem(new BlockChassisLinear()
            .setRegistryName("chassis_linear").setUnlocalizedName("create.chassis_linear"), true);
    public static final BlockChassisRadial CHASSIS_RADIAL = (BlockChassisRadial)
            registerBlockWithItem(new BlockChassisRadial()
            .setRegistryName("chassis_radial").setUnlocalizedName("create.chassis_radial"));

    public static final BlockSail SAIL_DOWN = registerBlock(new BlockSail(EnumFacing.DOWN));
    public static final BlockSail SAIL_UP = registerBlock(new BlockSail(EnumFacing.UP));
    public static final BlockSail SAIL_NORTH = registerBlock(new BlockSail(EnumFacing.NORTH));
    public static final BlockSail SAIL_SOUTH = registerBlock(new BlockSail(EnumFacing.SOUTH));
    public static final BlockSail SAIL_WEST = registerBlock(new BlockSail(EnumFacing.WEST));
    public static final BlockSail SAIL_EAST = registerBlock(new BlockSail(EnumFacing.EAST));
    //there is probably a better way to do this... oh well I'm not rewriting it all again
    public static final ItemBlockSail SAIL_ITEM = new ItemBlockSail(SAIL_DOWN);
    static {
        ItemInit.ITEMS.add(SAIL_ITEM);
        GameData.getBlockItemMap().forcePut(SAIL_DOWN, SAIL_ITEM);
        GameData.getBlockItemMap().forcePut(SAIL_UP, SAIL_ITEM);
        GameData.getBlockItemMap().forcePut(SAIL_NORTH, SAIL_ITEM);
        GameData.getBlockItemMap().forcePut(SAIL_SOUTH, SAIL_ITEM);
        GameData.getBlockItemMap().forcePut(SAIL_WEST, SAIL_ITEM);
        GameData.getBlockItemMap().forcePut(SAIL_EAST, SAIL_ITEM);
    }

    public static final BlockPistonPole PISTON_POLE = (BlockPistonPole)
            registerBlockWithItem(new BlockPistonPole()
            .setRegistryName("piston_pole").setUnlocalizedName("create.piston_pole"));
    public static final BlockMechanicalPistonHead PISTON_HEAD = (BlockMechanicalPistonHead)
            registerBlock(new BlockMechanicalPistonHead()
            .setRegistryName("piston_head").setUnlocalizedName("create.piston_head"));

    public static final BlockMechanicalPiston MECHANICAL_PISTON = (BlockMechanicalPiston)
            registerBlockWithItem(new BlockMechanicalPiston(false, false)
            .setRegistryName("mechanical_piston").setUnlocalizedName("create.mechanical_piston"));
    public static final BlockMechanicalPiston MECHANICAL_PISTON_STICKY = (BlockMechanicalPiston)
            registerBlockWithItem(new BlockMechanicalPiston(true, false)
            .setRegistryName("mechanical_piston_sticky").setUnlocalizedName("create.mechanical_piston_sticky"));
    public static final BlockMechanicalPiston MECHANICAL_PISTON_EXTENDED = (BlockMechanicalPiston)
            registerBlock(new BlockMechanicalPiston(false, true)
            .setRegistryName("mechanical_piston_extended").setUnlocalizedName("create.mechanical_piston"));
    public static final BlockMechanicalPiston MECHANICAL_PISTON_STICKY_EXTENDED = (BlockMechanicalPiston)
            registerBlock(new BlockMechanicalPiston(true, true)
            .setRegistryName("mechanical_piston_sticky_extended").setUnlocalizedName("create.mechanical_piston_sticky"));

    public static final BlockGauge SPEEDOMETER = (BlockGauge)
            registerBlockWithItem(new BlockGauge(MapColor.WOOD, SoundType.WOOD, BlockGauge.Type.SPEED)
            .setRegistryName("speedometer").setUnlocalizedName("create.speedometer"));
    public static final BlockGauge STRESSOMETER = (BlockGauge)
            registerBlockWithItem(new BlockGauge(MapColor.WOOD, SoundType.WOOD, BlockGauge.Type.STRESS)
            .setRegistryName("stressometer").setUnlocalizedName("create.stressometer"));

    public static final BlockPress PRESS = (BlockPress)
            registerBlockWithItem(new BlockPress(MapColor.WOOD, SoundType.METAL)
            .setRegistryName("press").setUnlocalizedName("create.press"),
            ItemBlockDepotActor::new);
    public static final BlockMixer MIXER = (BlockMixer)
            registerBlockWithItem(new BlockMixer()
            .setRegistryName("mixer").setUnlocalizedName("create.mixer"),
            ItemBlockDepotActor::new);

    public static final nl.melonstudios.create.block.train.BlockTrack TRACK = (nl.melonstudios.create.block.train.BlockTrack)
            registerBlockWithItem(new nl.melonstudios.create.block.train.BlockTrack().setRegistryName("track").setUnlocalizedName("create.track"));
    public static final nl.melonstudios.create.block.train.BlockTrackCurve TRACK_CURVE = (nl.melonstudios.create.block.train.BlockTrackCurve)
            registerBlockWithItem(new nl.melonstudios.create.block.train.BlockTrackCurve().setRegistryName("track_curve").setUnlocalizedName("create.track_curve"));
    public static final nl.melonstudios.create.block.train.BlockTrackCurveEnd TRACK_CURVE_END = (nl.melonstudios.create.block.train.BlockTrackCurveEnd)
            registerBlock(new nl.melonstudios.create.block.train.BlockTrackCurveEnd().setRegistryName("track_curve_end").setUnlocalizedName("create.track_curve_end"));
    public static final nl.melonstudios.create.block.train.BlockTrackSlope TRACK_SLOPE = (nl.melonstudios.create.block.train.BlockTrackSlope)
            registerBlockWithItem(new nl.melonstudios.create.block.train.BlockTrackSlope().setRegistryName("track_slope").setUnlocalizedName("create.track_slope"));
    public static final nl.melonstudios.create.block.train.BlockTrainControls TRAIN_CONTROLS = (nl.melonstudios.create.block.train.BlockTrainControls)
            registerBlockWithItem(new nl.melonstudios.create.block.train.BlockTrainControls().setRegistryName("train_controls").setUnlocalizedName("create.train_controls"));
    public static final nl.melonstudios.create.block.train.BlockTrainObserver TRACK_OBSERVER = (nl.melonstudios.create.block.train.BlockTrainObserver)
            registerBlockWithItem(new nl.melonstudios.create.block.train.BlockTrainObserver().setRegistryName("track_observer").setUnlocalizedName("create.track_observer"));
    public static final nl.melonstudios.create.block.train.BlockBogey SMALL_BOGEY = (nl.melonstudios.create.block.train.BlockBogey)
            registerBlockWithItem(new nl.melonstudios.create.block.train.BlockBogey().setRegistryName("small_bogey").setUnlocalizedName("create.small_bogey"));
    public static final nl.melonstudios.create.block.BlockBrassDiode PULSE_REPEATER = (nl.melonstudios.create.block.BlockBrassDiode)
            registerBlockWithItem(new nl.melonstudios.create.block.BlockBrassDiode(nl.melonstudios.create.block.BlockBrassDiode.Kind.REPEATER).setRegistryName("pulse_repeater").setUnlocalizedName("create.pulse_repeater"));
    public static final nl.melonstudios.create.block.BlockBrassDiode PULSE_EXTENDER = (nl.melonstudios.create.block.BlockBrassDiode)
            registerBlockWithItem(new nl.melonstudios.create.block.BlockBrassDiode(nl.melonstudios.create.block.BlockBrassDiode.Kind.EXTENDER).setRegistryName("pulse_extender").setUnlocalizedName("create.pulse_extender"));
    public static final nl.melonstudios.create.block.BlockBrassDiode PULSE_TIMER = (nl.melonstudios.create.block.BlockBrassDiode)
            registerBlockWithItem(new nl.melonstudios.create.block.BlockBrassDiode(nl.melonstudios.create.block.BlockBrassDiode.Kind.TIMER).setRegistryName("pulse_timer").setUnlocalizedName("create.pulse_timer"));
    public static final BlockRoseQuartzLamp ROSE_QUARTZ_LAMP = (BlockRoseQuartzLamp)
            registerBlockWithItem(new BlockRoseQuartzLamp().setRegistryName("rose_quartz_lamp").setUnlocalizedName("create.rose_quartz_lamp"));
    public static final nl.melonstudios.create.block.BlockCreateBell PECULIAR_BELL = (nl.melonstudios.create.block.BlockCreateBell)
            registerBlockWithItem(new nl.melonstudios.create.block.BlockCreateBell(false).setRegistryName("peculiar_bell").setUnlocalizedName("create.peculiar_bell"));
    public static final nl.melonstudios.create.block.BlockCreateBell HAUNTED_BELL = (nl.melonstudios.create.block.BlockCreateBell)
            registerBlockWithItem(new nl.melonstudios.create.block.BlockCreateBell(true).setRegistryName("haunted_bell").setUnlocalizedName("create.haunted_bell"));
    public static final nl.melonstudios.create.block.generator.BlockLargeWaterWheel LARGE_WATER_WHEEL = (nl.melonstudios.create.block.generator.BlockLargeWaterWheel)
            registerBlockWithItem(new nl.melonstudios.create.block.generator.BlockLargeWaterWheel().setRegistryName("large_water_wheel").setUnlocalizedName("create.large_water_wheel"));
    public static final nl.melonstudios.create.block.BlockSequencedGearshift SEQUENCED_GEARSHIFT = (nl.melonstudios.create.block.BlockSequencedGearshift)
            registerBlockWithItem(new nl.melonstudios.create.block.BlockSequencedGearshift().setRegistryName("sequenced_gearshift").setUnlocalizedName("create.sequenced_gearshift"));
    public static final nl.melonstudios.create.block.BlockItemHatch ITEM_HATCH = (nl.melonstudios.create.block.BlockItemHatch)
            registerBlockWithItem(new nl.melonstudios.create.block.BlockItemHatch().setRegistryName("item_hatch").setUnlocalizedName("create.item_hatch"));
    public static final nl.melonstudios.create.block.actor.BlockGantryShaft GANTRY_SHAFT = (nl.melonstudios.create.block.actor.BlockGantryShaft)
            registerBlockWithItem(new nl.melonstudios.create.block.actor.BlockGantryShaft().setRegistryName("gantry_shaft").setUnlocalizedName("create.gantry_shaft"));
    public static final nl.melonstudios.create.block.actor.BlockGantryCarriage GANTRY_CARRIAGE = (nl.melonstudios.create.block.actor.BlockGantryCarriage)
            registerBlockWithItem(new nl.melonstudios.create.block.actor.BlockGantryCarriage().setRegistryName("gantry_carriage").setUnlocalizedName("create.gantry_carriage"));
    public static final nl.melonstudios.create.block.BlockFlywheel FLYWHEEL = (nl.melonstudios.create.block.BlockFlywheel)
            registerBlockWithItem(new nl.melonstudios.create.block.BlockFlywheel().setRegistryName("flywheel").setUnlocalizedName("create.flywheel"));
    public static final nl.melonstudios.create.block.BlockChainDrive ENCASED_CHAIN_DRIVE = (nl.melonstudios.create.block.BlockChainDrive)
            registerBlockWithItem(new nl.melonstudios.create.block.BlockChainDrive().setRegistryName("encased_chain_drive").setUnlocalizedName("create.encased_chain_drive"));
    public static final nl.melonstudios.create.block.BlockChainGearshift ADJUSTABLE_CHAIN_GEARSHIFT = (nl.melonstudios.create.block.BlockChainGearshift)
            registerBlockWithItem(new nl.melonstudios.create.block.BlockChainGearshift().setRegistryName("adjustable_chain_gearshift").setUnlocalizedName("create.adjustable_chain_gearshift"));
    public static final nl.melonstudios.create.block.actor.BlockRopePulley ROPE_PULLEY = (nl.melonstudios.create.block.actor.BlockRopePulley)
            registerBlockWithItem(new nl.melonstudios.create.block.actor.BlockRopePulley().setRegistryName("rope_pulley").setUnlocalizedName("create.rope_pulley"));
    public static final nl.melonstudios.create.block.actor.BlockPulleyRope ROPE = (nl.melonstudios.create.block.actor.BlockPulleyRope)
            registerBlock(new nl.melonstudios.create.block.actor.BlockPulleyRope(false).setRegistryName("rope").setUnlocalizedName("create.rope"));
    public static final nl.melonstudios.create.block.actor.BlockPulleyRope PULLEY_MAGNET = (nl.melonstudios.create.block.actor.BlockPulleyRope)
            registerBlock(new nl.melonstudios.create.block.actor.BlockPulleyRope(true).setRegistryName("pulley_magnet").setUnlocalizedName("create.pulley_magnet"));
    public static final nl.melonstudios.create.block.BlockDeskBell DESK_BELL = (nl.melonstudios.create.block.BlockDeskBell)
            registerBlockWithItem(new nl.melonstudios.create.block.BlockDeskBell().setRegistryName("desk_bell").setUnlocalizedName("create.desk_bell"));
    public static final nl.melonstudios.create.block.BlockPlacard PLACARD = (nl.melonstudios.create.block.BlockPlacard)
            registerBlockWithItem(new nl.melonstudios.create.block.BlockPlacard().setRegistryName("placard").setUnlocalizedName("create.placard"));
    public static final nl.melonstudios.create.block.BlockAnalogLever ANALOG_LEVER = (nl.melonstudios.create.block.BlockAnalogLever)
            registerBlockWithItem(new nl.melonstudios.create.block.BlockAnalogLever().setRegistryName("analog_lever").setUnlocalizedName("create.analog_lever"));
    public static final nl.melonstudios.create.block.BlockSpout SPOUT = (nl.melonstudios.create.block.BlockSpout)
            registerBlockWithItem(new nl.melonstudios.create.block.BlockSpout().setRegistryName("spout").setUnlocalizedName("create.spout"));
    public static final BlockCreateTrapdoor TRAIN_TRAPDOOR = (BlockCreateTrapdoor)
            registerBlockWithItem(new BlockCreateTrapdoor(false).setRegistryName("train_trapdoor").setUnlocalizedName("create.train_trapdoor"));
    public static final BlockCreateTrapdoor FRAMED_GLASS_TRAPDOOR = (BlockCreateTrapdoor)
            registerBlockWithItem(new BlockCreateTrapdoor(true).setRegistryName("framed_glass_trapdoor").setUnlocalizedName("create.framed_glass_trapdoor"));
    public static final nl.melonstudios.create.block.train.BlockTrackSignal TRACK_SIGNAL = (nl.melonstudios.create.block.train.BlockTrackSignal)
            registerBlockWithItem(new nl.melonstudios.create.block.train.BlockTrackSignal().setRegistryName("track_signal").setUnlocalizedName("create.track_signal"));
    public static final nl.melonstudios.create.block.train.BlockTrainStation TRACK_STATION = (nl.melonstudios.create.block.train.BlockTrainStation)
            registerBlockWithItem(new nl.melonstudios.create.block.train.BlockTrainStation().setRegistryName("track_station").setUnlocalizedName("create.track_station"));
    public static final BlockFlapDisplay DISPLAY_BOARD = (BlockFlapDisplay)
            registerBlockWithItem(new BlockFlapDisplay().setRegistryName("display_board").setUnlocalizedName("create.display_board"));
    public static final BlockDisplayLink DISPLAY_LINK = (BlockDisplayLink)
            registerBlockWithItem(new BlockDisplayLink().setRegistryName("display_link").setUnlocalizedName("create.display_link"));
    public static final BlockCuckooClock CUCKOO_CLOCK = (BlockCuckooClock)
            registerBlockWithItem(new BlockCuckooClock().setRegistryName("cuckoo_clock").setUnlocalizedName("create.cuckoo_clock"));
    public static final BlockSlidingDoor TRAIN_SLIDING_DOOR = (BlockSlidingDoor)
            registerBlock(new BlockSlidingDoor().setRegistryName("train_sliding_door").setUnlocalizedName("create.train_sliding_door"));
    public static final BlockSlidingDoor ANDESITE_SLIDING_DOOR = (BlockSlidingDoor)
            registerBlock(new BlockSlidingDoor().setRegistryName("andesite_sliding_door").setUnlocalizedName("create.andesite_sliding_door"));
    public static final BlockSlidingDoor BRASS_SLIDING_DOOR = (BlockSlidingDoor)
            registerBlock(new BlockSlidingDoor().setRegistryName("brass_sliding_door").setUnlocalizedName("create.brass_sliding_door"));
    public static final BlockSlidingDoor COPPER_SLIDING_DOOR = (BlockSlidingDoor)
            registerBlock(new BlockSlidingDoor().setRegistryName("copper_sliding_door").setUnlocalizedName("create.copper_sliding_door"));
    static {
        ItemInit.doorItem(TRAIN_SLIDING_DOOR, "train");
        ItemInit.doorItem(ANDESITE_SLIDING_DOOR, "andesite");
        ItemInit.doorItem(BRASS_SLIDING_DOOR, "brass");
        ItemInit.doorItem(COPPER_SLIDING_DOOR, "copper");
    }
    public static final BlockNixieTube NIXIE_TUBE = (BlockNixieTube)
            registerBlockWithItem(new BlockNixieTube().setRegistryName("nixie_tube").setUnlocalizedName("create.nixie_tube"));
    public static final BlockWeightedEjector WEIGHTED_EJECTOR = (BlockWeightedEjector)
            registerBlockWithItem(new BlockWeightedEjector().setRegistryName("weighted_ejector").setUnlocalizedName("create.weighted_ejector"));
    public static final BlockPortableStorageInterface PORTABLE_STORAGE_INTERFACE = (BlockPortableStorageInterface)
            registerBlockWithItem(new BlockPortableStorageInterface().setRegistryName("portable_storage_interface").setUnlocalizedName("create.portable_storage_interface"));
    public static final BlockItemVault ITEM_VAULT = (BlockItemVault)
            registerBlockWithItem(new BlockItemVault().setRegistryName("item_vault").setUnlocalizedName("create.item_vault"));
    public static final BlockRotationSpeedController ROTATION_SPEED_CONTROLLER = (BlockRotationSpeedController)
            registerBlockWithItem(new BlockRotationSpeedController().setRegistryName("rotation_speed_controller").setUnlocalizedName("create.rotation_speed_controller"));
    public static final BlockSteamWhistle STEAM_WHISTLE = (BlockSteamWhistle)
            registerBlockWithItem(new BlockSteamWhistle().setRegistryName("steam_whistle").setUnlocalizedName("create.steam_whistle"));
    public static final BlockWhistleExtension STEAM_WHISTLE_EXTENSION = (BlockWhistleExtension)
            registerBlock(new BlockWhistleExtension().setRegistryName("steam_whistle_extension").setUnlocalizedName("create.steam_whistle_extension"));
    public static final BlockStockLink STOCK_LINK = (BlockStockLink)
            registerBlockWithItem(new BlockStockLink().setRegistryName("stock_link").setUnlocalizedName("create.stock_link"));
    public static final BlockStockTicker STOCK_TICKER = (BlockStockTicker)
            registerBlockWithItem(new BlockStockTicker().setRegistryName("stock_ticker").setUnlocalizedName("create.stock_ticker"));
    public static final BlockFrogport FROGPORT = (BlockFrogport)
            registerBlockWithItem(new BlockFrogport().setRegistryName("package_frogport").setUnlocalizedName("create.package_frogport"));
    public static final BlockChainConveyor CHAIN_CONVEYOR = (BlockChainConveyor)
            registerBlockWithItem(new BlockChainConveyor().setRegistryName("chain_conveyor").setUnlocalizedName("create.chain_conveyor"));
    public static final BlockPackager PACKAGER = (BlockPackager)
            registerBlockWithItem(new BlockPackager().setRegistryName("packager").setUnlocalizedName("create.packager"));
    public static final BlockSteamEngine STEAM_ENGINE = (BlockSteamEngine)
            registerBlockWithItem(new BlockSteamEngine().setRegistryName("steam_engine").setUnlocalizedName("create.steam_engine"));
    public static final BlockHosePulley HOSE_PULLEY = (BlockHosePulley)
            registerBlockWithItem(new BlockHosePulley().setRegistryName("hose_pulley").setUnlocalizedName("create.hose_pulley"));
    public static final BlockFluidPipe FLUID_PIPE = (BlockFluidPipe)
            registerBlockWithItem(new BlockFluidPipe().setRegistryName("fluid_pipe").setUnlocalizedName("create.fluid_pipe"));
    public static final BlockMechanicalPump MECHANICAL_PUMP = (BlockMechanicalPump)
            registerBlockWithItem(new BlockMechanicalPump(Material.IRON, MapColor.ADOBE)
            .setRegistryName("mechanical_pump").setUnlocalizedName("create.mechanical_pump"));
    public static final BlockFluidTank FLUID_TANK = (BlockFluidTank)
            registerBlockWithItem(new BlockFluidTank().setRegistryName("fluid_tank").setUnlocalizedName("create.fluid_tank"));
    public static final BlockMechanicalArm MECHANICAL_ARM = (BlockMechanicalArm)
            registerBlockWithItem(new BlockMechanicalArm(Material.IRON, MapColor.GOLD)
            .setRegistryName("mechanical_arm").setUnlocalizedName("create.mechanical_arm"));
    public static final BlockCrushingWheel CRUSHING_WHEEL = (BlockCrushingWheel)
            registerBlockWithItem(new BlockCrushingWheel(Material.ROCK, MapColor.STONE)
            .setRegistryName("crushing_wheel").setUnlocalizedName("create.crushing_wheel"));
    public static final BlockEncasedFan ENCASED_FAN = (BlockEncasedFan)
            registerBlockWithItem(new BlockEncasedFan(Material.ROCK, MapColor.STONE)
            .setRegistryName("encased_fan").setUnlocalizedName("create.encased_fan"));
    public static final BlockDrill DRILL = (BlockDrill)
            registerBlockWithItem(new BlockDrill(MapColor.STONE, SoundType.METAL)
            .setRegistryName("drill").setUnlocalizedName("create.drill"));
    public static final BlockSaw SAW = (BlockSaw)
            registerBlockWithItem(new BlockSaw(MapColor.IRON, SoundType.METAL)
            .setRegistryName("saw").setUnlocalizedName("create.saw"));
    public static final BlockDeployer DEPLOYER = (BlockDeployer)
            registerBlockWithItem(new BlockDeployer(MapColor.STONE, SoundType.WOOD)
            .setRegistryName("deployer").setUnlocalizedName("create.deployer"),
            ItemBlockDepotActor::new);

    public static final BlockAutoFarm AUTO_FARM = (BlockAutoFarm)
            registerBlockWithItem(new BlockAutoFarm()
            .setRegistryName("auto_farm").setUnlocalizedName("create.auto_farm"), true);
    public static final BlockContraptionInterface CONTRAPTION_INTERFACE = (BlockContraptionInterface)
            registerBlockWithItem(new BlockContraptionInterface()
            .setRegistryName("contraption_interface").setUnlocalizedName("create.contraption_interface"), true);

    public static final BlockMillstone MILLSTONE = (BlockMillstone)
            registerBlockWithItem(new BlockMillstone(Material.ROCK, MapColor.STONE)
            .setRegistryName("millstone").setUnlocalizedName("create.millstone"));

    public static final BlockCrafter CRAFTER = (BlockCrafter)
            registerBlockWithItem(new BlockCrafter()
            .setRegistryName("crafter").setUnlocalizedName("create.crafter"));

    public static final BlockBlazeBurner BLAZE_BURNER = (BlockBlazeBurner)
            registerBlockWithItem(new BlockBlazeBurner()
            .setRegistryName("blaze_burner").setUnlocalizedName("create.blaze_burner"),
            ItemBlockBlazeBurner::new);

    public static final BlockDepot DEPOT = (BlockDepot)
            registerBlockWithItem(new BlockDepot()
            .setRegistryName("depot").setUnlocalizedName("create.depot"));
    public static final BlockBasin BASIN = (BlockBasin)
            registerBlockWithItem(new BlockBasin()
            .setRegistryName("basin").setUnlocalizedName("create.basin"));
    public static final BlockChute CHUTE = (BlockChute)
            registerBlockWithItem(new BlockChute()
            .setRegistryName("chute").setUnlocalizedName("create.chute"));

    public static final BlockBeltStraight BELT_STRAIGHT = (BlockBeltStraight)
            registerBlock(new BlockBeltStraight()
            .setRegistryName("belt_straight").setUnlocalizedName("create.belt"));
    public static final nl.melonstudios.create.block.actor.BlockBeltDiagonal BELT_DIAGONAL = (nl.melonstudios.create.block.actor.BlockBeltDiagonal)
            registerBlock(new nl.melonstudios.create.block.actor.BlockBeltDiagonal()
            .setRegistryName("belt_diagonal").setUnlocalizedName("create.belt"));

    public static final BlockItemDrain ITEM_DRAIN = (BlockItemDrain)
            registerBlockWithItem(new BlockItemDrain()
            .setRegistryName("item_drain").setUnlocalizedName("create.item_drain"));

    public static final BlockFunnelWall FUNNEL_ANDESITE_WALL = (BlockFunnelWall)
            registerBlock(new BlockFunnelWall("andesite", false)
            .setRegistryName("funnel_andesite_wall").setUnlocalizedName("create.funnel_andesite"));
    public static final BlockFunnelWall FUNNEL_BRASS_WALL = (BlockFunnelWall)
            registerBlock(new BlockFunnelWall("brass", true)
            .setRegistryName("funnel_brass_wall").setUnlocalizedName("create.funnel_brass"));
    public static final nl.melonstudios.create.block.funnel.BlockFunnelVertical FUNNEL_ANDESITE_VERTICAL = (nl.melonstudios.create.block.funnel.BlockFunnelVertical)
            registerBlock(new nl.melonstudios.create.block.funnel.BlockFunnelVertical("andesite", false)
            .setRegistryName("funnel_andesite_vertical").setUnlocalizedName("create.funnel_andesite"));
    public static final nl.melonstudios.create.block.funnel.BlockFunnelVertical FUNNEL_BRASS_VERTICAL = (nl.melonstudios.create.block.funnel.BlockFunnelVertical)
            registerBlock(new nl.melonstudios.create.block.funnel.BlockFunnelVertical("brass", true)
            .setRegistryName("funnel_brass_vertical").setUnlocalizedName("create.funnel_brass"));
    // Belt tunnels (Create Legacy+)
    public static final BlockBeltTunnel ANDESITE_TUNNEL = registerBlockWithItem(new BlockBeltTunnel("andesite", MapColor.STONE));
    public static final BlockBrassTunnel BRASS_TUNNEL = registerBlockWithItem(new BlockBrassTunnel());
    //endregion

    //region Redstone components
    public static final BlockRedstoneLatch LATCH = (BlockRedstoneLatch)
            registerBlockWithItem(new BlockRedstoneLatch(false)
            .setRegistryName("latch").setUnlocalizedName("create.latch"));
    public static final BlockRedstoneLatch LATCH_POWERED = (BlockRedstoneLatch)
            registerBlock(new BlockRedstoneLatch(true)
                    .setRegistryName("latch_powered").setUnlocalizedName("create.latch"));

    public static final BlockRedstoneToggleLatch TOGGLE_LATCH = (BlockRedstoneToggleLatch)
            registerBlockWithItem(new BlockRedstoneToggleLatch(false)
            .setRegistryName("toggle_latch").setUnlocalizedName("create.toggle_latch"));
    public static final BlockRedstoneToggleLatch TOGGLE_LATCH_POWERED = (BlockRedstoneToggleLatch)
            registerBlock(new BlockRedstoneToggleLatch(true)
            .setRegistryName("toggle_latch_powered").setUnlocalizedName("create.toggle_latch"));

    public static final BlockRedstoneLinker REDSTONE_LINKER = (BlockRedstoneLinker)
            registerBlockWithItem(new BlockRedstoneLinker(false)
            .setRegistryName("redstone_linker").setUnlocalizedName("create.redstone_linker"));
    public static final BlockRedstoneLinker REDSTONE_LINKER_RECEIVER = (BlockRedstoneLinker)
            registerBlock(new BlockRedstoneLinker(true)
            .setRegistryName("redstone_linker_receiving").setUnlocalizedName("create.redstone_linker"));
    /** 1.14 lectern; holds a Linked Controller (Create's Lectern Controller) */
    public static final nl.melonstudios.create.block.redstone.BlockLectern LECTERN = registerBlockWithItem(new nl.melonstudios.create.block.redstone.BlockLectern());
    // Create's redstone + minecart group: Smart Observer, Threshold Switch, Redstone Contact, Controller Rail, Cart Assembler
    public static final nl.melonstudios.create.block.redstone.BlockSmartObserver CONTENT_OBSERVER = (nl.melonstudios.create.block.redstone.BlockSmartObserver)
            registerBlockWithItem(new nl.melonstudios.create.block.redstone.BlockSmartObserver().setRegistryName("content_observer").setUnlocalizedName("create.content_observer"));
    public static final nl.melonstudios.create.block.redstone.BlockThresholdSwitch STOCKPILE_SWITCH = (nl.melonstudios.create.block.redstone.BlockThresholdSwitch)
            registerBlockWithItem(new nl.melonstudios.create.block.redstone.BlockThresholdSwitch().setRegistryName("stockpile_switch").setUnlocalizedName("create.stockpile_switch"));
    public static final nl.melonstudios.create.block.redstone.BlockRedstoneContact REDSTONE_CONTACT = (nl.melonstudios.create.block.redstone.BlockRedstoneContact)
            registerBlockWithItem(new nl.melonstudios.create.block.redstone.BlockRedstoneContact().setRegistryName("redstone_contact").setUnlocalizedName("create.redstone_contact"));
    public static final nl.melonstudios.create.block.redstone.BlockControllerRail CONTROLLER_RAIL = (nl.melonstudios.create.block.redstone.BlockControllerRail)
            registerBlockWithItem(new nl.melonstudios.create.block.redstone.BlockControllerRail().setRegistryName("controller_rail").setUnlocalizedName("create.controller_rail"));
    public static final nl.melonstudios.create.block.actor.BlockCartAssembler CART_ASSEMBLER = (nl.melonstudios.create.block.actor.BlockCartAssembler)
            registerBlockWithItem((nl.melonstudios.create.block.actor.BlockCartAssembler) new nl.melonstudios.create.block.actor.BlockCartAssembler().setRegistryName("cart_assembler").setUnlocalizedName("create.cart_assembler"),
                    nl.melonstudios.create.item.ItemBlockCartAssembler::new);
    //endregion

    //region Schematics (nl.melonstudios.create.schematics)
    public static final nl.melonstudios.create.schematics.BlockSchematicTable SCHEMATIC_TABLE = registerBlockWithItem(new nl.melonstudios.create.schematics.BlockSchematicTable());
    public static final nl.melonstudios.create.schematics.BlockSchematicannon SCHEMATICANNON = registerBlockWithItem(new nl.melonstudios.create.schematics.BlockSchematicannon());
    //endregion

    //region Decorations
    public static final BlockFramedGlass FRAMED_GLASS = registerBlockWithItem(new BlockFramedGlass(), true);
    public static final BlockWindowWood WINDOW_WOOD = registerBlockWithItem(new BlockWindowWood(), true);
    public static final BlockWindowIron WINDOW_IRON = registerBlockWithItem(new BlockWindowIron(), true);

    public static final BlockPouf POUF = (BlockPouf)
            registerBlockWithItem(new BlockPouf()
            .setRegistryName("pouf").setUnlocalizedName("create.pouf"), true);

    public static final BlockOrestone ORESTONE = registerBlockWithItem(new BlockOrestone("natural"), true);
    public static final BlockOrestone ORESTONE_CUT = registerBlockWithItem(new BlockOrestone("cut"), true);
    public static final BlockOrestone ORESTONE_POLISHED = registerBlockWithItem(new BlockOrestone("polished"), true);
    public static final BlockOrestone ORESTONE_BRICKS = registerBlockWithItem(new BlockOrestone("bricks"), true);
    public static final BlockOrestone ORESTONE_BRICKS_FANCY = registerBlockWithItem(new BlockOrestone("bricks_fancy"), true);
    public static final BlockOrestone ORESTONE_LAYERED = registerBlockWithItem(new BlockOrestone("layered"), true);
    public static final BlockOrestonePillar ORESTONE_PILLAR_X = registerBlock(new BlockOrestonePillar(EnumFacing.Axis.X));
    public static final BlockOrestonePillar ORESTONE_PILLAR_Y = registerBlockWithItem(new BlockOrestonePillar(EnumFacing.Axis.Y), true);
    public static final BlockOrestonePillar ORESTONE_PILLAR_Z = registerBlock(new BlockOrestonePillar(EnumFacing.Axis.Z));
    //endregion

    //region Create Legacy+ fluid extras + decoration group (tools/gen_fluids_deco.py makes the assets)
    public static final nl.melonstudios.create.block.fluid.BlockFluidValve FLUID_VALVE = (nl.melonstudios.create.block.fluid.BlockFluidValve)
            registerBlockWithItem(new nl.melonstudios.create.block.fluid.BlockFluidValve().setRegistryName("fluid_valve").setUnlocalizedName("create.fluid_valve"));
    public static final nl.melonstudios.create.block.fluid.BlockModelOnly FLUID_VALVE_HANDLE = (nl.melonstudios.create.block.fluid.BlockModelOnly)
            registerBlock(new nl.melonstudios.create.block.fluid.BlockModelOnly().setRegistryName("fluid_valve_handle").setUnlocalizedName("create.fluid_valve"));
    public static final nl.melonstudios.create.block.fluid.BlockSmartFluidPipe SMART_FLUID_PIPE = (nl.melonstudios.create.block.fluid.BlockSmartFluidPipe)
            registerBlockWithItem(new nl.melonstudios.create.block.fluid.BlockSmartFluidPipe().setRegistryName("smart_fluid_pipe").setUnlocalizedName("create.smart_fluid_pipe"));
    public static final nl.melonstudios.create.block.fluid.BlockEncasedFluidPipe ENCASED_FLUID_PIPE = (nl.melonstudios.create.block.fluid.BlockEncasedFluidPipe)
            registerBlock(new nl.melonstudios.create.block.fluid.BlockEncasedFluidPipe().setRegistryName("encased_fluid_pipe").setUnlocalizedName("create.encased_fluid_pipe"));
    public static final nl.melonstudios.create.block.fluid.BlockGlassFluidPipe GLASS_FLUID_PIPE = (nl.melonstudios.create.block.fluid.BlockGlassFluidPipe)
            registerBlock(new nl.melonstudios.create.block.fluid.BlockGlassFluidPipe().setRegistryName("glass_fluid_pipe").setUnlocalizedName("create.glass_fluid_pipe"));

    public static final BlockMetalBars ANDESITE_BARS = registerBlockWithItem(new BlockMetalBars("andesite_bars", false));
    public static final BlockMetalBars BRASS_BARS = registerBlockWithItem(new BlockMetalBars("brass_bars", false));
    public static final BlockMetalBars COPPER_BARS = registerBlockWithItem(new BlockMetalBars("copper_bars", false));
    public static final BlockMetalLadder ANDESITE_LADDER = registerBlockWithItem(new BlockMetalLadder("andesite_ladder"));
    public static final BlockMetalLadder BRASS_LADDER = registerBlockWithItem(new BlockMetalLadder("brass_ladder"));
    public static final BlockMetalLadder COPPER_LADDER = registerBlockWithItem(new BlockMetalLadder("copper_ladder"));
    public static final BlockMetalScaffolding ANDESITE_SCAFFOLDING = registerBlockWithItem(new BlockMetalScaffolding("andesite_scaffolding", MapColor.STONE), BlockMetalScaffolding.ItemScaffolding::new);
    public static final BlockMetalScaffolding BRASS_SCAFFOLDING = registerBlockWithItem(new BlockMetalScaffolding("brass_scaffolding", MapColor.GOLD), BlockMetalScaffolding.ItemScaffolding::new);
    public static final BlockMetalScaffolding COPPER_SCAFFOLDING = registerBlockWithItem(new BlockMetalScaffolding("copper_scaffolding", MapColor.ADOBE), BlockMetalScaffolding.ItemScaffolding::new);
    public static final BlockGirder METAL_GIRDER = registerBlockWithItem(new BlockGirder());
    public static final BlockGirderEncasedShaft METAL_GIRDER_ENCASED_SHAFT = registerBlock(new BlockGirderEncasedShaft());
    public static final BlockBracket WOODEN_BRACKET = registerBlockWithItem(new BlockBracket(false), BlockBracket.ItemBracket::new);
    public static final BlockBracket METAL_BRACKET = registerBlockWithItem(new BlockBracket(true), BlockBracket.ItemBracket::new);
    public static final BlockCopycat.Panel COPYCAT_PANEL = registerBlockWithItem(new BlockCopycat.Panel());
    public static final BlockCopycat.Step COPYCAT_STEP = registerBlockWithItem(new BlockCopycat.Step());
    public static final BlockCopycat.Bars COPYCAT_BARS = registerBlockWithItem(new BlockCopycat.Bars());
    public static final BlockDecoSimple REFINED_RADIANCE_CASING = registerBlockWithItem(new BlockDecoSimple("refined_radiance_casing", Material.WOOD, MapColor.SNOW, SoundType.WOOD, 2.0F, "axe", 0));
    public static final BlockDecoSimple SHADOW_STEEL_CASING = registerBlockWithItem(new BlockDecoSimple("shadow_steel_casing", Material.WOOD, MapColor.BLACK, SoundType.WOOD, 2.0F, "axe", 0));
    public static final BlockDecoSimple INDUSTRIAL_IRON_BLOCK = registerBlockWithItem(new BlockDecoSimple("industrial_iron_block", Material.IRON, MapColor.GRAY, SoundType.METAL, 3.0F, "pickaxe", 1));
    public static final BlockDecoSimple WEATHERED_IRON_BLOCK = registerBlockWithItem(new BlockDecoSimple("weathered_iron_block", Material.IRON, MapColor.GRAY, SoundType.METAL, 3.0F, "pickaxe", 1));
    public static final BlockDecoSimple.Pillar ROSE_QUARTZ_BLOCK = registerBlockWithItem(new BlockDecoSimple.Pillar("rose_quartz_block"));
    public static final BlockDecoSimple ROSE_QUARTZ_TILES = registerBlockWithItem(new BlockDecoSimple("rose_quartz_tiles", Material.ROCK, MapColor.PINK, SoundType.STONE, 1.5F, "pickaxe", 0));
    public static final BlockDecoSimple SMALL_ROSE_QUARTZ_TILES = registerBlockWithItem(new BlockDecoSimple("small_rose_quartz_tiles", Material.ROCK, MapColor.PINK, SoundType.STONE, 1.5F, "pickaxe", 0));
    public static final BlockDecoSimple EXPERIENCE_BLOCK = registerBlockWithItem(new BlockDecoSimple("experience_block", Material.IRON, MapColor.GREEN, SoundType.GLASS, 3.0F, "pickaxe", 0).experience());
    public static final BlockMetalBars[] GLASS_PANES = {
            registerBlockWithItem(new BlockMetalBars("framed_glass_pane", true)),
            registerBlockWithItem(new BlockMetalBars("horizontal_framed_glass_pane", true)),
            registerBlockWithItem(new BlockMetalBars("vertical_framed_glass_pane", true)),
            registerBlockWithItem(new BlockMetalBars("tiled_glass_pane", true)),
            registerBlockWithItem(new BlockMetalBars("oak_window_pane", true)),
            registerBlockWithItem(new BlockMetalBars("spruce_window_pane", true)),
            registerBlockWithItem(new BlockMetalBars("birch_window_pane", true)),
            registerBlockWithItem(new BlockMetalBars("jungle_window_pane", true)),
            registerBlockWithItem(new BlockMetalBars("acacia_window_pane", true)),
            registerBlockWithItem(new BlockMetalBars("dark_oak_window_pane", true)),
            registerBlockWithItem(new BlockMetalBars("ornate_iron_window_pane", true)),
            registerBlockWithItem(new BlockMetalBars("industrial_iron_window_pane", true)),
            registerBlockWithItem(new BlockMetalBars("weathered_iron_window_pane", true)),
    };
    public static final BlockFramedGlassDoor FRAMED_GLASS_DOOR = registerBlock(new BlockFramedGlassDoor());
    static {
        net.minecraft.item.Item door = new net.minecraft.item.ItemDoor(FRAMED_GLASS_DOOR).setRegistryName("framed_glass_door")
                .setUnlocalizedName("create.framed_glass_door").setCreativeTab(ItemInit.TAB_CREATE_DECORATIONS);
        FRAMED_GLASS_DOOR.setItem(door);
        ItemInit.ITEMS.add(door);
    }
    //endregion

    private static <T extends Block> T registerBlock(T block) {
        BLOCKS.add(block);
        return block;
    }
    private static <T extends Block> T registerBlockWithItem(@Nonnull T block, @Nonnull Item item) {
        BLOCKS.add(block);
        ItemInit.ITEMS.add(item);
        return block;
    }
    private static <T extends Block> T registerBlockWithItem(@Nonnull T block, boolean variants) {
        Objects.requireNonNull(block.getRegistryName(), "Block has no registry name!!");
        if (variants) return registerBlockWithItem(block, new ItemBlockVariants(block).setRegistryName(block.getRegistryName()));
        return registerBlockWithItem(block, new ItemBlock(block).setRegistryName(block.getRegistryName()));
    }
    private static <T extends Block> T registerBlockWithItem(@Nonnull T block) {
        return registerBlockWithItem(block, false);
    }
    private static <T extends Block> T registerBlockWithItem(@Nonnull T block, Function<T, ? extends Item> item) {
        Objects.requireNonNull(block.getRegistryName(), "Block has no registry name!!");
        return registerBlockWithItem(block, item.apply(block).setRegistryName(block.getRegistryName()));
    }

    public static void registerTileEntities() {
        CreateLegacy.proxy.registerTileEntities();
    }
}
