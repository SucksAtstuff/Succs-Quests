package net.succ.succsquests;

import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.succ.succsquests.client.ClientSetup;
import net.succ.succsquests.network.Network;
import org.slf4j.Logger;

@Mod(SuccsQuests.MODID)
public class SuccsQuests {
    public static final String MODID = "succsquests";
    public static final Logger LOGGER = LogUtils.getLogger();

    public SuccsQuests(IEventBus modBus, ModContainer container) {
        modBus.addListener(Network::register);
        ModItems.register(modBus);
        net.succ.succsquests.block.ModBlocks.register(modBus);
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.SERVER, Config.SPEC);
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.CLIENT, ClientConfig.SPEC);
        if (FMLEnvironment.dist == Dist.CLIENT) ClientSetup.init(modBus);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }
}
