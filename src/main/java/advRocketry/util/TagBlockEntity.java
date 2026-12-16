package advRocketry.util;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

public abstract class TagBlockEntity extends BlockEntity {
    protected TagBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    protected final void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        var tag = new CompoundTag();
        saveTag(tag, TagIo.registries(level));
        LegacyStacks.mark(tag);
        output.store(tag);
    }

    @Override
    protected final void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        var tag = TagIo.read(input);
        LegacyStacks.upgrade(tag);
        loadTag(tag, input.lookup());
    }

    protected void saveTag(CompoundTag tag, HolderLookup.Provider registries) {}

    protected void loadTag(CompoundTag tag, HolderLookup.Provider registries) {}
}
