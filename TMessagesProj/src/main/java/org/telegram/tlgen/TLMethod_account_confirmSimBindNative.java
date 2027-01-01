// Telegram Android 13.5.0, layer 239. Uses the existing TLRPC types for plugin compatibility.

package org.telegram.tlgen;

import org.telegram.tgnet.InputSerializedData;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.OutputSerializedData;
import org.telegram.tgnet.TLMethod;

public final class TLMethod_account_confirmSimBindNative extends TLMethod<TLRPC.Updates> {
    public static final int constructor = 0x7ae5536d;

    public String nonce;
    public TLGen_InputSimStatus status;

    @Override
    public String getName() {
        return "account.confirmSimBindNative";
    }

    @Override
    public TLRPC.Updates deserializeResponseT(InputSerializedData stream, int constructor, boolean exception) {
        return TLRPC.Updates.TLdeserialize(stream, constructor, exception);
    }

    @Override
    public void serializeToStream(OutputSerializedData stream) {
        stream.writeInt32(constructor);
        stream.writeString(nonce);
        status.serializeToStream(stream);
    }
}
