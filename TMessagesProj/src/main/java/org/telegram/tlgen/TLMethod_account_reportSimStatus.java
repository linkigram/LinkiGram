// Telegram Android 13.5.0, layer 239. Uses the existing TLRPC types for plugin compatibility.

package org.telegram.tlgen;

import org.telegram.tgnet.InputSerializedData;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.OutputSerializedData;
import org.telegram.tgnet.TLMethod;

public final class TLMethod_account_reportSimStatus extends TLMethod<TLRPC.Updates> {
    public static final int constructor = 0x22875ffe;

    public TLGen_InputSimStatus status;

    @Override
    public String getName() {
        return "account.reportSimStatus";
    }

    @Override
    public TLRPC.Updates deserializeResponseT(InputSerializedData stream, int constructor, boolean exception) {
        return TLRPC.Updates.TLdeserialize(stream, constructor, exception);
    }

    @Override
    public void serializeToStream(OutputSerializedData stream) {
        stream.writeInt32(constructor);
        status.serializeToStream(stream);
    }
}
