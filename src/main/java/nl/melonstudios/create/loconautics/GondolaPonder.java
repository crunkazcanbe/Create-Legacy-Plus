package nl.melonstudios.create.loconautics;

import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.ponder.CreatePonderPlanBuilder;
import nl.melonstudios.create.ponder.PonderContraption;
import nl.melonstudios.ponder.PonderContainer;
import nl.melonstudios.ponder.PonderRegistrar;
import nl.melonstudios.ponder.scene.IPonderSceneProvider;

import java.io.IOException;

/** Ponder: Gondola Swivel - the trolley climbs and tilts, the cabin under the swivel stays level and swings gently */
@SideOnly(Side.CLIENT)
public final class GondolaPonder {
    private GondolaPonder() { }

    public static void register(PonderRegistrar registrar) throws IOException {
        IPonderSceneProvider base = IPonderSceneProvider.of(registrar.getClassNBT("assets/create/ponders/test.nbt"));
        registrar.register(net.minecraft.item.Item.getItemFromBlock(LocoExtras.GONDOLA_SWIVEL),
                new PonderContainer(CreatePonderPlanBuilder.builder("create.gondola_swivel", b -> {
                    b.setInitialScene("main");
                    b.setInitialSubject("create.gondola_swivel");
                    b.setInitialOffset(-2, -1, -3);
                    for (int x = 0; x < 5; x++) for (int y = 1; y < 10; y++) for (int z = 0; z < 5; z++) b.setBlock(new BlockPos(x, y, z), Blocks.AIR.getDefaultState());   // clear the base scene
                    BlockPos trolley = new BlockPos(2, 6, 1), swivel = trolley.down(), top = swivel.down();
                    b.setBlock(trolley, LocoInit.INDUSTRIAL_BOLTED_CASING.getDefaultState());
                    b.setBlock(swivel, LocoExtras.GONDOLA_SWIVEL.getDefaultState());
                    for (int x = 1; x <= 3; x++) for (int z = 0; z <= 2; z++) {
                        b.setBlock(new BlockPos(x, 2, z), Blocks.PLANKS.getDefaultState());
                        b.setBlock(new BlockPos(x, 4, z), Blocks.PLANKS.getDefaultState());
                        b.setBlock(new BlockPos(x, 3, z), x == 2 && z == 1 ? Blocks.AIR.getDefaultState() : Blocks.GLASS.getDefaultState());
                    }
                    b.addGlue(new nl.melonstudios.create.kinetics.contraption.GluedSurface(trolley, net.minecraft.util.EnumFacing.DOWN));   // swivel rides the carriage
                    // glue the cabin together (Create: the cabin moves as one only when glued)
                    for (int x = 1; x <= 3; x++) for (int y = 2; y <= 4; y++) for (int z = 0; z <= 2; z++)
                        for (net.minecraft.util.EnumFacing f : net.minecraft.util.EnumFacing.VALUES) {
                            BlockPos q = new BlockPos(x, y, z).offset(f);
                            if (q.getX() >= 1 && q.getX() <= 3 && q.getY() >= 2 && q.getY() <= 4 && q.getZ() >= 0 && q.getZ() <= 2)
                                b.addGlue(new nl.melonstudios.create.kinetics.contraption.GluedSurface(new BlockPos(x, y, z), f));
                        }
                    b.addTooltip(80, 2.5F, 5.5F, 0.5F, "Put a Gondola Swivel under the carriage and hang a cabin from it");
                    b.pause(90);
                    b.addTooltip(80, 2.5F, 3.5F, 0.5F, "Right-click the swivel: the cabin becomes a gondola");
                    b.pause(90);
                    final float[] p = {0};
                    b.assembleContraption("trolley", trolley, top, PonderContraption.Type.FREE, c -> {
                        p[0] = Math.min(3.5F, p[0] + 0.02F);
                        c.z = trolley.getZ() + p[0]; c.y = trolley.getY() + p[0];
                        c.param2 = -Math.min(45F, p[0] * 60F);   // the carriage tilts with the 45 deg track
                    });
                    b.assembleContraption("cabin", top, swivel, PonderContraption.Type.FREE, c -> {
                        c.z = top.getZ() + p[0]; c.y = top.getY() + p[0];
                        c.param2 = (float) (Math.sin(p[0] * 6) * 6 * Math.max(0, 1 - p[0] / 3.5F));   // damped sway
                    });
                    b.addTooltip(160, 2.5F, 5.5F, 2.5F, "Up any slope the cabin stays level - yaw follows the track");
                    b.pause(170);
                    b.addTooltip(120, 2.5F, 4.5F, 3.5F, "Sneak + right-click the swivel to turn the pendulum sway on or off");
                    b.pause(130);
                }))
                        .addSceneProvider("main", base));
    }
}
