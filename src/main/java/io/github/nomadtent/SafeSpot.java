package io.github.nomadtent;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** Finds places a player can stand without falling, burning or suffocating. */
final class SafeSpot {
	private static final TagKey<Block> DANGEROUS = TagKey.create(
			Registries.BLOCK, Identifier.withDefaultNamespace("dangerous_for_teleportation"));

	private SafeSpot() {
	}

	/** Prefers the ground right in front of the door, then looks further around. */
	static @Nullable BlockPos besideTent(ServerLevel level, BlockPos origin, Direction facing) {
		BlockPos door = origin.relative(facing);
		BlockPos otherHalf = door.relative(facing.getClockWise());

		for (int dy : new int[] {0, 1, -1}) {
			if (canStand(level, door.above(dy))) return door.above(dy);
			if (canStand(level, otherHalf.above(dy))) return otherHalf.above(dy);
		}

		return near(level, door, 4);
	}

	/** The closest safe spot to a position, or null if there is none within the radius. */
	static @Nullable BlockPos near(ServerLevel level, BlockPos center, int radius) {
		BlockPos best = null;
		double bestDistance = Double.MAX_VALUE;

		for (int x = -radius; x <= radius; x++) {
			for (int y = -radius; y <= radius; y++) {
				for (int z = -radius; z <= radius; z++) {
					double distance = x * x + y * y + z * z;
					if (distance >= bestDistance) continue;

					BlockPos pos = center.offset(x, y, z);

					if (canStand(level, pos)) {
						best = pos;
						bestDistance = distance;
					}
				}
			}
		}

		return best;
	}

	static boolean canStand(ServerLevel level, BlockPos feet) {
		BlockPos below = feet.below();
		BlockState floor = level.getBlockState(below);
		return !floor.getCollisionShape(level, below).isEmpty()
				&& !floor.is(DANGEROUS)
				&& isClear(level, feet)
				&& isClear(level, feet.above());
	}

	private static boolean isClear(ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		return state.getCollisionShape(level, pos).isEmpty()
				&& state.getFluidState().isEmpty()
				&& !state.is(DANGEROUS);
	}
}
