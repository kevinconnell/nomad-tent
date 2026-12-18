package io.github.nomadtent;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;

/** Moving players in and out of tents, and back to camp after they die. */
final class TentTravel {
	private static final int SEARCH_RADIUS = 6;
	private static final int CHECK_INTERVAL = 20;

	private TentTravel() {
	}

	static void enter(ServerPlayer player, int id, int color) {
		ServerLevel tents = player.level().getServer().getLevel(NomadTent.TENT_DIMENSION);

		if (tents == null) {
			player.sendOverlayMessage(Component.translatable("message.nomadtent.no_dimension"));
			return;
		}

		TentRoom.ensureBuilt(tents, id, color);
		teleport(player, tents, spotInRoom(tents, id), Direction.NORTH.toYRot());
	}

	/** Steps out wherever this tent was last pitched, even if someone has moved it in the meantime. */
	static void leave(ServerPlayer player, int id) {
		MinecraftServer server = player.level().getServer();
		TentData.Camp camp = TentData.get(server).getCamp(id);
		ServerLevel level = camp == null ? null : server.getLevel(camp.pos().dimension());

		if (level == null) {
			// Only possible if the tent was never pitched or its dimension was removed: go to world spawn.
			ServerLevel overworld = server.overworld();
			teleport(player, overworld, spotAtCamp(overworld, overworld.getRespawnData().pos()), 0.0F);
			return;
		}

		teleport(player, level, spotAtCamp(level, camp.pos().pos()), camp.facing().toYRot());
	}

	/**
	 * Sets the respawn point to the camp. "Forced" means Minecraft does not need a bed there, which is
	 * why it still works after the tent has been packed up.
	 */
	static void setSpawnAtCamp(ServerPlayer player, ServerLevel level, BlockPos camp, Direction facing) {
		LevelData.RespawnData data = new LevelData.RespawnData(
				GlobalPos.of(level.dimension(), camp), facing.getOpposite().toYRot(), 0.0F);
		player.setRespawnPosition(new ServerPlayer.RespawnConfig(data, true), true);
	}

	/**
	 * Minecraft drops the respawn point if its exact block has been filled in. When that happens to a
	 * camp, find the nearest free spot instead of sending the player back to world spawn.
	 */
	static void afterRespawn(ServerPlayer oldPlayer, ServerPlayer newPlayer, boolean alive) {
		ServerPlayer.RespawnConfig old = oldPlayer.getRespawnConfig();
		if (alive || old == null || newPlayer.getRespawnConfig() != null) return;

		MinecraftServer server = newPlayer.level().getServer();
		GlobalPos pos = GlobalPos.of(old.respawnData().dimension(), old.respawnData().pos());
		TentData.Camp camp = TentData.get(server).findCampAt(pos);
		ServerLevel level = camp == null ? null : server.getLevel(pos.dimension());
		if (level == null) return;

		BlockPos spot = SafeSpot.near(level, pos.pos(), SEARCH_RADIUS);
		if (spot == null) return;

		TentData.get(server).setCamp(camp.id(), pos.dimension(), spot, camp.facing());
		setSpawnAtCamp(newPlayer, level, spot, camp.facing());
		teleport(newPlayer, level, spot, camp.facing().getOpposite().toYRot());
	}

	/** Chorus fruit and the like can throw someone through the canvas. Put them back in their tent. */
	static void keepPlayersInside(ServerLevel level) {
		if (level.dimension() != NomadTent.TENT_DIMENSION || level.getGameTime() % CHECK_INTERVAL != 0) return;

		for (ServerPlayer player : new ArrayList<>(level.players())) {
			if (player.isSpectator() || player.hasInfiniteMaterials() || !player.isAlive()) continue;

			int id = TentRoom.idAt(player.blockPosition());
			if (TentRoom.isInside(id, player.blockPosition())) continue;

			if (TentData.get(level.getServer()).getCamp(id) != null) {
				enter(player, id, TentRoom.currentColor(level, id));
			} else {
				leave(player, id);
			}
		}
	}

	private static BlockPos spotInRoom(ServerLevel tents, int id) {
		BlockPos entrance = TentRoom.entrance(id);
		BlockPos best = null;
		double bestDistance = Double.MAX_VALUE;

		// Nearest free spot to the door, in case there is furniture in the way.
		for (int x = -TentRoom.WIDTH; x <= TentRoom.WIDTH; x++) {
			for (int y = 0; y < TentRoom.HEIGHT; y++) {
				for (int z = -TentRoom.LENGTH; z <= 0; z++) {
					BlockPos pos = entrance.offset(x, y, z);
					double distance = x * x + y * y + z * z;

					if (distance < bestDistance && TentRoom.isInside(id, pos) && SafeSpot.canStand(tents, pos)) {
						best = pos;
						bestDistance = distance;
					}
				}
			}
		}

		return best != null ? best : entrance;
	}

	private static BlockPos spotAtCamp(ServerLevel level, BlockPos camp) {
		if (SafeSpot.canStand(level, camp)) return camp;
		BlockPos nearby = SafeSpot.near(level, camp, SEARCH_RADIUS);
		return nearby != null ? nearby : camp;
	}

	private static void teleport(ServerPlayer player, ServerLevel level, BlockPos pos, float yaw) {
		player.stopRiding();
		player.resetFallDistance();
		player.teleport(new TeleportTransition(level, Vec3.atBottomCenterOf(pos), Vec3.ZERO, yaw, 0.0F, TeleportTransition.DO_NOTHING));
		level.playSound(null, pos, SoundType.WOOL.getPlaceSound(), SoundSource.BLOCKS, 1.0F, 0.8F);
	}
}
