package advRocketry.processing;

import advRocketry.Main;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

public enum MachineType {
    LATHE("lathe", "lathe"),
    ROLLING_MACHINE("rolling_machine", "rollingmachine"),
    CRYSTALLIZER("crystallizer", "crystallizer"),
    ELECTROLYZER("electrolyzer", "electrolyser"),
    CHEMICAL_REACTOR("chemical_reactor", "rollingmachine"),
    CUTTING_MACHINE("cutting_machine", "cuttingmachine"),
    PRECISION_ASSEMBLER("precision_assembler", "precass"),
    PRECISION_LASER_ETCHER("precision_laser_etcher", "lathe"),
    CENTRIFUGE("centrifuge", "electrolyser"),
    ELECTRIC_ARC_FURNACE("electric_arc_furnace", "electricarcfurnace"),
    PLATE_PRESS("plate_press", null);

    public static final Codec<Identifier> ID_CODEC = Codec.STRING.comapFlatMap(MachineType::parse, MachineType::format);

    public static final List<MachineType> MULTIBLOCKS =
            Arrays.stream(values()).filter(MachineType::multiblock).toList();

    private final String id;
    private final String sound;

    MachineType(String id, String sound) {
        this.id = id;
        this.sound = sound;
    }

    public String id() {
        return id;
    }

    public Identifier identifier() {
        return Identifier.fromNamespaceAndPath(Main.MODID, id);
    }

    public boolean is(Identifier machine) {
        return identifier().equals(machine);
    }

    public String sound() {
        return sound;
    }

    public boolean multiblock() {
        return this != PLATE_PRESS;
    }

    public static MachineType byId(String id) {
        for (MachineType type : values()) if (type.id.equals(id)) return type;
        return null;
    }

    public static DataResult<Identifier> parse(String id) {
        Identifier machine = id.contains(":") ? Identifier.tryParse(id) : Identifier.tryBuild(Main.MODID, id);
        return machine != null && exists(machine)
                ? DataResult.success(machine)
                : DataResult.error(() -> "Unknown machine " + id);
    }

    private static boolean exists(Identifier machine) {
        return PLATE_PRESS.is(machine) || BuiltInRegistries.BLOCK.getValue(machine) instanceof ProcessingBlock;
    }

    private static String format(Identifier machine) {
        return machine.getNamespace().equals(Main.MODID) ? machine.getPath() : machine.toString();
    }
}
