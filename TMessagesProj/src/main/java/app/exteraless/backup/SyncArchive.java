package app.exteraless.backup;

import com.google.gson.*;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import java.util.zip.*;
import javax.crypto.*;
import javax.crypto.spec.*;

final class SyncArchive {
    static final List<String> GROUPS = Arrays.asList("preferences", "appearance", "motion", "player", "ghost");
    static final int LIMIT = 512 * 1024;
    private static final Gson JSON = new GsonBuilder().setStrictness(Strictness.STRICT).create();
    private static final String SEALED = "aes-gcm-v1.bin";
    record Backup(JsonObject manifest, Map<String, JsonObject> data) {}

    static boolean conflict(int remote, int accepted, String device, String origin) {
        return remote > accepted && !device.equals(origin);
    }

    static String hash(byte[] bytes) throws GeneralSecurityException {
        StringBuilder result = new StringBuilder();
        for (byte b : MessageDigest.getInstance("SHA-256").digest(bytes))
            result.append(Integer.toHexString((b & 255) + 256).substring(1));
        return result.toString();
    }

    static byte[] encode(Object value) {
        return JSON.toJson(value).getBytes(StandardCharsets.UTF_8);
    }

    static byte[] create(Map<String, JsonObject> data, String app, String device, String owner,
                         long created, char[] password) throws Exception {
        check(!data.isEmpty() && GROUPS.containsAll(data.keySet()));
        JsonObject manifest = new JsonObject(), checks = new JsonObject();
        manifest.addProperty("format", 2);
        manifest.addProperty("app", app);
        manifest.addProperty("created", created);
        manifest.addProperty("id", UUID.randomUUID().toString());
        manifest.addProperty("device", device);
        manifest.addProperty("owner", owner);
        manifest.add("categories", JSON.toJsonTree(data.keySet()));
        manifest.add("sha256", checks);
        Map<String, byte[]> files = new LinkedHashMap<>();
        for (String group : data.keySet()) {
            String name = group + ".json";
            byte[] content = encode(data.get(group));
            checks.addProperty(name, hash(content));
            files.put(name, content);
        }
        files.put("manifest.json", encode(manifest));
        byte[] zip = zip(files);
        if (password == null) return zip;
        check(password.length >= 8);
        byte[] header = new byte[28];
        new SecureRandom().nextBytes(header);
        byte[] sealed = cipher(Cipher.ENCRYPT_MODE, password, header).doFinal(zip);
        return zip(Collections.singletonMap(SEALED, ByteBuffer.allocate(28 + sealed.length)
                .put(header).put(sealed).array()));
    }

    private static Cipher cipher(int mode, char[] password, byte[] header) throws GeneralSecurityException {
        PBEKeySpec spec = new PBEKeySpec(password, Arrays.copyOf(header, 16), 600000, 256);
        try {
            byte[] key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
            try {
                Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
                c.init(mode, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, header, 16, 12));
                c.updateAAD(SEALED.getBytes(StandardCharsets.UTF_8));
                return c;
            } finally { Arrays.fill(key, (byte) 0); }
        } finally { spec.clearPassword(); }
    }

    static Backup open(byte[] bytes, String owner, char[] password) throws Exception {
        Map<String, byte[]> files = unzip(bytes);
        if (files.containsKey(SEALED)) {
            byte[] sealed = files.get(SEALED);
            check(files.size() == 1 && sealed.length >= 44 && password != null);
            files = unzip(cipher(Cipher.DECRYPT_MODE, password, sealed).doFinal(sealed, 28, sealed.length - 28));
        } else check(password == null);
        JsonObject m = parse(files.remove("manifest.json"));
        String version = String.valueOf(m.get("format"));
        check(version.equals("1") || version.equals("2"));
        check(owner.equals(m.get("owner").getAsString()));
        UUID.fromString(m.get("device").getAsString());
        UUID.fromString(m.get("id").getAsString());
        check(m.get("app").getAsJsonPrimitive().isString() && m.get("app").getAsString().length() <= 80);
        check(m.get("created").toString().matches("[1-9][0-9]{12}"));
        JsonObject checks = m.getAsJsonObject("sha256");
        Map<String, JsonObject> result = new LinkedHashMap<>();
        for (JsonElement entry : m.getAsJsonArray("categories")) {
            String group = entry.getAsString();
            String file = group + ".json";
            byte[] content = files.remove(file);
            check(content != null && GROUPS.contains(group) && hash(content).equals(checks.get(file).getAsString()));
            JsonObject section = parse(content);
            // v1 stored the per-account switches directly inside ghost.json.
            if (version.equals("1") && group.equals("ghost")) {
                JsonObject migrated = new JsonObject();
                migrated.add("account", section);
                section = migrated;
            }
            result.put(group, section);
        }
        check(!result.isEmpty() && files.isEmpty() && checks.size() == result.size());
        return new Backup(m, result);
    }

    private static JsonObject parse(byte[] value) throws IOException {
        check(value != null);
        String json = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(value)).toString();
        JsonObject result = JSON.fromJson(json, JsonObject.class);
        check(result != null);
        return result;
    }

    static void check(boolean valid) throws IOException {
        if (!valid) throw new IOException("Invalid LinkiSync backup");
    }

    private static byte[] zip(Map<String, byte[]> files) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream out = new ZipOutputStream(bytes)) {
            for (var entry : files.entrySet()) {
                out.putNextEntry(new ZipEntry(entry.getKey()));
                out.write(entry.getValue());
                out.closeEntry();
            }
        }
        check(bytes.size() <= LIMIT);
        return bytes.toByteArray();
    }

    private static Map<String, byte[]> unzip(byte[] bytes) throws IOException {
        int end = bytes.length - 22;
        check(end > 0 && bytes.length <= LIMIT);
        ByteBuffer directory = ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        check(directory.getInt(end) == 0x06054b50 && directory.getShort(end + 20) == 0);
        int offset = directory.getInt(end + 16);
        check(offset > 0 && offset < end && directory.getInt(end + 12) == end - offset);
        Map<String, byte[]> files = new LinkedHashMap<>();
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(bytes, 0, offset))) {
            byte[] buffer = new byte[4096];
            int total = 0;
            for (ZipEntry entry; (entry = in.getNextEntry()) != null;) {
                String name = entry.getName();
                check(!files.containsKey(name) && (name.equals(SEALED) || name.equals("manifest.json")
                        || GROUPS.stream().anyMatch(g -> name.equals(g + ".json"))));
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                for (int n; (n = in.read(buffer)) != -1;) {
                    total += n;
                    check(total <= LIMIT);
                    out.write(buffer, 0, n);
                }
                check(offset + 46 <= end && directory.getInt(offset) == 0x02014b50);
                int length = Short.toUnsignedInt(directory.getShort(offset + 28));
                check(offset + 46 + length <= end && name.equals(new String(bytes, offset + 46, length, StandardCharsets.UTF_8)));
                check(directory.getInt(offset + 16) == (int) entry.getCrc()
                        && directory.getInt(offset + 24) == out.size());
                offset += 46 + length + Short.toUnsignedInt(directory.getShort(offset + 30))
                        + Short.toUnsignedInt(directory.getShort(offset + 32));
                files.put(name, out.toByteArray());
            }
        }
        check(offset == end && files.size() == directory.getShort(end + 10));
        return files;
    }
}
