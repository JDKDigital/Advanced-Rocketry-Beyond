package advRocketry.space;

import advRocketry.Main;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.TintedParticleLeavesBlock;
import net.minecraft.world.level.block.TransparentBlock;
import net.minecraft.world.level.block.grower.TreeGrower;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.providers.number.ints.ContextIntProviders;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class BiomeMaterials {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Main.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Main.MODID);
    public static final Map<String, Supplier<Block>> ALL = new LinkedHashMap<>();
    public static final Map<String, String> PLANTS = new LinkedHashMap<>();
    public static final String[] STONES = {
        "weathered_basalt",
        "cooling_crust",
        "mineral_crust",
        "strike_glass",
        "lunar_breccia",
        "dark_regolith",
        "banded_stone",
        "wet_slate",
        "glacial_stone",
        "porous_stone"
    };
    public static final String[] SOILS = {"rooted_loam", "alluvial_silt", "volcanic_ash", "luminous_moss"};

    static {
        for (String name : STONES) {
            if (name.equals("strike_glass")) {
                add(
                        name,
                        TransparentBlock::new,
                        () -> BlockBehaviour.Properties.ofFullCopy(Blocks.GLASS)
                                .strength(1.8f, 6)
                                .requiresCorrectToolForDrops());
            } else {
                add(
                        name,
                        Block::new,
                        () -> BlockBehaviour.Properties.ofFullCopy(Blocks.STONE)
                                .strength(1.8f, 6)
                                .lightLevel(s -> name.equals("cooling_crust") ? 2 : 0));
            }
        }
        for (String name : SOILS)
            add(
                    name,
                    Block::new,
                    () -> BlockBehaviour.Properties.ofFullCopy(Blocks.DIRT)
                            .sound(name.equals("volcanic_ash") ? SoundType.SAND : SoundType.ROOTED_DIRT)
                            .lightLevel(s -> name.equals("luminous_moss") ? 3 : 0));
        add(
                "rootwood_log",
                properties -> new FlammablePillar(properties, 5, 5),
                () -> BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_LOG));
        add(
                "stripped_rootwood_log",
                properties -> new FlammablePillar(properties, 5, 5),
                () -> BlockBehaviour.Properties.ofFullCopy(Blocks.STRIPPED_OAK_LOG));
        add(
                "rootwood_planks",
                properties -> new FlammableBlock(properties, 5, 20),
                () -> BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS));
        add(
                "rootwood_leaves",
                properties -> new FlammableLeaves(properties, 30, 60),
                () -> BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_LEAVES));
        add(
                "rootwood_sapling",
                properties -> new SaplingBlock(
                        new TreeGrower(
                                "rootwood",
                                WeightedList.of(ResourceKey.create(Registries.FEATURE, id("rootwood_tree"))),
                                WeightedList.of(),
                                WeightedList.of(),
                                ResourceKey.create(Registries.FEATURE, id("rootwood_tree"))),
                        properties),
                () -> BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_SAPLING));
        plant("fan_fern", "floor", 0);
        plant("spiral_seedling", "floor", 0);
        plant("forest_groundcover", "floor", 0);
        plant("fallen_foliage", "floor", 0);
        plant("hanging_roots", "ceiling", 0);
        plant("luminous_seed_cluster", "ceiling", 5);
        plant("shelf_fungus", "wall", 2);
        plant("cave_blossom", "floor", 4);
        plant("jointed_reeds", "floor", 0);
        plant("marsh_sedge", "floor", 0);
        plant("floating_leaves", "floating", 0);
        plant("aquatic_frond", "aquatic", 0);
        plant("vent_growth", "heat", 3);
        plant("ember_curl", "heat", 1);
        plant("storm_blades", "heat", 0);
        plant("spark_mushroom", "heat", 5);
        plant("mineral_bloom", "mineral", 2);
        plant("salt_shrub", "shore", 0);
    }

    private BiomeMaterials() {}

    private static void add(
            String name,
            Function<BlockBehaviour.Properties, Block> factory,
            Supplier<BlockBehaviour.Properties> properties) {
        var entry = BLOCKS.registerBlock(name, factory, properties);
        ALL.put(name, entry);
        ITEMS.registerSimpleBlockItem(
                name,
                entry,
                () -> compostable(name)
                        ? new Item.Properties().compostable(ContextIntProviders.COMPOSTABLE_LOW)
                        : new Item.Properties());
    }

    private static boolean compostable(String name) {
        String habitat = PLANTS.get(name);
        if (habitat != null) return !habitat.equals("heat") && !habitat.equals("mineral");
        return name.equals("rootwood_leaves") || name.equals("rootwood_sapling");
    }

    private static void plant(String name, String habitat, int light) {
        PLANTS.put(name, habitat);
        add(
                name,
                properties -> new HabitatPlantBlock(habitat, properties),
                () -> BlockBehaviour.Properties.of()
                        .noCollision()
                        .instabreak()
                        .sound(SoundType.GRASS)
                        .lightLevel(s -> light));
    }

    public static Identifier id(String name) {
        return Identifier.fromNamespaceAndPath(Main.MODID, name);
    }

    public static Block block(String name) {
        return ALL.get(name).get();
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
    }

    private static final class FlammablePillar extends RotatedPillarBlock {
        private final int ignite;
        private final int burn;

        FlammablePillar(BlockBehaviour.Properties properties, int ignite, int burn) {
            super(properties);
            this.ignite = ignite;
            this.burn = burn;
        }

        @Override
        public int getFlammability(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
            return burn;
        }

        @Override
        public int getFireSpreadSpeed(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
            return ignite;
        }
    }

    private static final class FlammableBlock extends Block {
        private final int ignite;
        private final int burn;

        FlammableBlock(BlockBehaviour.Properties properties, int ignite, int burn) {
            super(properties);
            this.ignite = ignite;
            this.burn = burn;
        }

        @Override
        public int getFlammability(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
            return burn;
        }

        @Override
        public int getFireSpreadSpeed(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
            return ignite;
        }
    }

    private static final class FlammableLeaves extends TintedParticleLeavesBlock {
        private final int ignite;
        private final int burn;

        FlammableLeaves(BlockBehaviour.Properties properties, int ignite, int burn) {
            super(0.01F, properties);
            this.ignite = ignite;
            this.burn = burn;
        }

        @Override
        public int getFlammability(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
            return burn;
        }

        @Override
        public int getFireSpreadSpeed(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
            return ignite;
        }
    }
}
