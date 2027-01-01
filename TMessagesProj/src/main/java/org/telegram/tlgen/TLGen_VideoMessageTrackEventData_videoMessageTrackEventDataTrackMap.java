// Telegram Android 13.5.0, layer 239. Uses the existing TLRPC types for plugin compatibility.

package org.telegram.tlgen;

import org.telegram.tgnet.InputSerializedData;
import org.telegram.tgnet.OutputSerializedData;

public final class TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataTrackMap extends TLGen_VideoMessageTrackEventData {
    public static final int constructor = 0xeca706e7;

    private int flags;
    public TLGen_VideoMessageMappedTrack primary;
    public TLGen_VideoMessageMappedTrack secondary;

    @Override
    public String getName() {
        return "videoMessageTrackEventDataTrackMap";
    }

    @Override
    public void readParams(InputSerializedData stream, boolean exception) {
        flags = stream.readInt32(exception);
        primary = TLGen_VideoMessageMappedTrack.TLdeserialize(stream, stream.readInt32(exception), exception);
        if (hasFlag(flags, FLAG_0)) {
            secondary = TLGen_VideoMessageMappedTrack.TLdeserialize(stream, stream.readInt32(exception), exception);
        }
    }

    @Override
    public void serializeToStream(OutputSerializedData stream) {
        stream.writeInt32(constructor);
        flags = setFlag(flags, FLAG_0, secondary != null);
        stream.writeInt32(flags);
        primary.serializeToStream(stream);
        if (hasFlag(flags, FLAG_0)) {
            secondary.serializeToStream(stream);
        }
    }
}
