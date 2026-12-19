package ru.femboymod;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.Heightmap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class FemboyMod implements ModInitializer {
    public static final String MOD_ID = "femboymod";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static EntityType<FemboyEntity> FEMBOY;

    @Override
    public void onInitialize() {
        ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE,
                Identifier.fromNamespaceAndPath(MOD_ID, "femboy"));
        FEMBOY = Registry.register(BuiltInRegistries.ENTITY_TYPE, key,
                EntityType.Builder.of(FemboyEntity::new, MobCategory.CREATURE)
                        .sized(0.6F, 1.8F)
                        .build(key));

        FabricDefaultAttributeRegistry.register(FEMBOY, FemboyEntity.createAttributes());

        // Natural spawning in plains-like biomes.
        SpawnPlacements.register(FEMBOY, SpawnPlacementTypes.ON_GROUND,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Animal::checkAnimalSpawnRules);
        BiomeModifications.addSpawn(
                BiomeSelectors.includeByKey(Biomes.PLAINS, Biomes.SUNFLOWER_PLAINS, Biomes.FOREST,
                        Biomes.BIRCH_FOREST, Biomes.CHERRY_GROVE, Biomes.MEADOW),
                MobCategory.CREATURE, FEMBOY, 6, 1, 2);

        LOGGER.info("Femboy Companion loaded.");
    }
}
