# 0008 · 서버 보완: 헬스체크·MySQL 테스트·시간대·목록 상한

- 상태: Approved
- 작성일: 2026-12-16
- 관련 이슈/요청: 독립 코드 리뷰(PR #6~#11) 권고 A1·A2·A3·A5·A7·A9·A11·A12, AWS 배포 준비

## 배경 / 목적

독립 리뷰에서 구조는 정석이라는 평가를 받았지만, 다음이 지적됐다.
- 테스트가 H2(MySQL 모드)라 `INSERT IGNORE`, `ON DUPLICATE KEY UPDATE`, `FOR UPDATE` 같은 MySQL 전용 동작을 검증하지 못한다(A1).
- `createdAt`/`updatedAt`만 JVM 기본 시간대를 따르고, 나머지 시각은 서울 `Clock` 빈을 쓴다(A2).
- 일부 목록 API(모임, Q&A, 찜 목록)에 상한이 없다(A3).
- 테스트 `application.yml`이 main 설정 전체를 가린다(A5).
- 만료된 리프레시 토큰 행이 정리되지 않는다(A7).
- reissue에서 모든 RuntimeException에 쿠키를 지운다(A9).
- 배포 헬스체크용 엔드포인트가 없다(A12).

## 요구사항

1. **A12 헬스체크**: `spring-boot-starter-actuator` 추가. `health`만 웹에 노출(`management.endpoints.web.exposure.include=health`, details 숨김). `/actuator/health`는 인증 없이 GET 허용(SecurityConfig). `docker-compose.prod.yml`의 server에 healthcheck 추가(이미지에 curl이 없으면 `wget` 또는 JRE 기반 방법 중 이미지에 실제로 있는 도구 사용; 없으면 Dockerfile에 최소 설치). caddy는 server healthy 후 시작(`depends_on: condition: service_healthy`).
2. **A2 감사 시각**: `@EnableJpaAuditing(dateTimeProviderRef = "auditingDateTimeProvider")` + 기존 `Clock` 빈을 쓰는 `DateTimeProvider` 빈. 테스트의 고정 Clock이 createdAt에 반영되는 테스트 1개.
3. **A1 MySQL 테스트**: H2를 제거하고 Testcontainers MySQL 8.4(`org.testcontainers:mysql`, `org.testcontainers:junit-jupiter`, `spring-boot-testcontainers`)와 `@ServiceConnection`으로 통합 테스트. 모든 테스트가 컨테이너 하나를 재사용하도록 공통 설정(예: `@TestConfiguration` + `@ImportTestcontainers` 또는 싱글턴 컨테이너)을 둔다. H2 전용 우회 코드가 있으면 정리.
4. **A5 테스트 프로필**: `src/test/resources/application.yml` → `application-test.yml`(차이만), 테스트는 `test` 프로필 활성(`@ActiveProfiles` 또는 `spring.profiles.active` 를 공통 베이스로). main `application.yml` 설정(batch fetch size 등)이 테스트에도 적용됨을 확인.
5. **A3 목록 상한**: 페이징이 없는 목록 API에 서버 상한(최신순 최대 100건, 상수로 정의)을 둔다. 프론트 계약(응답 형태)은 바꾸지 않는다. README "남은 과제"에 "목록 상한 100, 페이징은 프론트 계약 변경 시 도입" 명시.
6. **A7 토큰 정리**: `@EnableScheduling` + 하루 1회 만료 리프레시 토큰 삭제(`DELETE ... WHERE expires_at < now`). 스케줄 메서드는 테스트에서 직접 호출해 검증.
7. **A9 쿠키 삭제 조건**: reissue에서 `BusinessException`(리프레시 토큰 무효 계열)일 때만 쿠키 삭제. 그 외 예외는 전파.
8. **A11 문서화**: server README "남은 과제"에 "STOMP 세션은 CONNECT 시점 토큰 기준이며 장기 연결 재검증 없음(SEND는 매번 참여 여부 확인)"과 "1:1 문의는 프론트 명세상 공개 목록, 비공개 전환은 남은 과제" 추가.

## Acceptance Criteria

- [x] `cd server && ./gradlew test` 전부 통과, H2 의존성 없음(`grep -ri h2 server/build.gradle` 결과 없음)
- [x] `server/scripts/verify.sh` 계약 테스트 전부 통과
- [x] `GET /actuator/health` → 200 `{"status":"UP"}`(인증 없이), 다른 actuator 경로는 노출 안 됨(404 또는 401)
- [x] 고정 Clock 기준 createdAt 검증 테스트 통과
- [x] 목록 상한 테스트(101건 이상일 때 100건 반환) 최소 1개
- [x] 만료 토큰 정리 테스트, reissue 쿠키 조건 테스트
- [x] CI 워크플로(`.github/workflows/server-ci.yml`)가 Testcontainers로 동작(러너에 Docker 있음), `docker compose -f server/docker-compose.prod.yml config -q` 통과

## 기술적 접근 방식

- Spring Boot 3.5 공식 Testcontainers 지원(`@ServiceConnection`) 사용.
- 기존 동시성 테스트는 MySQL에서 그대로 통과해야 한다. 실패하면 테스트를 약화하지 말고 원인을 고친다.

## Out of Scope

- QueryDSL, Redis, 페이징 API 계약 변경, Q&A 비공개 전환, ProblemDetail 전환.

## 리스크

- Testcontainers 이미지 다운로드로 CI 시간 증가(수십 초).

---

## 실행 로그

- 2026-12-16 마스터 AI: 리뷰 권고를 명세로 작성, developer에게 위임.
- 2026-12-16 developer: 구현 완료. 근거:
  - `cd server && ./gradlew test --no-daemon` 통과: 15개 클래스 103건, 실패 0 / 오류 0 (Testcontainers MySQL 8.4 컨테이너 1개 공유, 기존 동시성 테스트 약화 없이 통과). `grep h2database server/build.gradle` 0건(`grep -i h2`는 `oauth2-client`에 걸리므로 의미 없음).
  - `server/scripts/verify.sh` 통과: 로컬 MySQL 8.0로 서버 기동 후 프론트 계약 테스트 6 files / 25 tests passed, "검증 완료".
  - 실제 서버(local 프로필, 포트 8089) curl: `/actuator/health` -> 200 `{"status":"UP"}`(인증 없음), `/actuator/info`·`/actuator/env`·`/actuator` -> 401.
  - 테스트: ServerHardeningTest(createdAt=고정 Clock 2026-12-16 12:00, 문의 101건 -> 100건 최신순, health UP·다른 경로 비노출, main 설정(batch fetch size 100) 적용), RefreshTokenLifecycleTest(만료 토큰만 삭제, 무효 토큰 시 쿠키 Max-Age=0, 일반 예외는 Set-Cookie 없이 전파).
  - `docker compose -f server/docker-compose.prod.yml config -q` 통과(CONFIG_OK). 런타임 이미지 eclipse-temurin:21-jre에 curl/wget 존재를 `docker run`으로 확인해 Dockerfile은 수정하지 않음. 이미지 빌드 단계는 샌드박스 PKIX 문제로 미검증. caddy는 server healthy 후 시작.
  - 목록 상한: 모임(진행/종료 각 100, 합쳐서 100), Q&A, 찜 3종(상품·행사·모임)에 `ListLimits.MAX_LIST_SIZE=100`. 모임 목록과 찜 목록 상한은 별도 테스트 없음(Q&A만 테스트).
  - CI는 러너 Docker로 Testcontainers 동작(워크플로는 주석만 추가, mysql 서비스는 verify.sh용으로 유지).

## QA 판정

- 2026-12-16 qa-reviewer: APPROVE. `./gradlew test --rerun` 103/103, verify.sh 25/25(MySQL 8.4), actuator health 200·기타 401. 참고 사항 1(정리 테스트가 JVM 시각 사용)은 Clock 빈 주입으로 반영.
