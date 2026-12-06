package ru.makses580.organizer580;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.loading.FMLEnvironment;

@Mod(Organizer580.MODID)
public class Organizer580 {
    public static final String MODID = "organizer580";

    public Organizer580(IEventBus modEventBus, ModContainer modContainer) {
        modContainer.registerConfig(ModConfig.Type.CLIENT, OrganizerConfig.CLIENT_SPEC);
        if (FMLEnvironment.dist.isClient()) {
            modEventBus.addListener(OrganizerClientHandler::onClientSetup);
        }
    }
}