package nl.melonstudios.create.tileentity.generator;

/** Create's large wheel: the 3x3 rim flow check (LARGE_OFFSETS), speed = flow * 8 / 2 */
public class TileEntityLargeWaterWheel extends TileEntityWaterWheel {
    @Override
    protected int getSize() { return 2; }
}
