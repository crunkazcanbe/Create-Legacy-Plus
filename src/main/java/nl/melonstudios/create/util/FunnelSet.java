package nl.melonstudios.create.util;

import nl.melonstudios.create.block.funnel.BlockFunnelWall;
import nl.melonstudios.create.item.ItemBlockFunnel;

public interface FunnelSet {
    BlockFunnelWall getWall();
    ItemBlockFunnel getItem();
    /** Create's funnel on a floor or under a block */
    nl.melonstudios.create.block.funnel.BlockFunnelVertical getVertical();
}
