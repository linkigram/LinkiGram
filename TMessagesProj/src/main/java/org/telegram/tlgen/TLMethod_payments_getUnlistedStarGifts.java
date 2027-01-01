// Telegram Android 13.5.0, layer 239. Uses the existing TLRPC types for plugin compatibility.

package org.telegram.tlgen;

import org.telegram.tgnet.InputSerializedData;
import org.telegram.tgnet.tl.TL_stars;
import org.telegram.tgnet.OutputSerializedData;
import org.telegram.tgnet.TLMethod;
import org.telegram.tgnet.Vector;

import java.util.ArrayList;

public final class TLMethod_payments_getUnlistedStarGifts extends TLMethod<TLGen_payments_UnlistedStarGifts> {
    public static final int constructor = 0xfb9efc85;

    private int flags;
    public boolean offerable;
    public ArrayList<Long> gift_ids = new ArrayList<>();
    public ArrayList<TL_stars.StarGiftAttributeId> attributes = new ArrayList<>();
    public int gift_num;
    public String offset;
    public int limit;

    @Override
    public String getName() {
        return "payments.getUnlistedStarGifts";
    }

    @Override
    public TLGen_payments_UnlistedStarGifts deserializeResponseT(InputSerializedData stream, int constructor, boolean exception) {
        return TLGen_payments_UnlistedStarGifts.TLdeserialize(stream, constructor, exception);
    }

    @Override
    public void serializeToStream(OutputSerializedData stream) {
        stream.writeInt32(constructor);
        flags = setFlag(flags, FLAG_0, offerable);
        flags = setFlag(flags, FLAG_1, attributes != null && !attributes.isEmpty());
        flags = setFlag(flags, FLAG_2, gift_num != 0);
        stream.writeInt32(flags);
        Vector.serializeLong(stream, gift_ids);
        if (hasFlag(flags, FLAG_1)) {
            Vector.serialize(stream, attributes);
        }
        if (hasFlag(flags, FLAG_2)) {
            stream.writeInt32(gift_num);
        }
        stream.writeString(offset);
        stream.writeInt32(limit);
    }
}
