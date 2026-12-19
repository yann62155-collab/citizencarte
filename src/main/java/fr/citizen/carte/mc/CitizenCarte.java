package fr.citizen.carte.mc;

import com.mojang.logging.LogUtils;
import fr.citizen.carte.reseau.Reseau;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

@Mod(CitizenCarte.MODID)
public final class CitizenCarte {

    public static final String MODID = "citizencarte";
    public static final Logger LOGGER = LogUtils.getLogger();

    public CitizenCarte(IEventBus modBus, ModContainer container) {
        Registre.register(modBus);
        modBus.addListener(Reseau::register);
        NeoForge.EVENT_BUS.register(Evenements.class);
    }
}
