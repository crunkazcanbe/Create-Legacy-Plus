package nl.melonstudios.create.nuclear;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.registry.GameRegistry;
import nl.melonstudios.create.util.ModTabs;

import java.util.ArrayList;
import java.util.List;

/**
 * Create: Going Nuclear (Ordektif, CurseForge 1732437) - its boiling water reactor, control desk and stackable steam
 * turbines, as a Create Legacy+ add-on. The original is All Rights Reserved (custom licence: no decompiling, no derivative
 * works), so this is our own code and our own art: the features, layout and look follow its public description and
 * gameplay videos only. Art: tools/gen_going_nuclear.py. Port notes: ~/mc-mods/research/going-nuclear-port.md
 */
@Mod.EventBusSubscriber(modid = "create")
public final class Nuclear {
    private Nuclear() { }

    public static final int GUI_ID = 40;
    public static final List<Block> BLOCKS = new ArrayList<>();
    public static final List<Item> ITEMS = new ArrayList<>();
    public static final CreativeTabs TAB = new ModTabs("create_nuclear", () -> new ItemStack(Nuclear.FUEL_CHANNEL));

    /** steam: another mod's "steam" fluid wins, the reactor and turbines take any fluid of that name */
    public static final Fluid STEAM = steam();

    public static final Block CASING = add(new NucBlocks.Wall(false), "fission_reactor_casing"), GLASS = add(new NucBlocks.Wall(true), "fission_reactor_glass"),
            FUEL_CHANNEL = add(new NucBlocks.Channel(), "reactor_fuel_channel"), GRAPHITE = add(new NucBlocks.Plain(Material.ROCK, 0), "graphite_moderator"),
            ROD_DRIVE = add(new NucBlocks.RodDrive(), "control_rod_drive"), CONTROLLER = add(new NucBlocks.Controller(), "reactor_controller"),
            NOZZLE = add(new NucBlocks.Nozzle(), "reactor_nozzle"), DESK = add(new NucBlocks.Desk(), "reactor_control_desk"),
            STACK = add(new NucBlocks.Stack(), "reactor_stack"), TURBINE = add(new NucBlocks.Turbine(), "steam_turbine"),
            TURBINE_CASING = add(new NucBlocks.TurbineCasing(), "steam_turbine_casing");
    /** a melted core leaves Create: New Age's corium (same pack, same block) */
    public static final Block CORIUM = nl.melonstudios.create.newage.NAInit.CORIUM;

    public static final Item FUEL_ROD = item(new NucBlocks.RodItem(false), "uranium_fuel_rod"), DEPLETED_ROD = item(new NucBlocks.RodItem(true), "depleted_fuel_rod");

    private static Fluid steam() {
        Fluid f = FluidRegistry.getFluid("steam");
        if (f == null) {
            f = new Fluid("steam", new ResourceLocation("create:fluid/steam_still"), new ResourceLocation("create:fluid/steam_flowing"))
                    .setUnlocalizedName("create.steam").setGaseous(true).setDensity(-100).setTemperature(573).setViscosity(200);
            FluidRegistry.registerFluid(f);
        }
        return f;
    }

    static boolean isSteam(Fluid f) { return f != null && (f == STEAM || f.getName().equals("steam")); }

    private static <T extends Block> T add(T b, String name) {
        b.setRegistryName("create", name).setUnlocalizedName("create." + name).setCreativeTab(TAB);
        BLOCKS.add(b);
        ITEMS.add(new ItemBlock(b).setRegistryName("create", name));
        return b;
    }
    private static Item item(Item i, String name) {
        i.setRegistryName("create", name).setUnlocalizedName("create." + name).setCreativeTab(TAB);
        ITEMS.add(i);
        return i;
    }

    @SubscribeEvent
    public static void blocks(RegistryEvent.Register<Block> e) {
        for (Block b : BLOCKS) e.getRegistry().register(b);
        te(ReactorTE.class, "reactor_core"); te(NucTiles.NozzleTE.class, "reactor_nozzle"); te(NucTiles.DeskTE.class, "reactor_control_desk");
        te(NucTiles.TurbineTE.class, "steam_turbine"); te(NucTiles.CasingTE.class, "steam_turbine_casing");
    }
    private static void te(Class<? extends TileEntity> c, String n) { GameRegistry.registerTileEntity(c, new ResourceLocation("create", n)); }

    @SubscribeEvent
    public static void items(RegistryEvent.Register<Item> e) {
        for (Item i : ITEMS) e.getRegistry().register(i);
        for (Block b : BLOCKS) com.melonstudios.melonlib.blockdict.BlockDictionary.registerOre("create:wrenchPickup", b, true);
    }

    // ---- GUI (CreateGuiHandler delegates GUI_ID here)
    public static Object serverGui(EntityPlayer p, World w, int x, int y, int z) {
        TileEntity te = w.getTileEntity(new BlockPos(x, y, z));
        return te instanceof NucTiles.DeskTE ? new DeskContainer((NucTiles.DeskTE) te) : null;
    }
    public static Object clientGui(Object container) {
        return container instanceof DeskContainer ? new DeskGui((DeskContainer) container) : null;
    }
}
