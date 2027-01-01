// Telegram Android 13.5.0, layer 239. Uses the existing TLRPC types for plugin compatibility.

package org.telegram.tlgen;

import org.telegram.tgnet.InputSerializedData;
import org.telegram.tgnet.OutputSerializedData;

public final class TLGen_fragment_AssignUsernameResult_assignUsernameResultWallet extends TLGen_fragment_AssignUsernameResult {
    public static final int constructor = 0xf70de2b1;

    public String nft_address;
    public byte[] payload;
    public long amount;

    @Override
    public String getName() {
        return "fragment.assignUsernameResultWallet";
    }

    @Override
    public void readParams(InputSerializedData stream, boolean exception) {
        nft_address = stream.readString(exception);
        payload = stream.readByteArray(exception);
        amount = stream.readInt64(exception);
    }

    @Override
    public void serializeToStream(OutputSerializedData stream) {
        stream.writeInt32(constructor);
        stream.writeString(nft_address);
        stream.writeByteArray(payload);
        stream.writeInt64(amount);
    }
}
