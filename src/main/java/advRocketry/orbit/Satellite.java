package advRocketry.orbit;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;

public final class Satellite {
    public long id;
    public SatelliteType type;
    public int powerGeneration;
    public int powerStorage;
    public int maxData;
    public HorizonModules horizonModules = HorizonModules.NONE;
    public GlobalPos horizonTarget;
    public boolean deployed;
    public int orbitPlanet = -1;
    public long deployedTime;
    public long lastTick;
    public int energy;
    public int data;
    public BiomeJob biomeJob;

    public Satellite() {}

    public Satellite(SatelliteType type, int powerGeneration, int powerStorage, int maxData) {
        this.type = type;
        this.powerGeneration = powerGeneration;
        this.powerStorage = powerStorage;
        this.maxData = maxData;
    }

    public boolean orbits(SatelliteType expected, int planet) {
        return deployed && type == expected && orbitPlanet == planet;
    }

    public Satellite copy() {
        return load(save());
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putLong("satellite_id", id);
        if (type != null) tag.putString("satellite_type", type.getSerializedName());
        tag.putInt("power_generation", powerGeneration);
        tag.putInt("power_storage", powerStorage);
        tag.putInt("max_data", maxData);
        if (horizonModules.active())
            tag.put(
                    "horizon_bonus",
                    HorizonModules.CODEC
                            .encodeStart(NbtOps.INSTANCE, horizonModules)
                            .getOrThrow());
        if (horizonTarget != null) {
            tag.putString(
                    "horizon_dimension", horizonTarget.dimension().identifier().toString());
            tag.putLong("horizon_position", horizonTarget.pos().asLong());
        }
        tag.putBoolean("deployed", deployed);
        tag.putInt("orbit_planet", orbitPlanet);
        tag.putLong("deployed_time", deployedTime);
        tag.putLong("last_tick", lastTick);
        tag.putInt("energy", energy);
        tag.putInt("data", data);
        if (biomeJob != null) tag.put("biome_job", biomeJob.save());
        return tag;
    }

    public static Satellite load(CompoundTag tag) {
        Satellite satellite = new Satellite(
                SatelliteType.byName(tag.getStringOr("satellite_type", "")),
                tag.getIntOr("power_generation", 0),
                tag.getIntOr("power_storage", 0),
                tag.getIntOr("max_data", 0));
        satellite.id = tag.getLongOr("satellite_id", 0L);
        if (tag.contains("horizon_bonus"))
            satellite.horizonModules = HorizonModules.CODEC
                    .parse(NbtOps.INSTANCE, tag.get("horizon_bonus"))
                    .result()
                    .orElse(HorizonModules.NONE);
        Identifier horizonDimension = Identifier.tryParse(tag.getStringOr("horizon_dimension", ""));
        if (horizonDimension != null && tag.contains("horizon_position"))
            satellite.horizonTarget = GlobalPos.of(
                    ResourceKey.create(Registries.DIMENSION, horizonDimension),
                    BlockPos.of(tag.getLongOr("horizon_position", 0L)));
        satellite.deployed = tag.getBooleanOr("deployed", false);
        if (tag.contains("orbit_planet")) satellite.orbitPlanet = tag.getIntOr("orbit_planet", 0);
        satellite.deployedTime = tag.getLongOr("deployed_time", 0L);
        satellite.lastTick = tag.getLongOr("last_tick", 0L);
        satellite.energy = tag.getIntOr("energy", 0);
        satellite.data = tag.getIntOr("data", 0);
        if (tag.contains("biome_job")) satellite.biomeJob = BiomeJob.load(tag.getCompoundOrEmpty("biome_job"));
        return satellite;
    }

    public static final class BiomeJob {
        public final Identifier dimension;
        public final Identifier biome;
        public final int x;
        public final int z;
        public int index;

        public BiomeJob(Identifier dimension, Identifier biome, int x, int z) {
            this.dimension = dimension;
            this.biome = biome;
            this.x = x;
            this.z = z;
        }

        public BlockPos cell(int minY) {
            return new BlockPos(x + index % 8 * 4, minY, z + index / 8 * 4);
        }

        CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putString("dimension", dimension.toString());
            tag.putString("biome", biome.toString());
            tag.putInt("x", x);
            tag.putInt("z", z);
            tag.putInt("index", index);
            return tag;
        }

        static BiomeJob load(CompoundTag tag) {
            Identifier dimension = Identifier.tryParse(tag.getStringOr("dimension", ""));
            Identifier biome = Identifier.tryParse(tag.getStringOr("biome", ""));
            if (dimension == null || biome == null) return null;
            BiomeJob job = new BiomeJob(dimension, biome, tag.getIntOr("x", 0), tag.getIntOr("z", 0));
            job.index = tag.getIntOr("index", 0);
            return job;
        }
    }
}
