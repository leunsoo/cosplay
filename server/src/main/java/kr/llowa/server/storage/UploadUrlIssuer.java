package kr.llowa.server.storage;

/**
 * 클라이언트가 파일을 직접 PUT 업로드할 URL을 발급한다(프론트 src/shared/lib/s3.ts 흐름).
 * 지금은 서버 로컬 디스크 구현(LocalUploadUrlIssuer)만 있고, 배포 단계에서 S3 presigned URL 구현으로 바꿔 끼운다.
 */
public interface UploadUrlIssuer {

    UploadUrl issue(String directory, String originalFilename);

    record UploadUrl(String uploadUrl, String imageUrl) {
    }
}
