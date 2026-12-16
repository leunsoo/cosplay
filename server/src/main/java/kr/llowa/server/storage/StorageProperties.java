package kr.llowa.server.storage;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param publicBaseUrl 업로드/조회 URL을 만들 때 쓰는 서버의 외부 주소
 * @param localDir      로컬 저장소 경로
 * @param signingSecret 업로드 URL 서명 키
 * @param uploadUrlTtl  업로드 URL 유효 시간
 */
@ConfigurationProperties("llowa.storage")
public record StorageProperties(String publicBaseUrl, String localDir, String signingSecret, Duration uploadUrlTtl) {
}
