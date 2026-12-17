package nl.melonstudios.create.util.interfaces;

import net.minecraft.util.EnumFacing;

/** a tile entity that a boiler counts as an engine when it sits against the tank on {@link #boilerSide()} (Clockwork's Steam Extractor) */
public interface IBoilerAttachment {
    EnumFacing boilerSide();
}
