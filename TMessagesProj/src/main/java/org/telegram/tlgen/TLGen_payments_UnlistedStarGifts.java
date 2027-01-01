// Telegram Android 13.5.0, layer 239. Uses the existing TLRPC types for plugin compatibility.

package org.telegram.tlgen;

import org.telegram.tgnet.InputSerializedData;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.OutputSerializedData;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.Vector;
import org.telegram.tgnet.tl.TL_stars;

import java.util.ArrayList;

public final class TLGen_payments_UnlistedStarGifts extends TLObject {
    public static final int constructor = 0xff089caa;

    private int flags;
    public int count;
    public ArrayList<TL_stars.StarGift> gifts = new ArrayList<>();
    public String next_offset;
    public ArrayList<TLRPC.Chat> chats = new ArrayList<>();
    public ArrayList<TLRPC.User> users = new ArrayList<>();

    public static TLGen_payments_UnlistedStarGifts TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
        final TLGen_payments_UnlistedStarGifts result = TLGen_payments_UnlistedStarGifts.constructor != constructor ? null : new TLGen_payments_UnlistedStarGifts();
        return TLdeserialize("payments.unlistedStarGifts", result, stream, constructor, exception);
    }

    @Override
    public String getName() {
        return "payments.unlistedStarGifts";
    }

    @Override
    public void readParams(InputSerializedData stream, boolean exception) {
        flags = stream.readInt32(exception);
        count = stream.readInt32(exception);
        gifts = Vector.deserialize(stream, TL_stars.StarGift::TLdeserialize, exception);
        if (hasFlag(flags, FLAG_0)) {
            next_offset = stream.readString(exception);
        }
        chats = Vector.deserialize(stream, TLRPC.Chat::TLdeserialize, exception);
        users = Vector.deserialize(stream, TLRPC.User::TLdeserialize, exception);
    }

    @Override
    public void serializeToStream(OutputSerializedData stream) {
        stream.writeInt32(constructor);
        flags = setFlag(flags, FLAG_0, next_offset != null);
        stream.writeInt32(flags);
        stream.writeInt32(count);
        Vector.serialize(stream, gifts);
        if (hasFlag(flags, FLAG_0)) {
            stream.writeString(next_offset);
        }
        Vector.serialize(stream, chats);
        Vector.serialize(stream, users);
    }
}
