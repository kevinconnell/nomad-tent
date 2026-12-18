package io.github.nomadtent;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** Remembers the exact item a tent was placed from, so packing it up gives the same one back. */
public class TentBlockEntity extends BlockEntity {
	private ItemStack tent = ItemStack.EMPTY;

	public TentBlockEntity(BlockPos pos, BlockState state) {
		super(NomadTent.TENT_BLOCK_ENTITY, pos, state);
	}

	public ItemStack getTent() {
		return tent;
	}

	public void setTent(ItemStack stack) {
		tent = stack.copy();
		setChanged();
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		tent = input.read("tent", ItemStack.CODEC).orElse(ItemStack.EMPTY);
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		if (!tent.isEmpty()) output.store("tent", ItemStack.CODEC, tent);
	}
}
