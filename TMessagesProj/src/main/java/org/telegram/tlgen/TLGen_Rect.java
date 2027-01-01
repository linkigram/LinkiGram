// Telegram Android 13.5.0, layer 239. Uses the existing TLRPC types for plugin compatibility.

package org.telegram.tlgen;

import org.telegram.tgnet.InputSerializedData;
import org.telegram.tgnet.OutputSerializedData;
import org.telegram.tgnet.TLObject;

public final class TLGen_Rect extends TLObject {
    public static final int constructor = 0x2dc04837;

    public int x;
    public int y;
    public int w;
    public int h;

    public static TLGen_Rect TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
        final TLGen_Rect result = TLGen_Rect.constructor != constructor ? null : new TLGen_Rect();
        return TLdeserialize("rect", result, stream, constructor, exception);
    }

    @Override
    public String getName() {
        return "rect";
    }

    @Override
    public void readParams(InputSerializedData stream, boolean exception) {
        x = stream.readInt32(exception);
        y = stream.readInt32(exception);
        w = stream.readInt32(exception);
        h = stream.readInt32(exception);
    }

    @Override
    public void serializeToStream(OutputSerializedData stream) {
        stream.writeInt32(constructor);
        stream.writeInt32(x);
        stream.writeInt32(y);
        stream.writeInt32(w);
        stream.writeInt32(h);
    }
}
