// Telegram Android 13.5.0, layer 239. Uses the existing TLRPC types for plugin compatibility.

package org.telegram.tlgen;

import org.telegram.tgnet.InputSerializedData;
import org.telegram.tgnet.OutputSerializedData;
import org.telegram.tgnet.TLObject;

public final class TLGen_VideoMessageTrackEvent extends TLObject {
    public static final int constructor = 0xbf7291fb;

    private int flags;
    public boolean instant;
    public long pts;
    public TLGen_VideoMessageTrackEventData data;

    public static TLGen_VideoMessageTrackEvent TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
        final TLGen_VideoMessageTrackEvent result = TLGen_VideoMessageTrackEvent.constructor != constructor ? null : new TLGen_VideoMessageTrackEvent();
        return TLdeserialize("videoMessageTrackEvent", result, stream, constructor, exception);
    }

    @Override
    public String getName() {
        return "videoMessageTrackEvent";
    }

    @Override
    public void readParams(InputSerializedData stream, boolean exception) {
        flags = stream.readInt32(exception);
        instant = hasFlag(flags, FLAG_0);
        pts = stream.readInt64(exception);
        data = TLGen_VideoMessageTrackEventData.TLdeserialize(stream, stream.readInt32(exception), exception);
    }

    @Override
    public void serializeToStream(OutputSerializedData stream) {
        stream.writeInt32(constructor);
        flags = setFlag(flags, FLAG_0, instant);
        stream.writeInt32(flags);
        stream.writeInt64(pts);
        data.serializeToStream(stream);
    }
}
