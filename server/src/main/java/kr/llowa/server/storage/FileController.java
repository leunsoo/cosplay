package kr.llowa.server.storage;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import kr.llowa.server.common.ApiResponse;
import kr.llowa.server.common.BusinessException;
import kr.llowa.server.common.ErrorCode;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** LocalUploadUrlIssuer가 발급한 URL로 들어오는 업로드(PUT)와 조회(GET). 최대 크기는 spring.servlet 설정이 아닌 아래 상수로 제한한다. */
@RestController
@RequestMapping("/api/v1/files")
public class FileController {

    static final long MAX_BYTES = 10L * 1024 * 1024;

    private final LocalUploadUrlIssuer issuer;
    private final Path root;

    public FileController(LocalUploadUrlIssuer issuer, StorageProperties props) {
        this.issuer = issuer;
        this.root = Path.of(props.localDir()).toAbsolutePath().normalize();
    }

    @PutMapping("/{directory}/{name}")
    public ApiResponse<Void> upload(@PathVariable String directory, @PathVariable String name,
            @RequestParam long expires, @RequestParam(required = false) String signature,
            InputStream body) throws IOException {
        if (!issuer.verify(directory, name, expires, signature)) {
            throw new BusinessException(ErrorCode.INVALID_UPLOAD_URL);
        }
        Path target = root.resolve(directory).resolve(name);
        Files.createDirectories(target.getParent());
        Path tmp = Files.createTempFile(target.getParent(), "upload-", ".tmp");
        try (InputStream limited = body) {
            long copied = 0;
            byte[] buf = new byte[8192];
            try (var out = Files.newOutputStream(tmp)) {
                int n;
                while ((n = limited.read(buf)) != -1) {
                    copied += n;
                    if (copied > MAX_BYTES) {
                        throw new BusinessException(ErrorCode.INVALID_REQUEST);
                    }
                    out.write(buf, 0, n);
                }
            }
            // form-urlencoded 등으로 보내면 서블릿이 본문을 먼저 소비해 0바이트가 된다. 빈 파일은 저장하지 않는다
            if (copied == 0) {
                throw new BusinessException(ErrorCode.INVALID_REQUEST);
            }
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(tmp);
        }
        return ApiResponse.success(null);
    }

    @GetMapping("/{directory}/{name}")
    public ResponseEntity<Resource> download(@PathVariable String directory, @PathVariable String name) {
        if (!LocalUploadUrlIssuer.isSafe(directory, name)) {
            throw new BusinessException(ErrorCode.FILE_NOT_FOUND);
        }
        Path file = root.resolve(directory).resolve(name);
        if (!Files.isRegularFile(file)) {
            throw new BusinessException(ErrorCode.FILE_NOT_FOUND);
        }
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("image/webp"))
                .cacheControl(CacheControl.maxAge(java.time.Duration.ofDays(365)).cachePublic())
                .body(new FileSystemResource(file));
    }
}
