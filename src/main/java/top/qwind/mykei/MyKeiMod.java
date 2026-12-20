package top.qwind.mykei;

import com.mojang.logging.LogUtils;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

@Mod(MyKeiMod.MOD_ID)
public final class MyKeiMod {
    public static final String MOD_ID = "mykei";
    public static final Logger LOGGER = LogUtils.getLogger();

    public MyKeiMod(FMLJavaModLoadingContext context) {
        LOGGER.info("my-KEI loaded (client-side)");
    }
}
