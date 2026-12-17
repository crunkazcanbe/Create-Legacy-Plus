package nl.melonstudios.create.cfg;

import net.minecraftforge.common.config.Config;

@Config(modid = "create", name = "create_common", category = "common")
public class CommonConfig {
    @Config.RequiresMcRestart
    @Config.Comment("Too many kinetic updates break a component if true")
    public static boolean enableFlickerTally  = true;

    @Config.Comment("Whether ores (copper, zinc) should generate.")
    public static boolean generateOres = true;
    @Config.Comment("Whether orestones (crimsite, veridium, etc.) should generate.")
    public static boolean generateStones = true;

    @Config.Comment({"Display Boards need rotation (>= 30 RPM, like Create 6) to flip to new text; unpowered boards freeze.",
            "Boards placed before this update (and any with NBT Static:1b) keep showing their text without power until first powered.",
            "false = every board shows its text instantly without power."})
    public static boolean displayBoardsNeedRotation = true;

    @Config.Comment({"Going Nuclear: an overheated core (2200 C) or a vessel over 160 bar explodes and leaves corium.",
            "false = the plant trips (SCRAM) and blows off its steam instead."})
    public static boolean nuclearMeltdowns = true;
}
