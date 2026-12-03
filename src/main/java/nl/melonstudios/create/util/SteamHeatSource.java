package nl.melonstudios.create.util;

/**
 * Pride: a block behind a Steam Engine that drives it instead of a boiler tank (the Clockwork port's Gas Engine: hot
 * gas flowing through a duct works the attached steam engines). Level 0..9 like a boiler.
 */
public interface SteamHeatSource {
    int steamEngineLevel();
}
