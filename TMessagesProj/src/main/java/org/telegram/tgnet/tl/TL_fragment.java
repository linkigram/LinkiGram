package org.telegram.tgnet.tl;

import org.telegram.tgnet.TLRPC;

import java.util.ArrayList;

import org.telegram.tgnet.Vector;

import org.telegram.tgnet.InputSerializedData;
import org.telegram.tgnet.OutputSerializedData;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLParseException;

public class TL_fragment {

    public static class InputCollectible extends TLObject {
        public static InputCollectible TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            InputCollectible result = null;
            switch (constructor) {
                case TL_inputCollectibleUsername.constructor:
                    result = new TL_inputCollectibleUsername();
                    break;
                case TL_inputCollectiblePhone.constructor:
                    result = new TL_inputCollectiblePhone();
                    break;
            }
            return TLdeserialize(InputCollectible.class, result, stream, constructor, exception);
        }
    }

    public static class TL_inputCollectibleUsername extends InputCollectible {
        public static final int constructor = 0xe39460a9;

        public String username;

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeString(username);
        }

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            username = stream.readString(exception);
        }
    }

    public static class TL_inputCollectiblePhone extends InputCollectible {
        public static final int constructor = 0xa2e214a4;

        public String phone;

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeString(phone);
        }

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            phone = stream.readString(exception);
        }
    }

    public static class TL_collectibleInfo extends TLObject {
        public static final int constructor = 0x6269af9f;

        private int flags;
        public boolean bot_allowed;
        public boolean is_assigned_to_my_wallet;
        public TLRPC.TL_shareThemeBackdropOption backdrop;
        public TLRPC.Peer assigned_to;
        public String owner_address;
        public int purchase_date;
        public String currency;
        public long amount;
        public String crypto_currency;
        public long crypto_amount;
        public String url;
        public ArrayList<TLRPC.Chat> chats = new ArrayList<>();
        public ArrayList<TLRPC.User> users = new ArrayList<>();

        public static TL_collectibleInfo TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            if (constructor == 0x6ebdff91) {
                TL_collectibleInfo legacy = new TL_collectibleInfo();
                legacy.purchase_date = stream.readInt32(exception);
                legacy.currency = stream.readString(exception);
                legacy.amount = stream.readInt64(exception);
                legacy.crypto_currency = stream.readString(exception);
                legacy.crypto_amount = stream.readInt64(exception);
                legacy.url = stream.readString(exception);
                return legacy;
            }
            final TL_collectibleInfo result = TL_collectibleInfo.constructor != constructor ? null : new TL_collectibleInfo();
            return TLdeserialize("fragment.collectibleInfo", result, stream, constructor, exception);
        }

        @Override
        public String getName() {
            return "fragment.collectibleInfo";
        }

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            bot_allowed = hasFlag(flags, FLAG_0);
            is_assigned_to_my_wallet = hasFlag(flags, FLAG_4);
            if (hasFlag(flags, FLAG_1)) {
                backdrop = TLRPC.TL_shareThemeBackdropOption.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_2)) {
                assigned_to = TLRPC.Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if (hasFlag(flags, FLAG_3)) {
                owner_address = stream.readString(exception);
            }
            purchase_date = stream.readInt32(exception);
            currency = stream.readString(exception);
            amount = stream.readInt64(exception);
            crypto_currency = stream.readString(exception);
            crypto_amount = stream.readInt64(exception);
            url = stream.readString(exception);
            chats = Vector.deserialize(stream, TLRPC.Chat::TLdeserialize, exception);
            users = Vector.deserialize(stream, TLRPC.User::TLdeserialize, exception);
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = setFlag(flags, FLAG_0, bot_allowed);
            flags = setFlag(flags, FLAG_4, is_assigned_to_my_wallet);
            flags = setFlag(flags, FLAG_1, backdrop != null);
            flags = setFlag(flags, FLAG_2, assigned_to != null);
            flags = setFlag(flags, FLAG_3, owner_address != null);
            stream.writeInt32(flags);
            if (hasFlag(flags, FLAG_1)) {
                backdrop.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_2)) {
                assigned_to.serializeToStream(stream);
            }
            if (hasFlag(flags, FLAG_3)) {
                stream.writeString(owner_address);
            }
            stream.writeInt32(purchase_date);
            stream.writeString(currency);
            stream.writeInt64(amount);
            stream.writeString(crypto_currency);
            stream.writeInt64(crypto_amount);
            stream.writeString(url);
            Vector.serialize(stream, chats);
            Vector.serialize(stream, users);
        }
    }

    public static class TL_getCollectibleInfo extends TLObject {
        public static final int constructor = 0xbe1e85ba;

        public InputCollectible collectible;

        @Override
        public TLObject deserializeResponse(InputSerializedData stream, int constructor, boolean exception) {
            return TL_collectibleInfo.TLdeserialize(stream, constructor, exception);
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            collectible.serializeToStream(stream);
        }
    }

}
