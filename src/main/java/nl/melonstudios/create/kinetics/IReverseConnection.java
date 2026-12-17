package nl.melonstudios.create.kinetics;

/**
 * A kinetic tile entity that knows its ratio to a neighbour which does not know about it (add-on blocks hanging on the
 * side of a gantry shaft, ...): the propagator asks it the other way round (its propagateRotationTo) and inverts.
 */
public interface IReverseConnection { }
