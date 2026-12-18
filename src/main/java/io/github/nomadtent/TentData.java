package io.github.nomadtent;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Saved with the world: which tents exist and where each one was last pitched. */
public class TentData extends SavedData {
	/** The spot outside a tent's door, and the way the door faces. */
	public record Camp(int id, GlobalPos pos, Direction facing) {
		static final Codec<Camp> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				Codec.INT.fieldOf("id").forGetter(Camp::id),
				GlobalPos.CODEC.fieldOf("pos").forGetter(Camp::pos),
				Direction.CODEC.fieldOf("facing").forGetter(Camp::facing)
		).apply(instance, Camp::new));
	}

	private static final Codec<TentData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.INT.fieldOf("next_id").forGetter(data -> data.nextId),
			Camp.CODEC.listOf().fieldOf("camps").forGetter(data -> new ArrayList<>(data.camps.values())),
			// Optional so that worlds from version 1.0.0 still load
			Codec.STRING.listOf().optionalFieldOf("starter_tents", List.of()).forGetter(data -> List.copyOf(data.starterTents))
	).apply(instance, TentData::new));

	private static final SavedDataType<TentData> TYPE = new SavedDataType<>(NomadTent.id("tents"), TentData::new, CODEC, null);

	private int nextId;
	private final Map<Integer, Camp> camps = new HashMap<>();
	private final Set<String> starterTents = new HashSet<>();

	public TentData() {
	}

	private TentData(int nextId, List<Camp> camps, List<String> starterTents) {
		this.nextId = nextId;
		for (Camp camp : camps) this.camps.put(camp.id(), camp);
		this.starterTents.addAll(starterTents);
	}

	public static TentData get(MinecraftServer server) {
		return server.getDataStorage().computeIfAbsent(TYPE);
	}

	/** True the first time it is called for a player in this world. */
	public boolean claimStarterTent(UUID player) {
		if (!starterTents.add(player.toString())) return false;
		setDirty();
		return true;
	}

	public int nextId() {
		setDirty();
		return nextId++;
	}

	public void setCamp(int id, ResourceKey<Level> dimension, BlockPos pos, Direction facing) {
		camps.put(id, new Camp(id, GlobalPos.of(dimension, pos), facing));
		nextId = Math.max(nextId, id + 1); // covers tents handed out with /give
		setDirty();
	}

	public @Nullable Camp getCamp(int id) {
		return camps.get(id);
	}

	public @Nullable Camp findCampAt(GlobalPos pos) {
		for (Camp camp : camps.values()) {
			if (camp.pos().equals(pos)) return camp;
		}

		return null;
	}
}
