package net.fabricmc.fabric.api.networking.v1;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.util.Objects;
import net.minecraft.network.FriendlyByteBuf;

/** Keep the source indices, sharing and reference counts of the corresponding ByteBuf operation. */
public final class FriendlyByteBufs {
    private static final FriendlyByteBuf EMPTY = new FriendlyByteBuf(Unpooled.EMPTY_BUFFER);
    private FriendlyByteBufs() {}

    public static FriendlyByteBuf empty() { return EMPTY; }
    public static FriendlyByteBuf create() { return new FriendlyByteBuf(Unpooled.buffer()); }

    public static FriendlyByteBuf readBytes(ByteBuf source, int length) {
        return new FriendlyByteBuf(Objects.requireNonNull(source, "ByteBuf cannot be null").readBytes(length));
    }

    public static FriendlyByteBuf readSlice(ByteBuf source, int length) {
        return new FriendlyByteBuf(Objects.requireNonNull(source, "ByteBuf cannot be null").readSlice(length));
    }

    public static FriendlyByteBuf readRetainedSlice(ByteBuf source, int length) {
        return new FriendlyByteBuf(Objects.requireNonNull(source, "ByteBuf cannot be null").readRetainedSlice(length));
    }

    public static FriendlyByteBuf copy(ByteBuf source) {
        return new FriendlyByteBuf(Objects.requireNonNull(source, "ByteBuf cannot be null").copy());
    }

    public static FriendlyByteBuf copy(ByteBuf source, int index, int length) {
        return new FriendlyByteBuf(Objects.requireNonNull(source, "ByteBuf cannot be null").copy(index, length));
    }

    public static FriendlyByteBuf slice(ByteBuf source) {
        return new FriendlyByteBuf(Objects.requireNonNull(source, "ByteBuf cannot be null").slice());
    }

    public static FriendlyByteBuf slice(ByteBuf source, int index, int length) {
        return new FriendlyByteBuf(Objects.requireNonNull(source, "ByteBuf cannot be null").slice(index, length));
    }

    public static FriendlyByteBuf retainedSlice(ByteBuf source) {
        return new FriendlyByteBuf(Objects.requireNonNull(source, "ByteBuf cannot be null").retainedSlice());
    }

    public static FriendlyByteBuf retainedSlice(ByteBuf source, int index, int length) {
        return new FriendlyByteBuf(Objects.requireNonNull(source, "ByteBuf cannot be null").retainedSlice(index, length));
    }

    public static FriendlyByteBuf duplicate(ByteBuf source) {
        return new FriendlyByteBuf(Objects.requireNonNull(source, "ByteBuf cannot be null").duplicate());
    }

    public static FriendlyByteBuf retainedDuplicate(ByteBuf source) {
        return new FriendlyByteBuf(Objects.requireNonNull(source, "ByteBuf cannot be null").retainedDuplicate());
    }
}
