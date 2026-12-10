package nl.melonstudios.create.loconautics;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import nl.melonstudios.create.aeronautics.AeroInit;

import javax.annotation.Nullable;

/**
 * Create: Loconautics part 2 (physics trains) - "Based on Create: Loconautics by Lycoris (MIT)". Every train car is a
 * Valkyrien Skies ship (our Aeronautics physics base, Rifted Valkyrium) held on our tracks by wheel / flange contact
 * forces. Loconautics' own physics engine (Sable) is PolyForm Shield and is not used. Without VS nothing here registers
 * and part 1 keeps working: this class never touches a VS class itself (everything that does sits in LocoPhys,
 * PhysTrain, PhysBogey, PhysParts, which the JVM only loads after {@link #enabled()} said yes).
 * Plan + status: ~/mc-mods/research/loconautics-port.md (PART 2 rows).
 */
@Mod.EventBusSubscriber(modid = "create")
public final class LocoPhysInit {
    private LocoPhysInit() { }

    public static boolean enabled() { return AeroInit.enabled(); }

    @SubscribeEvent
    public static void registerBlocks(RegistryEvent.Register<Block> event) {
        if (enabled()) LocoPhys.registerBlocks(event);
    }

    @SubscribeEvent
    public static void registerItems(RegistryEvent.Register<Item> event) {
        if (enabled()) LocoPhys.registerItems(event);
    }

    /** normal priority: before Aeronautics' LOW-priority mass tuning, so our heavy bogeys keep their weight */
    @SubscribeEvent
    public static void registerRecipes(RegistryEvent.Register<IRecipe> event) {
        if (enabled()) LocoPhys.masses();
    }

    @SubscribeEvent
    public static void stress(nl.melonstudios.create.event.RegisterStressValuesEvent event) {
        if (enabled()) event.registerStress(LocoPhys.BOGEY_DRIVE, 8.0F);
    }

    // ---- hooks for part 1 blocks (no VS types in any signature)
    /** the Analog Controller's tile: a VS-pilotable one when VS is there (same registry id, so saves stay valid) */
    public static Class<? extends TileEntity> controllerClass() {
        return enabled() ? LocoPhys.controllerClass() : LocoBlocks.ControllerTE.class;
    }

    public static TileEntity newController() {
        return enabled() ? LocoPhys.newController() : new LocoBlocks.ControllerTE();
    }

    /** right-click on a controller standing on a physics ship: take the driver's seat. true = handled */
    public static boolean controllerClicked(World w, BlockPos pos, EntityPlayer p) {
        return enabled() && LocoPhys.controllerClicked(w, pos, p);
    }

    /** right-click on a coupler standing on a physics ship: uncouple. true = handled */
    public static boolean couplerClicked(World w, BlockPos pos, EntityPlayer p) {
        return enabled() && LocoPhys.couplerClicked(w, pos, p);
    }

    /** world-space centre of a block, also when it rides a physics car (hoses between cars) */
    public static net.minecraft.util.math.Vec3d worldPos(World w, BlockPos p, boolean render) {
        if (!inShipyard(p)) return new net.minecraft.util.math.Vec3d(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5);
        return LocoPhys.toWorld(w, p, render);
    }

    @Nullable
    public static BlockPos shipBlockNear(World w, net.minecraft.util.math.Vec3d p, Block kind) { return enabled() ? LocoPhys.shipBlockNear(w, p, kind) : null; }

    /** heading (GL degrees about +y) of the ship a block rides on: Gondola Swivel yaw */
    public static float worldYaw(World w, BlockPos p, boolean render) {
        net.minecraft.util.math.Vec3d a = LocoPhys.toWorld(w, p, render), b = LocoPhys.toWorld(w, p.east(), render);
        return (float) Math.toDegrees(Math.atan2(-(b.z - a.z), b.x - a.x));
    }

    /** is this position inside Valkyrien Skies' shipyard (a block of a ship)? */
    public static boolean inShipyard(BlockPos pos) {
        return enabled() && LocoPhys.inShipyard(pos);
    }

    /** gauges / dashboards / goggles on a physics car read their train here (null = not on a physics car) */
    @Nullable
    public static PhysView view(World w, BlockPos pos) {
        return enabled() ? LocoPhys.view(w, pos) : null;
    }

    /** what a gauge on a physics train can show */
    public interface PhysView {
        /** m/s along the track */
        double speed();
        int notch();
        /** brake cylinder 0..1 */
        double brake();
        /** brake pipe 0..1 (1 = released, full pressure) */
        double pipe();
        /** metres travelled */
        double odometer();
        /** tractive effort, kN */
        double traction();
        /** worst flange force against the derail limit, 0..1+ */
        double flange();
        int derailed();
    }
}
