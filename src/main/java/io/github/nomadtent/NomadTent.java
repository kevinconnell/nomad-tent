package io.github.nomadtent;

import com.mojang.serialization.Codec;

import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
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

import java.util.ArrayList;
import java.util.List;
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

	/** Dye colors in vanilla order. Color 0 is the undyed tent, so these are colors 1 to 16. */
	public static final List<String> DYES = List.of(
			"white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "gray",
			"light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black");

	/** Every tent you can place, indexed by color. Eight of one block make up one 2x2x2 tent. */
	public static final List<Block> TENTS = registerTents();

	/** The undyed tent. */
	public static final Block TENT = TENTS.get(0);

	// The interior shell. Unbreakable, so nobody can fall out into the void.
	public static final Block TENT_CANVAS = registerBlock("tent_canvas", TentCanvasBlock::new, shell(SoundType.WOOL));
	public static final Block TENT_FLOOR = registerBlock("tent_floor", Block::new, shell(SoundType.WOOD));
	public static final Block TENT_LAMP = registerBlock("tent_lamp", Block::new, shell(SoundType.WOOL).lightLevel(state -> 15));
	public static final Block TENT_EXIT = registerBlock("tent_exit", TentExitBlock::new, shell(SoundType.WOOL).lightLevel(state -> 7));

	public static final List<Item> TENT_ITEMS = registerTentItems();

	public static final BlockEntityType<TentBlockEntity> TENT_BLOCK_ENTITY = Registry.register(
			BuiltInRegistries.BLOCK_ENTITY_TYPE,
			id("tent"),
			FabricBlockEntityTypeBuilder.<TentBlockEntity>create(TentBlockEntity::new, TENTS.toArray(new Block[0])).build()
	);

	@Override
	public void onInitialize() {
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES)
				.register(tab -> {
					for (Item tent : TENT_ITEMS) tab.accept(tent);
				});

		// A dropped tent holds a whole home: never let it despawn or be destroyed by an explosion.
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof ItemEntity item && isTent(item.getItem())) {
				item.setUnlimitedLifetime();
				item.setPermanentlyInvulnerable(true);
			}
		});

		ServerPlayerEvents.JOIN.register(NomadTent::giveStarterTent);
		ServerPlayerEvents.AFTER_RESPAWN.register(TentTravel::afterRespawn);
		ServerTickEvents.END_LEVEL_TICK.register(TentTravel::keepPlayersInside);
	}

	/** Hands each player one tent per world, the first time they join it outside Creative and Spectator. */
	private static void giveStarterTent(ServerPlayer player) {
		if (player.hasInfiniteMaterials() || player.isSpectator()) return;

		if (TentData.get(player.level().getServer()).claimStarterTent(player.getUUID())) {
			player.getInventory().placeItemBackInInventory(new ItemStack(TENT), Prediction.SERVER_ONLY);
		}
	}

	private static boolean isTent(ItemStack stack) {
		return stack.getItem() instanceof BlockItem item && item.getBlock() instanceof TentBlock;
	}

	/** "tent" for the undyed one, "red_tent" and so on for the rest. */
	private static String tentName(int color) {
		return color == 0 ? "tent" : DYES.get(color - 1) + "_tent";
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

	private static List<Block> registerTents() {
		List<Block> tents = new ArrayList<>();

		for (int i = 0; i <= DYES.size(); i++) {
			int color = i;
			tents.add(registerBlock(tentName(color), properties -> new TentBlock(color, properties), BlockBehaviour.Properties.of()
					.mapColor(MapColor.WOOD)
					.sound(SoundType.WOOL)
					.strength(0.5F, 1200.0F)
					.noOcclusion()
					.noLootTable() // TentBlock drops the item itself so it can keep its tent id
					.pushReaction(PushReaction.IMMOVEABLE)));
		}

		return List.copyOf(tents);
	}

	private static List<Item> registerTentItems() {
		List<Item> items = new ArrayList<>();

		for (int color = 0; color < TENTS.size(); color++) {
			ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id(tentName(color)));
			Item.Properties properties = new Item.Properties().useBlockDescriptionPrefix().stacksTo(1).fireResistant().setId(key);
			items.add(Registry.register(BuiltInRegistries.ITEM, key, new BlockItem(TENTS.get(color), properties)));
		}

		return List.copyOf(items);
	}
}
