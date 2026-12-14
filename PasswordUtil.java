import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.HexFormat;

/**
 * Хеширование паролей: SHA-256 с индивидуальной солью.
 * Формат хранения: sha256$<соль>$<хеш>.
 * Старые записи в открытом виде поддерживаются при входе и автоматически
 * переводятся в хеш (см. ShopService.login).
 */
public final class PasswordUtil {
    private static final String PREFIX = "sha256$";
    private static final SecureRandom RANDOM = new SecureRandom();

    private PasswordUtil() {}

    public static String hash(String rawPassword) {
        byte[] salt = new byte[16];
        RANDOM.nextBytes(salt);
        return PREFIX + HexFormat.of().formatHex(salt) + "$" + digest(salt, rawPassword);
    }

    public static boolean verify(String rawPassword, String stored) {
        if (rawPassword == null || stored == null || stored.isEmpty()) return false;
        if (!stored.startsWith(PREFIX)) {
            // Совместимость со старым файлом users.txt (пароль открытым текстом).
            return stored.equals(rawPassword);
        }
        String[] parts = stored.split("\\$");
        if (parts.length != 3) return false;
        try {
            byte[] salt = HexFormat.of().parseHex(parts[1]);
            String computed = digest(salt, rawPassword);
            return MessageDigest.isEqual(
                computed.getBytes(StandardCharsets.US_ASCII),
                parts[2].getBytes(StandardCharsets.US_ASCII));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    public static boolean needsRehash(String stored) {
        return stored == null || !stored.startsWith(PREFIX);
    }

    private static String digest(byte[] salt, String rawPassword) {
        try {
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            sha.update(salt);
            sha.update(rawPassword.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(sha.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 недоступен", e);
        }
    }
}
