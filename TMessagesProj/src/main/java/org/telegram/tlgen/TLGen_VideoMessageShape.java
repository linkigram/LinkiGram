// Telegram Android 13.5.0, layer 239. Uses the existing TLRPC types for plugin compatibility.

package org.telegram.tlgen;

import org.telegram.tgnet.InputSerializedData;
import org.telegram.tgnet.OutputSerializedData;
import org.telegram.tgnet.TLEnum;
import org.telegram.tgnet.TLParseException;

public enum TLGen_VideoMessageShape implements TLEnum {
    videoMessageShapeCircle(0xeb155c78),
    videoMessageShapeHeart(0xdb716a17),
    videoMessageShapeHexagon(0x3f7eac83),
    videoMessageShapeSquircle(0xe7d6141a);

    private final int constructor;

    TLGen_VideoMessageShape(int constructor) {
        this.constructor = constructor;
    }

    public static TLGen_VideoMessageShape TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
        final TLGen_VideoMessageShape result = fromConstructor(constructor);
        if (result == null) {
            TLParseException.doThrowOrLog(stream, "VideoMessageShape", constructor, exception);
        }
        return result;
    }

    private static TLGen_VideoMessageShape fromConstructor(int constructor) {
        switch (constructor) {
            case 0xeb155c78:
                return videoMessageShapeCircle;
            case 0xdb716a17:
                return videoMessageShapeHeart;
            case 0x3f7eac83:
                return videoMessageShapeHexagon;
            case 0xe7d6141a:
                return videoMessageShapeSquircle;
        }
        return null;
    }

    @Override
    public void serializeToStream(OutputSerializedData stream) {
        stream.writeInt32(constructor);
    }
}
