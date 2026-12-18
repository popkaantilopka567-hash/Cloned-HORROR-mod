package com.kykymberz.cloned;

import com.kykymberz.cloned.entity.CloneEntity;
import com.mojang.logging.LogUtils;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.slf4j.Logger;

@Mod(Cloned.MOD_ID)
public class Cloned {
    public static final String MOD_ID = "cloned";
    public static final Logger LOGGER = LogUtils.getLogger();

    public static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.ENTITY_TYPE, MOD_ID);

    /** Клон не сохраняется в мир: менеджер сам создаёт его рядом с игроком, поэтому дубликатов не бывает. */
    public static final DeferredHolder<EntityType<?>, EntityType<CloneEntity>> CLONE =
            ENTITIES.register("clone", () -> EntityType.Builder.<CloneEntity>of(CloneEntity::new, MobCategory.MISC)
                    .sized(0.6F, 1.8F)
                    .eyeHeight(1.62F)
                    .clientTrackingRange(10)
                    .updateInterval(2)
                    .noSave()
                    .noSummon()
                    .build("clone"));

    public Cloned(IEventBus modBus, ModContainer container) {
        ENTITIES.register(modBus);
        modBus.addListener(Cloned::registerAttributes);
        container.registerConfig(ModConfig.Type.COMMON, ClonedConfig.SPEC);
        NeoForge.EVENT_BUS.register(CloneManager.INSTANCE);
        NeoForge.EVENT_BUS.addListener(ClonedCommands::register);
    }

    private static void registerAttributes(EntityAttributeCreationEvent event) {
        event.put(CLONE.get(), CloneEntity.createAttributes().build());
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
