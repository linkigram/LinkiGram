// Telegram Android 13.5.0, layer 239. Uses the existing TLRPC types for plugin compatibility.

package org.telegram.tlgen;

import org.telegram.tgnet.InputSerializedData;
import org.telegram.tgnet.OutputSerializedData;
import org.telegram.tgnet.TLObject;

public final class TLGen_account_SimBindNonce extends TLObject {
    public static final int constructor = 0xe051a698;

    public String nonce;
    public int expires;

    public static TLGen_account_SimBindNonce TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
        final TLGen_account_SimBindNonce result = TLGen_account_SimBindNonce.constructor != constructor ? null : new TLGen_account_SimBindNonce();
        return TLdeserialize("account.simBindNonce", result, stream, constructor, exception);
    }

    @Override
    public String getName() {
        return "account.simBindNonce";
    }

    @Override
    public void readParams(InputSerializedData stream, boolean exception) {
        nonce = stream.readString(exception);
        expires = stream.readInt32(exception);
    }

    @Override
    public void serializeToStream(OutputSerializedData stream) {
        stream.writeInt32(constructor);
        stream.writeString(nonce);
        stream.writeInt32(expires);
    }
}
