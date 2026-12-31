package advRocketry.rocket;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import java.util.zip.CRC32C;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import org.jspecify.annotations.Nullable;

final class FlightJournal {
    record Entry(long generation, CompoundTag data) {}

    record Reading(@Nullable Entry entry, @Nullable String problem) {}

    static final class UnconfirmedException extends IOException {
        UnconfirmedException(IOException cause) {
            super("A flight record was published but could not be confirmed", cause);
        }
    }

    static final int VERSION = 1;
    private static final int MAGIC = 0x41523346;
    private static final int HEADER = 4 + 4 + 8 + 4 + 8;
    private static final String TEMPORARY = ".tmp";

    private final Path directory;

    FlightJournal(Path directory) {
        this.directory = directory;
    }

    Path slot(UUID ship, long generation) {
        return directory.resolve(ship + "." + (generation & 1));
    }

    void write(UUID ship, Entry entry) throws IOException {
        byte[] bytes = encode(entry);
        Files.createDirectories(directory);
        Path temporary = directory.resolve(ship + TEMPORARY);
        Path target = slot(ship, entry.generation);
        try (FileChannel file = FileChannel.open(
                temporary, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE)) {
            ByteBuffer buffer = ByteBuffer.wrap(bytes);
            while (buffer.hasRemaining()) file.write(buffer);
            file.force(true);
        }
        Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        try {
            confirm(target, entry);
        } catch (IOException error) {
            throw new UnconfirmedException(error);
        }
    }

    private void confirm(Path target, Entry entry) throws IOException {
        try (FileChannel file = FileChannel.open(target, StandardOpenOption.WRITE)) {
            file.force(true);
        }
        syncDirectory();
        Entry published = decode(Files.readAllBytes(target));
        if (published.generation != entry.generation || !published.data.equals(entry.data))
            throw new IOException("Published flight record does not match what was written: " + target);
    }

    private void syncDirectory() throws IOException {
        syncDirectory(directory);
    }

    static void syncDirectory(Path directory) throws IOException {
        if (directory.getFileSystem().supportedFileAttributeViews().contains("posix"))
            try (FileChannel folder = FileChannel.open(directory, StandardOpenOption.READ)) {
                folder.force(true);
            }
    }

    Path setAside(UUID ship, long time, CompoundTag copy) throws IOException {
        Path folder = directory.resolve("ignored");
        Files.createDirectories(folder);
        Path file = folder.resolve(ship + "-" + time + ".nbt");
        NbtIo.writeCompressed(copy, file);
        return file;
    }

    List<CompoundTag> readable(UUID ship) {
        List<CompoundTag> records = new ArrayList<>();
        for (int slot = 0; slot < 2; slot++)
            try {
                records.add(decode(Files.readAllBytes(slot(ship, slot))).data);
            } catch (IOException | RuntimeException ignored) {
                continue;
            }
        return records;
    }

    void setRecordAside(UUID ship, long time) throws IOException {
        Path folder = directory.resolve("ignored");
        Files.createDirectories(folder);
        for (int slot = 0; slot < 2; slot++) {
            Path file = slot(ship, slot);
            if (Files.exists(file))
                Files.move(
                        file,
                        folder.resolve(ship + "-" + time + ".record" + slot),
                        StandardCopyOption.REPLACE_EXISTING);
        }
        syncDirectory();
    }

    Map<UUID, Reading> readAll() throws IOException {
        Map<UUID, Reading> readings = new HashMap<>();
        if (!Files.isDirectory(directory)) return readings;
        List<Path> files;
        try (Stream<Path> listed = Files.list(directory)) {
            files = listed.toList();
        }
        for (Path file : files) {
            String name = file.getFileName().toString();
            if (name.endsWith(TEMPORARY)) {
                Files.deleteIfExists(file);
                continue;
            }
            int dot = name.lastIndexOf('.');
            if (dot != 36) continue;
            try {
                UUID ship = UUID.fromString(name.substring(0, dot));
                if (!readings.containsKey(ship)) readings.put(ship, read(ship));
            } catch (IllegalArgumentException ignored) {
                continue;
            }
        }
        return readings;
    }

    Reading read(UUID ship) {
        Entry[] slots = new Entry[2];
        for (int slot = 0; slot < 2; slot++) {
            Path file = slot(ship, slot);
            if (!Files.exists(file)) continue;
            try {
                Entry entry = decode(Files.readAllBytes(file));
                if ((entry.generation & 1) != slot)
                    return new Reading(null, "flight record " + file.getFileName() + " is in the wrong slot");
                slots[slot] = entry;
            } catch (IOException | RuntimeException error) {
                return new Reading(
                        null, "flight record " + file.getFileName() + " cannot be read: " + error.getMessage());
            }
        }
        if (slots[0] != null && slots[1] != null) {
            if (Math.abs(slots[0].generation - slots[1].generation) != 1)
                return new Reading(null, "flight record generations are not consecutive");
            return new Reading(slots[0].generation > slots[1].generation ? slots[0] : slots[1], null);
        }
        if (slots[1] != null && slots[1].generation == 1) return new Reading(slots[1], null);
        return new Reading(null, "one of the two flight record files is missing");
    }

    private static byte[] encode(Entry entry) throws IOException {
        ByteArrayOutputStream packed = new ByteArrayOutputStream();
        NbtIo.writeCompressed(entry.data, packed);
        byte[] payload = packed.toByteArray();
        ByteBuffer buffer = ByteBuffer.allocate(HEADER + payload.length);
        buffer.putInt(MAGIC).putInt(VERSION).putLong(entry.generation).putInt(payload.length);
        buffer.putLong(checksum(entry.generation, payload)).put(payload);
        return buffer.array();
    }

    private static Entry decode(byte[] bytes) throws IOException {
        if (bytes.length < HEADER) throw new IOException("file is too short");
        ByteBuffer buffer = ByteBuffer.wrap(bytes);
        if (buffer.getInt() != MAGIC) throw new IOException("not a flight record");
        int version = buffer.getInt();
        if (version != VERSION) throw new IOException("unsupported version " + version);
        long generation = buffer.getLong();
        int length = buffer.getInt();
        long checksum = buffer.getLong();
        if (length != buffer.remaining()) throw new IOException("wrong length");
        byte[] payload = new byte[length];
        buffer.get(payload);
        if (generation < 1 || checksum != checksum(generation, payload)) throw new IOException("checksum mismatch");
        return new Entry(
                generation,
                NbtIo.readCompressed(
                        new DataInputStream(new ByteArrayInputStream(payload)), NbtAccounter.unlimitedHeap()));
    }

    private static long checksum(long generation, byte[] payload) {
        CRC32C sum = new CRC32C();
        sum.update(ByteBuffer.allocate(8).putLong(0, generation));
        sum.update(payload);
        return sum.getValue();
    }
}
