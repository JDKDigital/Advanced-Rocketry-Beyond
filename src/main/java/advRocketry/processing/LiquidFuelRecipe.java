package advRocketry.processing;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.PlacementInfo;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeBookCategory;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;

public record LiquidFuelRecipe(SizedFluidIngredient fuel, int ticks, int fePerTick)
        implements Recipe<LiquidFuelRecipe.Input> {
    public static final MapCodec<LiquidFuelRecipe> CODEC = RecordCodecBuilder.<LiquidFuelRecipe>mapCodec(instance ->
                    instance.group(
                                    SizedFluidIngredient.CODEC.fieldOf("fuel").forGetter(LiquidFuelRecipe::fuel),
                                    Codec.intRange(1, 1000000).fieldOf("ticks").forGetter(LiquidFuelRecipe::ticks),
                                    Codec.intRange(1, FuelGeneratorBlockEntity.CAPACITY)
                                            .fieldOf("fe_per_tick")
                                            .forGetter(LiquidFuelRecipe::fePerTick))
                            .apply(instance, LiquidFuelRecipe::new))
            .validate(recipe -> recipe.fuel().amount() <= FuelGeneratorBlockEntity.TANK_CAPACITY
                    ? DataResult.success(recipe)
                    : DataResult.error(() -> "Fuel amount exceeds the generator's 16000 mB tank"));

    public long totalEnergy() {
        return (long) ticks * fePerTick;
    }

    public record Input(FluidStack fluid) implements RecipeInput {
        @Override
        public ItemStack getItem(int index) {
            throw new IndexOutOfBoundsException(index);
        }

        @Override
        public int size() {
            return 0;
        }

        @Override
        public boolean isEmpty() {
            return fluid.isEmpty();
        }
    }

    @Override
    public boolean matches(Input input, Level level) {
        return fuel.test(input.fluid());
    }

    @Override
    public ItemStack assemble(Input input) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean isSpecial() {
        return true;
    }

    @Override
    public boolean showNotification() {
        return false;
    }

    @Override
    public String group() {
        return "";
    }

    @Override
    public PlacementInfo placementInfo() {
        return PlacementInfo.NOT_PLACEABLE;
    }

    @Override
    public RecipeBookCategory recipeBookCategory() {
        return ProcessingRegistry.RECIPE_BOOK_CATEGORY.get();
    }

    @Override
    public RecipeType<LiquidFuelRecipe> getType() {
        return ProcessingRegistry.LIQUID_FUEL_TYPE.get();
    }

    @Override
    public RecipeSerializer<LiquidFuelRecipe> getSerializer() {
        return ProcessingRegistry.LIQUID_FUEL_SERIALIZER.get();
    }

    public static RecipeSerializer<LiquidFuelRecipe> serializer() {
        return new RecipeSerializer<>(CODEC, ByteBufCodecs.fromCodecWithRegistries(CODEC.codec()));
    }
}
