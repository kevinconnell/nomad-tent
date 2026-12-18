package io.github.nomadtent;

import com.mojang.serialization.Codec;

import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;

import java.util.function.Function;

public class NomadTent implements ModInitializer {
	public static final String MOD_ID = "nomadtent";

	/** The dimension every tent interior lives in (see data/nomadtent/dimension/tent.json). */
	public static final ResourceKey<Level> TENT_DIMENSION = ResourceKey.create(Registries.DIMENSION, id("tent"));

	/** Links a tent item to its own interior, so packing it up never loses what is inside. */
	public static final DataComponentType<Integer> TENT_ID = Registry.register(
			BuiltInRegistries.DATA_COMPONENT_TYPE,
			id("tent_id"),
			DataComponentType.<Integer>builder().persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT).build()
	);

	/** The tent you place in the world: eight of these make up one 2x2x2 tent. */
	public static final Block TENT = registerBlock("tent", TentBlock::new, BlockBehaviour.Properties.of()
			.mapColor(MapColor.WOOD)
			.sound(SoundType.WOOL)
			.strength(0.5F, 1200.0F)
			.noOcclusion()
			.noLootTable() // TentBlock drops the item itself so it can keep its tent id
			.pushReaction(PushReaction.IMMOVEABLE));

	// The interior shell. Unbreakable, so nobody can fall out into the void.
	public static final Block TENT_CANVAS = registerBlock("tent_canvas", Block::new, shell(SoundType.WOOL));
	public static final Block TENT_FLOOR = registerBlock("tent_floor", Block::new, shell(SoundType.WOOD));
	public static final Block TENT_LAMP = registerBlock("tent_lamp", Block::new, shell(SoundType.WOOL).lightLevel(state -> 15));
	public static final Block TENT_EXIT = registerBlock("tent_exit", TentExitBlock::new, shell(SoundType.WOOL).lightLevel(state -> 7));

	public static final Item TENT_ITEM = registerTentItem();

	public static final BlockEntityType<TentBlockEntity> TENT_BLOCK_ENTITY = Registry.register(
			BuiltInRegistries.BLOCK_ENTITY_TYPE,
			id("tent"),
			FabricBlockEntityTypeBuilder.<TentBlockEntity>create(TentBlockEntity::new, TENT).build()
	);

	@Override
	public void onInitialize() {
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES)
				.register(tab -> tab.accept(TENT_ITEM));

		// A dropped tent holds a whole home: never let it despawn or be destroyed by an explosion.
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof ItemEntity item && item.getItem().is(TENT_ITEM)) {
				item.setUnlimitedLifetime();
				item.setPermanentlyInvulnerable(true);
			}
		});

		ServerPlayerEvents.AFTER_RESPAWN.register(TentTravel::afterRespawn);
		ServerTickEvents.END_LEVEL_TICK.register(TentTravel::keepPlayersInside);
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	private static BlockBehaviour.Properties shell(SoundType sound) {
		return BlockBehaviour.Properties.of()
				.mapColor(MapColor.WOOD)
				.sound(sound)
				.strength(-1.0F, 3600000.0F)
				.noLootTable()
				.pushReaction(PushReaction.IMMOVEABLE);
	}

	private static Block registerBlock(String name, Function<BlockBehaviour.Properties, Block> factory, BlockBehaviour.Properties properties) {
		ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, id(name));
		return Registry.register(BuiltInRegistries.BLOCK, key, factory.apply(properties.setId(key)));
	}

	private static Item registerTentItem() {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id("tent"));
		Item.Properties properties = new Item.Properties().useBlockDescriptionPrefix().stacksTo(1).fireResistant().setId(key);
		return Registry.register(BuiltInRegistries.ITEM, key, new BlockItem(TENT, properties));
	}
}
