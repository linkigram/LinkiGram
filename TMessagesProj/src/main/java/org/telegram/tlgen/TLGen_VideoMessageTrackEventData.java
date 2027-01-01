// Telegram Android 13.5.0, layer 239. Uses the existing TLRPC types for plugin compatibility.

package org.telegram.tlgen;

import org.telegram.tgnet.InputSerializedData;
import org.telegram.tgnet.TLObject;

public abstract class TLGen_VideoMessageTrackEventData extends TLObject {
    public static TLGen_VideoMessageTrackEventData TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
        return TLdeserialize("VideoMessageTrackEventData", fromConstructor(constructor), stream, constructor, exception);
    }

    private static TLGen_VideoMessageTrackEventData fromConstructor(int constructor) {
        switch (constructor) {
            case TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataLayout.constructor:
                return new TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataLayout();
            case TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataPipCorner.constructor:
                return new TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataPipCorner();
            case TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataPipMove.constructor:
                return new TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataPipMove();
            case TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataShape.constructor:
                return new TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataShape();
            case TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataTrackMap.constructor:
                return new TLGen_VideoMessageTrackEventData_videoMessageTrackEventDataTrackMap();
        }
        return null;
    }
}
