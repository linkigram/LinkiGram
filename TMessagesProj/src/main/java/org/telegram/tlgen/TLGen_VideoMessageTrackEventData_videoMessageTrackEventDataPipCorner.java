// Telegram Android 13.5.0, layer 239. Uses the existing TLRPC types for plugin compatibility.

package org.telegram.tlgen;

import org.telegram.tgnet.InputSerializedData;
import org.telegram.tgnet.OutputSerializedData;

public final class TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataPipCorner extends TLGen_VideoMessageTrackEventData {
    public static final int constructor = 0x2423aeb9;

    private int flags;
    public boolean left;
    public boolean bottom;

    @Override
    public String getName() {
        return "videoMessageTrackEventDataPipCorner";
    }

    @Override
    public void readParams(InputSerializedData stream, boolean exception) {
        flags = stream.readInt32(exception);
        left = hasFlag(flags, FLAG_0);
        bottom = hasFlag(flags, FLAG_1);
    }

    @Override
    public void serializeToStream(OutputSerializedData stream) {
        stream.writeInt32(constructor);
        flags = setFlag(flags, FLAG_0, left);
        flags = setFlag(flags, FLAG_1, bottom);
        stream.writeInt32(flags);
    }
}
