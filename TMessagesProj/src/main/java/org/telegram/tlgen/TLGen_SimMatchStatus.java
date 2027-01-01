// Telegram Android 13.5.0, layer 239. Uses the existing TLRPC types for plugin compatibility.

package org.telegram.tlgen;

import org.telegram.tgnet.InputSerializedData;
import org.telegram.tgnet.OutputSerializedData;
import org.telegram.tgnet.TLEnum;
import org.telegram.tgnet.TLParseException;

public enum TLGen_SimMatchStatus implements TLEnum {
    simMatchStatusMatched(0x52a9fe38),
    simMatchStatusNoNumberOnSim(0x2f20488),
    simMatchStatusNoPermission(0xbdca781),
    simMatchStatusNumberMismatch(0x6441a024),
    simMatchStatusSimMissing(0x82b28db6),
    simMatchStatusUnsupported(0x371baa0c);

    private final int constructor;

    TLGen_SimMatchStatus(int constructor) {
        this.constructor = constructor;
    }

    public static TLGen_SimMatchStatus TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
        final TLGen_SimMatchStatus result = fromConstructor(constructor);
        if (result == null) {
            TLParseException.doThrowOrLog(stream, "SimMatchStatus", constructor, exception);
        }
        return result;
    }

    private static TLGen_SimMatchStatus fromConstructor(int constructor) {
        switch (constructor) {
            case 0x52a9fe38:
                return simMatchStatusMatched;
            case 0x2f20488:
                return simMatchStatusNoNumberOnSim;
            case 0xbdca781:
                return simMatchStatusNoPermission;
            case 0x6441a024:
                return simMatchStatusNumberMismatch;
            case 0x82b28db6:
                return simMatchStatusSimMissing;
            case 0x371baa0c:
                return simMatchStatusUnsupported;
        }
        return null;
    }

    @Override
    public void serializeToStream(OutputSerializedData stream) {
        stream.writeInt32(constructor);
    }
}
