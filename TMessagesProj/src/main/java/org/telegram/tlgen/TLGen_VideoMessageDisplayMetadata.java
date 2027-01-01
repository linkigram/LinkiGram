// Telegram Android 13.5.0, layer 239. Uses the existing TLRPC types for plugin compatibility.

package org.telegram.tlgen;

import org.telegram.tgnet.InputSerializedData;
import org.telegram.tgnet.OutputSerializedData;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.Vector;

import java.util.ArrayList;

public final class TLGen_VideoMessageDisplayMetadata extends TLObject {
    public static final int constructor = 0xd42e08eb;

    public ArrayList<TLGen_VideoMessageTrackEvent> events = new ArrayList<>();

    public static TLGen_VideoMessageDisplayMetadata TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
        final TLGen_VideoMessageDisplayMetadata result = TLGen_VideoMessageDisplayMetadata.constructor != constructor ? null : new TLGen_VideoMessageDisplayMetadata();
        return TLdeserialize("videoMessageDisplayMetadata", result, stream, constructor, exception);
    }

    @Override
    public String getName() {
        return "videoMessageDisplayMetadata";
    }

    @Override
    public void readParams(InputSerializedData stream, boolean exception) {
        events = Vector.deserialize(stream, TLGen_VideoMessageTrackEvent::TLdeserialize, exception);
    }

    @Override
    public void serializeToStream(OutputSerializedData stream) {
        stream.writeInt32(constructor);
        Vector.serialize(stream, events);
    }
}
