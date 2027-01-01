// Telegram Android 13.5.0, layer 239. Uses the existing TLRPC types for plugin compatibility.

package org.telegram.tlgen;

import org.telegram.tgnet.InputSerializedData;
import org.telegram.tgnet.TLObject;

public abstract class TLGen_fragment_AssignUsernameResult extends TLObject {
    public static TLGen_fragment_AssignUsernameResult TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
        return TLdeserialize("fragment.AssignUsernameResult", fromConstructor(constructor), stream, constructor, exception);
    }

    private static TLGen_fragment_AssignUsernameResult fromConstructor(int constructor) {
        switch (constructor) {
            case TLGen_fragment_AssignUsernameResult_assignUsernameResultAssigned.constructor:
                return new TLGen_fragment_AssignUsernameResult_assignUsernameResultAssigned();
            case TLGen_fragment_AssignUsernameResult_assignUsernameResultWallet.constructor:
                return new TLGen_fragment_AssignUsernameResult_assignUsernameResultWallet();
        }
        return null;
    }
}
