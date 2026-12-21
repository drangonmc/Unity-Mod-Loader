package mc.unity.adapter.neoforge;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** One compressed stream per data map. Ordered packets publish only the complete reload. */
final class DataMapWire {
    static final int PART = 64 * 1024;
    private static final int MAX_BYTES = 64 * 1024 * 1024;
    private static final int MAX_MAPS = 4096;
    private static final int MAX_PARTS = MAX_BYTES / PART + MAX_MAPS;

    record Frame(UUID batch, int sequence, boolean endMap, boolean endBatch, byte[] bytes)
            implements CustomPacketPayload {
        static final Type<Frame> ID = new Type<>(Identifier.parse("unity:registry_data_maps_v2"));
        public Type<Frame> type() { return ID; }
    }

    static final StreamCodec<RegistryFriendlyByteBuf, Frame> CODEC = StreamCodec.of((buf, frame) -> {
        buf.writeUUID(frame.batch());
        buf.writeVarInt(frame.sequence());
        buf.writeBoolean(frame.endMap());
        buf.writeBoolean(frame.endBatch());
        buf.writeByteArray(frame.bytes());
    }, buf -> new Frame(buf.readUUID(), buf.readVarInt(), buf.readBoolean(), buf.readBoolean(), buf.readByteArray(PART)));

    static List<Frame> encode(JsonArray maps) {
        if (maps.size() > MAX_MAPS) throw new IllegalArgumentException("Too many synchronized data maps");
        var batch = UUID.randomUUID();
        var frames = new ArrayList<Frame>();
        int remaining = MAX_BYTES, encoded = MAX_BYTES;
        for (int i = 0; i < maps.size(); i++) {
            byte[] raw = maps.get(i).toString().getBytes(StandardCharsets.UTF_8);
            if ((remaining -= raw.length) < 0) throw new IllegalArgumentException("Data maps exceed snapshot limit");
            var bytes = new ByteArrayOutputStream();
            try (var stream = new GZIPOutputStream(bytes)) {
                stream.write(raw);
            } catch (IOException failure) { throw new UncheckedIOException(failure); }
            var packed = bytes.toByteArray();
            if ((encoded -= packed.length) < 0) throw new IllegalArgumentException("Encoded data maps exceed snapshot limit");
            for (int from = 0; from < packed.length; from += PART) {
                int to = Math.min(from + PART, packed.length);
                boolean last = to == packed.length;
                frames.add(new Frame(batch, frames.size(), last, last && i + 1 == maps.size(), Arrays.copyOfRange(packed, from, to)));
            }
        }
        return List.copyOf(frames);
    }

    static final class Receiver {
        private UUID batch;
        private int sequence, packedRemaining, remaining;
        private JsonArray maps;
        private ByteArrayOutputStream current;

        void reset() {
            batch = null;
            maps = null;
            current = null;
        }

        JsonArray accept(Frame frame) {
            try {
                if (frame.sequence() == 0) {
                    batch = frame.batch();
                    sequence = 0;
                    remaining = packedRemaining = MAX_BYTES;
                    maps = new JsonArray();
                    current = new ByteArrayOutputStream();
                }
                if (!frame.batch().equals(batch) || frame.sequence() != sequence || sequence >= MAX_PARTS ||
                    frame.bytes().length == 0 || frame.bytes().length > PART || frame.endBatch() && !frame.endMap() ||
                    frame.bytes().length > packedRemaining)
                    throw new IllegalArgumentException("Invalid data map frame");
                packedRemaining -= frame.bytes().length;
                sequence++;
                current.writeBytes(frame.bytes());
                if (!frame.endMap()) return null;
                if (maps.size() >= MAX_MAPS) throw new IllegalArgumentException("Too many data maps");
                byte[] raw;
                try (var stream = new GZIPInputStream(new ByteArrayInputStream(current.toByteArray()))) {
                    raw = stream.readNBytes(remaining + 1);
                }
                if ((remaining -= raw.length) < 0) throw new IllegalArgumentException("Oversize data map stream");
                maps.add(JsonParser.parseString(new String(raw, StandardCharsets.UTF_8)).getAsJsonObject());
                current.reset();
                if (!frame.endBatch()) return null;
                var completed = maps;
                reset();
                return completed;
            } catch (IOException failure) {
                reset();
                throw new IllegalArgumentException("Corrupt data map stream", failure);
            } catch (RuntimeException failure) {
                reset();
                throw failure;
            }
        }
    }
}
