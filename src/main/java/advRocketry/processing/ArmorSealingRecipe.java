package advRocketry.processing;

import advRocketry.life.SpaceBreathing;
import advRocketry.life.SpaceSuitItem;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.crafting.PlacementInfo;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeBookCategory;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.equipment.ArmorType;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.crafting.SizedIngredient;

/** Datapack-controlled materials and cost for preserving and sealing one armor stack. */
public record ArmorSealingRecipe(ArmorType armorType, List<SizedIngredient> materials, int ticks, int energy)
        implements Recipe<SingleRecipeInput> {
    public static final MapCodec<ArmorSealingRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                    ArmorType.CODEC.fieldOf("armor_type").forGetter(ArmorSealingRecipe::armorType),
                    SizedIngredient.NESTED_CODEC
                            .listOf(0, 32)
                            .fieldOf("materials")
                            .forGetter(ArmorSealingRecipe::materials),
                    Codec.intRange(1, 1000000).fieldOf("ticks").forGetter(ArmorSealingRecipe::ticks),
                    Codec.intRange(0, Integer.MAX_VALUE).fieldOf("energy").forGetter(ArmorSealingRecipe::energy))
            .apply(instance, ArmorSealingRecipe::new));

    public ArmorSealingRecipe {
        materials = List.copyOf(materials);
    }

    public static ArmorSealingRecipe find(Level level, ItemStack armor) {
        SingleRecipeInput input = new SingleRecipeInput(armor);
        for (var holder : ProcessingRecipes.all(level, ProcessingRegistry.SEALING_TYPE.get()))
            if (holder.value().matches(input, level)) return holder.value();
        return null;
    }

    @Override
    public boolean matches(SingleRecipeInput input, Level level) {
        ItemStack armor = input.item();
        Equippable equippable = armor.get(DataComponents.EQUIPPABLE);
        return isArmor(armor)
                && equippable.slot() == armorType.getSlot()
                && !(armor.getItem() instanceof SpaceSuitItem)
                && !SpaceBreathing.sealed(level, armor);
    }

    public static boolean isArmor(ItemStack stack) {
        if (stack.get(DataComponents.EQUIPPABLE) == null) return false;
        return stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY).modifiers().stream()
                .anyMatch(entry -> entry.attribute().is(Attributes.ARMOR)
                        || entry.attribute().is(Attributes.ARMOR_TOUGHNESS));
    }

    @Override
    public ItemStack assemble(SingleRecipeInput input) {
        return ItemStack.EMPTY;
    }

    public ItemStack sealed(HolderLookup.Provider registries, ItemStack armor) {
        ItemStack output = armor.copyWithCount(1);
        output.enchant(registries.lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(SpaceBreathing.KEY), 1);
        return output;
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
    public RecipeType<ArmorSealingRecipe> getType() {
        return ProcessingRegistry.SEALING_TYPE.get();
    }

    @Override
    public RecipeSerializer<ArmorSealingRecipe> getSerializer() {
        return ProcessingRegistry.SEALING_SERIALIZER.get();
    }

    public static RecipeSerializer<ArmorSealingRecipe> serializer() {
        return new RecipeSerializer<>(CODEC, ByteBufCodecs.fromCodecWithRegistries(CODEC.codec()));
    }
}
