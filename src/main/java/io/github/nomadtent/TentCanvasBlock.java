package io.github.nomadtent;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/** The walls and ceiling of a tent interior, painted to match the tent outside. */
public class TentCanvasBlock extends Block {
	/** Uses the same numbering as the tents: 0 is undyed, 1 to 16 follow NomadTent.DYES. */
	public static final IntegerProperty COLOR = IntegerProperty.create("color", 0, 16);

	public TentCanvasBlock(Properties properties) {
		super(properties);
		registerDefaultState(defaultBlockState().setValue(COLOR, 0));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(COLOR);
	}
}
