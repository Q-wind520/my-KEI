package top.qwind.mykei;

import com.mojang.logging.LogUtils;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;
import top.qwind.mykei.config.KeiConfig;

@Mod(MyKeiMod.MOD_ID)
public final class MyKeiMod {
    public static final String MOD_ID = "mykei";
    public static final Logger LOGGER = LogUtils.getLogger();

    public MyKeiMod(FMLJavaModLoadingContext context) {
        context.registerConfig(ModConfig.Type.CLIENT, KeiConfig.SPEC, KeiConfig.FILE_NAME);
        LOGGER.info("my-KEI loaded (client-side)");
    }
}
