// Telegram Android 13.5.0, layer 239. Uses the existing TLRPC types for plugin compatibility.

package org.telegram.tlgen;

import org.telegram.tgnet.InputSerializedData;
import org.telegram.tgnet.OutputSerializedData;
import org.telegram.tgnet.TLMethod;

public final class TLMethod_account_requestSimBindNative extends TLMethod<TLGen_account_SimBindNonce> {
    public static final int constructor = 0x508ffc04;

    @Override
    public String getName() {
        return "account.requestSimBindNative";
    }

    @Override
    public TLGen_account_SimBindNonce deserializeResponseT(InputSerializedData stream, int constructor, boolean exception) {
        return TLGen_account_SimBindNonce.TLdeserialize(stream, constructor, exception);
    }

    @Override
    public void serializeToStream(OutputSerializedData stream) {
        stream.writeInt32(constructor);
    }
}
