package advRocketry.util;

import com.mojang.serialization.Dynamic;
import java.util.List;
import java.util.Set;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.References;

public final class LegacyStacks {
    private static final String VERSION = "adv_rocketry_data_version";
    private static final int FIRST_RELEASE = 3955;
    private static final Set<String> STACK_KEYS = Set.of("id", "count", "components", "Slot");

    private LegacyStacks() {}

    private static int current() {
        return SharedConstants.getCurrentVersion().dataVersion().version();
    }

    public static void mark(CompoundTag root) {
        root.putInt(VERSION, current());
    }

    public static boolean upgrade(CompoundTag root) {
        int saved = root.getIntOr(VERSION, FIRST_RELEASE);
        int current = current();
        if (saved >= current) return false;
        fixChildren(root, saved, current);
        root.putInt(VERSION, current);
        return true;
    }

    private static void fixChildren(CompoundTag tag, int saved, int current) {
        for (String key : List.copyOf(tag.keySet())) {
            Tag child = tag.get(key);
            if (child instanceof CompoundTag compound) tag.put(key, fix(compound, saved, current));
            else if (child instanceof ListTag list) fixList(list, saved, current);
        }
    }

    private static void fixList(ListTag list, int saved, int current) {
        for (int index = 0; index < list.size(); index++) {
            Tag child = list.get(index);
            if (child instanceof CompoundTag compound) list.set(index, fix(compound, saved, current));
            else if (child instanceof ListTag nested) fixList(nested, saved, current);
        }
    }

    private static Tag fix(CompoundTag tag, int saved, int current) {
        if (!isStack(tag)) {
            fixChildren(tag, saved, current);
            return tag;
        }
        return DataFixers.getDataFixer()
                .update(References.ITEM_STACK, new Dynamic<>(NbtOps.INSTANCE, tag), saved, current)
                .getValue();
    }

    private static boolean isStack(CompoundTag tag) {
        return tag.get("id") instanceof StringTag
                && tag.get("count") instanceof NumericTag
                && STACK_KEYS.containsAll(tag.keySet());
    }
}
