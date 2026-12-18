package io.github.nomadtent;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/**
 * The inside of a tent: a 5x5 room, 4 blocks high, wrapped in an unbreakable shell.
 * Each tent id gets its own 256x256 plot in the tent dimension, with the room in the middle of it.
 */
final class TentRoom {
	static final int WIDTH = 5;
	static final int LENGTH = 5;
	static final int HEIGHT = 4;

	private static final int PLOT = 256;
	private static final int PLOTS_PER_ROW = 1024;
	private static final int OFFSET = PLOT / 2 + 4; // keeps the whole 7x7 shell inside one chunk
	private static final int FLOOR_Y = 64;

	private TentRoom() {
	}

	/** The lowest corner of the shell. Interior blocks start one block in from here on every axis. */
	static BlockPos corner(int id) {
		return new BlockPos((id % PLOTS_PER_ROW) * PLOT + OFFSET, FLOOR_Y, (id / PLOTS_PER_ROW) * PLOT + OFFSET);
	}

	/** Which tent's plot a position in the tent dimension belongs to. */
	static int idAt(BlockPos pos) {
		return Math.floorDiv(pos.getZ(), PLOT) * PLOTS_PER_ROW + Math.floorDiv(pos.getX(), PLOT);
	}

	/** Just inside the door. */
	static BlockPos entrance(int id) {
		return corner(id).offset(1 + WIDTH / 2, 1, LENGTH);
	}

	static boolean isInside(int id, BlockPos pos) {
		BlockPos corner = corner(id);
		int x = pos.getX() - corner.getX();
		int y = pos.getY() - corner.getY();
		int z = pos.getZ() - corner.getZ();
		return x >= 1 && x <= WIDTH && y >= 1 && y <= HEIGHT && z >= 1 && z <= LENGTH;
	}

	/** The color the walls are now, or undyed if the room has not been built yet. */
	static int currentColor(ServerLevel level, int id) {
		BlockState wall = level.getBlockState(corner(id).above());
		return wall.is(NomadTent.TENT_CANVAS) ? wall.getValue(TentCanvasBlock.COLOR) : 0;
	}

	/**
	 * Builds the shell, repairs any missing piece of it and repaints it to match the tent's color.
	 * Never touches the space players build in.
	 */
	static void ensureBuilt(ServerLevel level, int id, int color) {
		BlockPos corner = corner(id);

		for (int x = 0; x <= WIDTH + 1; x++) {
			for (int y = 0; y <= HEIGHT + 1; y++) {
				for (int z = 0; z <= LENGTH + 1; z++) {
					BlockPos pos = corner.offset(x, y, z);
					if (isInside(id, pos)) continue;

					BlockState wanted = shellAt(x, y, z, color);
					if (level.getBlockState(pos) != wanted) level.setBlock(pos, wanted, 3);
				}
			}
		}
	}

	private static BlockState shellAt(int x, int y, int z, int color) {
		int middleX = 1 + WIDTH / 2;
		int middleZ = 1 + LENGTH / 2;

		if (y == 0) return NomadTent.TENT_FLOOR.defaultBlockState();
		if (y == HEIGHT + 1 && x == middleX && z == middleZ) return NomadTent.TENT_LAMP.defaultBlockState();

		if (z == LENGTH + 1 && x == middleX && y <= 2) {
			return NomadTent.TENT_EXIT.defaultBlockState()
					.setValue(TentExitBlock.HALF, y == 1 ? DoubleBlockHalf.LOWER : DoubleBlockHalf.UPPER);
		}

		return NomadTent.TENT_CANVAS.defaultBlockState().setValue(TentCanvasBlock.COLOR, color);
	}
}
