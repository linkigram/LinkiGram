// Telegram Android 13.5.0, layer 239. Uses the existing TLRPC types for plugin compatibility.

package org.telegram.tlgen;

import org.telegram.tgnet.InputSerializedData;
import org.telegram.tgnet.OutputSerializedData;
import org.telegram.tgnet.TLObject;

public final class TLGen_TranscriptionTimestamp extends TLObject {
    public static final int constructor = 0xc1032f2;

    public int offset;
    public int time_ms;

    public static TLGen_TranscriptionTimestamp TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
        final TLGen_TranscriptionTimestamp result = TLGen_TranscriptionTimestamp.constructor != constructor ? null : new TLGen_TranscriptionTimestamp();
        return TLdeserialize("transcriptionTimestamp", result, stream, constructor, exception);
    }

    @Override
    public String getName() {
        return "transcriptionTimestamp";
    }

    @Override
    public void readParams(InputSerializedData stream, boolean exception) {
        offset = stream.readInt32(exception);
        time_ms = stream.readInt32(exception);
    }

    @Override
    public void serializeToStream(OutputSerializedData stream) {
        stream.writeInt32(constructor);
        stream.writeInt32(offset);
        stream.writeInt32(time_ms);
    }
}
