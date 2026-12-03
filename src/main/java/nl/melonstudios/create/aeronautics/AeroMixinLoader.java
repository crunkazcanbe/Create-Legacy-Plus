package nl.melonstudios.create.aeronautics;

import net.minecraftforge.fml.common.Loader;
import zone.rong.mixinbooter.ILateMixinLoader;

import java.util.Collections;
import java.util.List;

/** mixins into Valkyrien Skies' own classes: only queued when VS is installed (aeronautics/mixins) */
public class AeroMixinLoader implements ILateMixinLoader {
    @Override
    public List<String> getMixinConfigs() { return Collections.singletonList("mixins.create_aeronautics.json"); }

    @Override
    public boolean shouldMixinConfigQueue(String config) { return Loader.isModLoaded("valkyrienskies"); }
}
