package io.github.nomadtent;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * One eighth of a 2x2x2 tent.
 *
 * <p>FACING is the way the door points. PART says which eighth this is, as three bits:
 * bit 0 = side (0 is the left half as seen from the front), bit 1 = back half, bit 2 = top half.
 */
public class TentBlock extends BaseEntityBlock {
	public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
	public static final IntegerProperty PART = IntegerProperty.create("part", 0, 7);

	public static final int PARTS = 8;
	private static final int SIDE = 1;
	private static final int BACK = 2;
	private static final int TOP = 4;

	/** How far (in pixels) the sloping wall has moved inwards at each 4-pixel step, bottom half then top half. */
	private static final int[][] SLOPE = {{3, 5, 6, 8}, {9, 11, 13, 14}};

	private static final int SET_EVERYWHERE = 3; // update neighbours + tell clients
	private static final int REMOVE_QUIETLY = 35; // the same, but without extra drops

	/** 0 for undyed, otherwise the position in NomadTent.DYES plus one. */
	private final int color;

	public TentBlock(int color, Properties properties) {
		super(properties);
		this.color = color;
		registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(PART, 0));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING, PART);
	}

	@Override
	public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new TentBlockEntity(pos, state);
	}

	// ---- geometry ----

	/** Where a given part sits, relative to part 0. */
	static BlockPos partPos(BlockPos origin, Direction facing, int part) {
		BlockPos pos = origin;
		if ((part & SIDE) != 0) pos = pos.relative(facing.getClockWise());
		if ((part & BACK) != 0) pos = pos.relative(facing.getOpposite());
		if ((part & TOP) != 0) pos = pos.above();
		return pos;
	}

	/** The position of part 0, worked out from any part. */
	static BlockPos originOf(BlockPos pos, Direction facing, int part) {
		if ((part & SIDE) != 0) pos = pos.relative(facing.getCounterClockWise());
		if ((part & BACK) != 0) pos = pos.relative(facing);
		if ((part & TOP) != 0) pos = pos.below();
		return pos;
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		int part = state.getValue(PART);
		Direction facing = state.getValue(FACING);
		Direction outward = (part & SIDE) == 0 ? facing.getCounterClockWise() : facing.getClockWise();
		return SlopeShapes.get((part & TOP) != 0, outward);
	}

	private static final class SlopeShapes {
		private static final VoxelShape[][] CACHE = build();

		static VoxelShape get(boolean top, Direction outward) {
			return CACHE[top ? 1 : 0][index(outward)];
		}

		private static VoxelShape[][] build() {
			VoxelShape[][] shapes = new VoxelShape[2][4];

			for (int half = 0; half < 2; half++) {
				for (Direction outward : new Direction[] {Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST}) {
					VoxelShape shape = Shapes.empty();

					for (int step = 0; step < 4; step++) {
						double in = SLOPE[half][step];
						double bottom = step * 4;
						double top = bottom + 4;
						shape = Shapes.or(shape, switch (outward) {
							case WEST -> Block.box(in, bottom, 0, 16, top, 16);
							case EAST -> Block.box(0, bottom, 0, 16 - in, top, 16);
							case NORTH -> Block.box(0, bottom, in, 16, top, 16);
							default -> Block.box(0, bottom, 0, 16, top, 16 - in);
						});
					}

					shapes[half][index(outward)] = shape;
				}
			}

			return shapes;
		}

		private static int index(Direction direction) {
			return switch (direction) {
				case NORTH -> 0;
				case SOUTH -> 1;
				case WEST -> 2;
				default -> 3;
			};
		}
	}

	// ---- placing ----

	@Override
	public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
		Player player = context.getPlayer();

		if (context.getLevel().dimension() == NomadTent.TENT_DIMENSION) {
			tell(player, "message.nomadtent.no_nesting");
			return null;
		}

		// The door faces whoever is placing it. Try the block you clicked as either front corner.
		Direction facing = context.getHorizontalDirection().getOpposite();

		for (int part = 0; part <= SIDE; part++) {
			if (hasRoom(context, originOf(context.getClickedPos(), facing, part), facing)) {
				return defaultBlockState().setValue(FACING, facing).setValue(PART, part);
			}
		}

		tell(player, "message.nomadtent.no_room");
		return null;
	}

	private static boolean hasRoom(BlockPlaceContext context, BlockPos origin, Direction facing) {
		Level level = context.getLevel();

		for (int part = 0; part < PARTS; part++) {
			BlockPos pos = partPos(origin, facing, part);

			if (!level.isInWorldBounds(pos) || !level.getWorldBorder().isWithinBounds(pos)) return false;
			if (!level.getBlockState(pos).canBeReplaced(context)) return false;
		}

		return true;
	}

	@Override
	public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity by, ItemStack stack) {
		super.setPlacedBy(level, pos, state, by, stack);

		if (!(level instanceof ServerLevel serverLevel)) return;

		Direction facing = state.getValue(FACING);
		BlockPos origin = originOf(pos, facing, state.getValue(PART));
		TentData data = TentData.get(serverLevel.getServer());

		ItemStack tent = stack.copyWithCount(1);
		Integer id = tent.get(NomadTent.TENT_ID);

		if (id == null) {
			id = data.nextId();
			tent.set(NomadTent.TENT_ID, id);
		}

		for (int part = 0; part < PARTS; part++) {
			BlockPos partPos = partPos(origin, facing, part);
			if (!partPos.equals(pos)) serverLevel.setBlock(partPos, state.setValue(PART, part), SET_EVERYWHERE);
			if (serverLevel.getBlockEntity(partPos) instanceof TentBlockEntity entity) entity.setTent(tent);
		}

		BlockPos camp = SafeSpot.besideTent(serverLevel, origin, facing);
		if (camp == null) camp = by != null ? by.blockPosition() : origin.relative(facing);
		data.setCamp(id, serverLevel.dimension(), camp.immutable(), facing);

		if (by instanceof ServerPlayer player) {
			TentTravel.setSpawnAtCamp(player, serverLevel, camp.immutable(), facing);
		}
	}

	// ---- using and packing up ----

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (!(player instanceof ServerPlayer serverPlayer) || !(level instanceof ServerLevel serverLevel)) {
			return InteractionResult.SUCCESS;
		}

		if (player.isSecondaryUseActive()) {
			if (player.getAbilities().mayBuild) {
				ItemStack tent = tentAt(serverLevel, pos);
				removeTent(serverLevel, pos, state, true);
				player.getInventory().placeItemBackInInventory(tent, Prediction.SERVER_ONLY);
			}

			return InteractionResult.SUCCESS;
		}

		Integer id = tentAt(serverLevel, pos).get(NomadTent.TENT_ID);
		if (id != null) TentTravel.enter(serverPlayer, id, color);
		return InteractionResult.SUCCESS;
	}

	@Override
	public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
		if (level instanceof ServerLevel serverLevel) {
			ItemStack tent = tentAt(serverLevel, pos);
			removeTent(serverLevel, pos, state, false);
			popResource(serverLevel, pos, tent);
		}

		return super.playerWillDestroy(level, pos, state, player);
	}

	/** The packed-up item for the tent at this position, including its id and any custom name. */
	private static ItemStack tentAt(Level level, BlockPos pos) {
		if (level.getBlockEntity(pos) instanceof TentBlockEntity entity && !entity.getTent().isEmpty()) {
			return entity.getTent().copy();
		}

		return new ItemStack(level.getBlockState(pos).getBlock());
	}

	private void removeTent(ServerLevel level, BlockPos pos, BlockState state, boolean includeThis) {
		Direction facing = state.getValue(FACING);
		BlockPos origin = originOf(pos, facing, state.getValue(PART));

		for (int part = 0; part < PARTS; part++) {
			BlockPos partPos = partPos(origin, facing, part);
			if (!includeThis && partPos.equals(pos)) continue;

			BlockState there = level.getBlockState(partPos);

			if (there.is(this) && there.getValue(PART) == part && there.getValue(FACING) == facing) {
				level.setBlock(partPos, Blocks.AIR.defaultBlockState(), REMOVE_QUIETLY);
			}
		}
	}

	private static void tell(@Nullable Player player, String key) {
		if (player instanceof ServerPlayer) player.sendOverlayMessage(Component.translatable(key));
	}
}
