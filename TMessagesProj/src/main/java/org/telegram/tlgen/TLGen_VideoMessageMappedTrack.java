// Telegram Android 13.5.0, layer 239. Uses the existing TLRPC types for plugin compatibility.

package org.telegram.tlgen;

import org.telegram.tgnet.InputSerializedData;
import org.telegram.tgnet.OutputSerializedData;
import org.telegram.tgnet.TLObject;

public final class TLGen_VideoMessageMappedTrack extends TLObject {
    public static final int constructor = 0xc5f46c2a;

    public TLGen_Rect rect;

    public static TLGen_VideoMessageMappedTrack TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
        final TLGen_VideoMessageMappedTrack result = TLGen_VideoMessageMappedTrack.constructor != constructor ? null : new TLGen_VideoMessageMappedTrack();
        return TLdeserialize("videoMessageMappedTrack", result, stream, constructor, exception);
    }

    @Override
    public String getName() {
        return "videoMessageMappedTrack";
    }

    @Override
    public void readParams(InputSerializedData stream, boolean exception) {
        rect = TLGen_Rect.TLdeserialize(stream, stream.readInt32(exception), exception);
    }

    @Override
    public void serializeToStream(OutputSerializedData stream) {
        stream.writeInt32(constructor);
        rect.serializeToStream(stream);
    }
}
