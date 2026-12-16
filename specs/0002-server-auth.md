# 0002 · 백엔드 2단계: 회원·인증

- 상태: Approved
- 작성일: 2026-12-16
- 관련 이슈/요청: LLOWA를 풀스택으로 확장 (server/ Spring Boot), 1단계 PR #6 이후 단계

## 배경 / 목적

프론트는 이미 OAuth 로그인 → `/auth/callback` → 쿠키 기반 `/api/v1/auth/reissue` → (temp면) 회원가입 흐름을 구현해 두었다.
서버가 이 흐름을 프론트 코드 수정 없이 그대로 지원하도록 회원·인증 API를 만든다.

## 요구사항 (Functional Requirements)

- 구글(`/oauth2/authorization/google-user`)·카카오(`/oauth2/authorization/kakao-user`) OAuth 로그인. 성공 시 리프레시 토큰 HttpOnly 쿠키 발급 후 `{FRONTEND_BASE_URL}/auth/callback`으로 리다이렉트
- 처음 로그인한 소셜 계정은 `ROLE_TEMP` 회원으로 생성, `POST /api/v1/auth/register` 후 `ROLE_MEMBER`
- 액세스 토큰 JWT 클레임: `uuid`, `role`(`ROLE_` 접두사), `iat`, `exp` (프론트 `src/shared/auth/jwt.ts`)
- `POST /api/v1/auth/reissue`: 쿠키로 새 액세스 토큰 `{accessToken}` 발급, 리프레시 토큰 회전
- `DELETE /api/v1/auth/logout`, `POST /api/v1/auth/unregister {uuid}`
- `GET /api/v1/user/{uuid}`(본인 전체/타인 공개 필드), `PATCH /api/v1/user`(본인만)
- `POST /api/v1/user/profile-image-upload-url {filename}` → `{uploadUrl, imageUrl}`; uploadUrl로 PUT 업로드 가능(TEMP도 사용)
- 인증 실패 401 / 권한 없음 403을 공통 `ApiResponse` 에러 봉투로 응답

## Acceptance Criteria

- [x] `cd server && ./gradlew test` 전부 통과
- [x] `./server/scripts/verify.sh`(실제 MySQL + 프론트 Zod 스키마 계약 테스트) 통과, 인증 계약 테스트 포함
- [x] JWT 클레임과 role 값이 프론트 `jwt.ts`/`auth-store.ts`의 해석과 일치(계약 테스트에서 프론트 함수로 디코드)
- [x] 리프레시 토큰은 HttpOnly 쿠키, DB에는 해시만 저장, 재발급 시 이전 토큰 거절
- [x] TEMP는 회원 전용 API 403, 토큰 없음/위조 401
- [x] 다른 회원의 프로필 수정·탈퇴 403
- [x] 업로드 URL은 서명·만료 검증, 경로 조작 불가
- [x] OAuth 키가 없어도 서버·테스트가 기동되며, dev-login은 기본 비활성(local/test에서만 활성)
- [x] 프론트 `src/` 코드는 수정하지 않음, 기존 단위 테스트(`npm run test:run`)에 영향 없음

## 기술적 접근 방식

Spring Security(stateless) + 커스텀 JWT 필터(jjwt), oauth2-client(제공자 등록은 키가 있을 때만), Flyway V2 마이그레이션, 로컬 디스크 업로드(HMAC 서명 URL). 상세는 `server/README.md` 설계 메모.

## Out of Scope

- X(트위터) 로그인, S3 업로드(배포 단계), 리프레시 토큰 재사용 탐지

## 리스크

- 프론트와 API 도메인이 다르면 쿠키에 SameSite=None; Secure 필요 → 운영 기본값으로 설정

---

## 실행 로그

- 2026-12-16 마스터 AI: 구현 및 `verify.sh` 통과(서버 테스트 44개, 계약 테스트 11개) → qa-reviewer 검증 요청

## QA 판정

- 2026-12-16 qa-reviewer: **APPROVE** (AC 9/9 PASS). verify.sh EXIT=0, 서버 테스트 44개·계약 테스트 11개 통과, `src/` 변경 없음, 기존 단위 테스트 17/17.
- 후속 반영: 업로드 PUT에 쿼리 파라미터가 없을 때 500 → 400 (`MissingServletRequestParameterException` 처리, 테스트 추가)
- 후속 과제로 남김: 탈퇴 직후 액세스 토큰 TTL(30분) 동안 인증 통과(회원 API는 404로 차단), 업로드 횟수·용량 제한(S3 전환 시), 운영에서 `STORAGE_SIGNING_SECRET` 별도 지정
