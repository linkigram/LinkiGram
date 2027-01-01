// Telegram Android 13.5.0, layer 239. Uses the existing TLRPC types for plugin compatibility.

package org.telegram.tlgen;

import org.telegram.tgnet.InputSerializedData;
import org.telegram.tgnet.OutputSerializedData;

public final class TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataShape extends TLGen_VideoMessageTrackEventData {
    public static final int constructor = 0x1792bf72;

    public TLGen_VideoMessageShape shape;

    @Override
    public String getName() {
        return "videoMessageTrackEventDataShape";
    }

    @Override
    public void readParams(InputSerializedData stream, boolean exception) {
        shape = TLGen_VideoMessageShape.TLdeserialize(stream, stream.readInt32(exception), exception);
    }

    @Override
    public void serializeToStream(OutputSerializedData stream) {
        stream.writeInt32(constructor);
        shape.serializeToStream(stream);
    }
}
