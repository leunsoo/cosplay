package kr.llowa.server.storage;

import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

/** HMAC으로 서명한 만료 시간 포함 URL을 발급한다. 실제 저장은 FileController가 한다. */
@Component
public class LocalUploadUrlIssuer implements UploadUrlIssuer {

    static final Set<String> DIRECTORIES = Set.of("profile", "product", "meetup", "chat");
    private static final Pattern SAFE_NAME = Pattern.compile("[a-f0-9-]{36}\\.[a-z0-9]{1,5}");

    private final StorageProperties props;
    private final Clock clock;

    public LocalUploadUrlIssuer(StorageProperties props, Clock clock) {
        this.props = props;
        this.clock = clock;
    }

    @Override
    public UploadUrl issue(String directory, String originalFilename) {
        if (!DIRECTORIES.contains(directory)) {
            throw new IllegalArgumentException("unknown directory: " + directory);
        }
        // 프론트는 업로드 전에 webp로 변환하므로 확장자는 webp로 고정한다(원본 파일명은 저장하지 않음).
        String name = UUID.randomUUID() + ".webp";
        long expires = clock.instant().plus(props.uploadUrlTtl()).getEpochSecond();
        String path = "/api/v1/files/" + directory + "/" + name;
        String base = props.publicBaseUrl();
        return new UploadUrl(base + path + "?expires=" + expires + "&signature=" + sign(directory, name, expires),
                base + path);
    }

    boolean verify(String directory, String name, long expires, String signature) {
        if (!DIRECTORIES.contains(directory) || !SAFE_NAME.matcher(name.toLowerCase(Locale.ROOT)).matches()) {
            return false;
        }
        if (clock.instant().getEpochSecond() > expires || signature == null) {
            return false;
        }
        return MessageDigest.isEqual(sign(directory, name, expires).getBytes(StandardCharsets.UTF_8),
                signature.getBytes(StandardCharsets.UTF_8));
    }

    static boolean isSafe(String directory, String name) {
        return DIRECTORIES.contains(directory) && SAFE_NAME.matcher(name).matches();
    }

    private String sign(String directory, String name, long expires) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(props.signingSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] digest = mac.doFinal((directory + "/" + name + ":" + expires).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException(e);
        }
    }
}
