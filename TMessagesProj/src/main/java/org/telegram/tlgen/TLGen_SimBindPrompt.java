// Telegram Android 13.5.0, layer 239. Uses the existing TLRPC types for plugin compatibility.

package org.telegram.tlgen;

import org.telegram.tgnet.InputSerializedData;
import org.telegram.tgnet.OutputSerializedData;
import org.telegram.tgnet.TLEnum;
import org.telegram.tgnet.TLParseException;

public enum TLGen_SimBindPrompt implements TLEnum {
    simBindPromptBind(0x6c329f87),
    simBindPromptPermission(0x22e0aff0),
    simBindPromptWarning(0xdd3bb089);

    private final int constructor;

    TLGen_SimBindPrompt(int constructor) {
        this.constructor = constructor;
    }

    public static TLGen_SimBindPrompt TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
        final TLGen_SimBindPrompt result = fromConstructor(constructor);
        if (result == null) {
            TLParseException.doThrowOrLog(stream, "SimBindPrompt", constructor, exception);
        }
        return result;
    }

    private static TLGen_SimBindPrompt fromConstructor(int constructor) {
        switch (constructor) {
            case 0x6c329f87:
                return simBindPromptBind;
            case 0x22e0aff0:
                return simBindPromptPermission;
            case 0xdd3bb089:
                return simBindPromptWarning;
        }
        return null;
    }

    @Override
    public void serializeToStream(OutputSerializedData stream) {
        stream.writeInt32(constructor);
    }
}
