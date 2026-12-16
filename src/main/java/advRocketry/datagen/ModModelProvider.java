package advRocketry.datagen;

import advRocketry.Main;
import net.minecraft.client.data.models.BlockModelGenerators;
import net.minecraft.client.data.models.ItemModelGenerators;
import net.minecraft.client.data.models.ModelProvider;
import net.minecraft.data.PackOutput;

final class ModModelProvider extends ModelProvider {
    ModModelProvider(PackOutput output) {
        super(output, Main.MODID);
    }

    @Override
    protected void registerModels(BlockModelGenerators blockModels, ItemModelGenerators itemModels) {
        new ModBlockStates(blockModels).run();
        new ModItemModels(itemModels.itemModelOutput, itemModels.modelOutput).run();
    }
}
