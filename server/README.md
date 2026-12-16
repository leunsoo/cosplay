# LLOWA Server

LLOWA 프론트엔드(Next.js)를 실제 데이터로 동작시키는 Spring Boot 백엔드입니다.
프론트가 이미 호출하는 `/api/v1/**` 엔드포인트와 Zod 스키마를 **API 계약서**로 삼아, 응답 모양을 그대로 맞추는 방식으로 개발합니다.

## 기술 스택
Java 21 · Spring Boot 3.5 · Spring Security · OAuth2 Client · JWT(jjwt) · Spring Data JPA · MySQL 8.4 · Flyway · JUnit 5 / MockMvc / Testcontainers(MySQL 8.4) · GitHub Actions

## 실행
```bash
docker compose up -d                       # MySQL (또는 로컬 MySQL + DB_URL/DB_USERNAME/DB_PASSWORD)
./gradlew bootRun --args='--spring.profiles.active=local'   # 데모 시드 데이터 포함
```

## 테스트와 검증
| 명령 | 확인하는 것 |
|---|---|
| `./gradlew test` | 단위·통합 테스트 (MockMvc + Testcontainers MySQL 8.4, Docker 필요. `INSERT IGNORE`·`FOR UPDATE` 같은 MySQL 전용 동작과 동시성 테스트를 실제 MySQL로 검증). 상태 계산 경계값, 정렬·필터, 에러 코드, 조회수 증가, 인증 흐름(가입·재발급 회전·로그아웃·탈퇴·권한), OAuth 성공 처리, 업로드 URL 서명·만료, 실제 포트로 띄운 STOMP 채팅 흐름·구독 권한 |
| `./scripts/verify.sh` | 위 테스트 → **실제 MySQL**에 Flyway 마이그레이션을 적용해 서버 기동 → 루트의 `npm run test:contract`로 실제 HTTP 응답을 **프론트의 Zod 스키마**(`src/shared/api/endpoints/**`)로 검증 |

계약 테스트(`contract/*.contract.test.ts`)는 브라우저처럼 쿠키를 주고받으며 "소셜 로그인 → temp 토큰 → 프로필 이미지 업로드 → 회원가입 → member 토큰 → 프로필 조회·수정 → 재발급 → 로그아웃" 전체 흐름을 실제 서버로 돌립니다. 실제 구글·카카오 왕복 대신 `local` 프로필에서만 열리는 `POST /api/v1/auth/dev-login`으로 "소셜 로그인 직후" 상태를 만듭니다.
이 테스트들은 프론트가 실제로 쓰는 스키마를 그대로 import하므로, 서버 응답 필드가 하나라도 어긋나면 실패합니다. CI(`server-ci`)는 MySQL 서비스 컨테이너로 `verify.sh` 전체를 실행합니다.
프론트는 `.env.local`에 `NEXT_PUBLIC_API_BASE_URL=http://localhost:8080`을 넣고 데모 모드를 끄면 이 서버를 사용합니다.

## 설계 메모
| 결정 | 이유 |
|---|---|
| 응답을 `ApiResponse{status, message, data, error}`로 통일 | 프론트 `response.ts`와 같은 모양. 프론트는 `data`만 Zod로 검증하고, 실패 시 `error.code`로 분기 |
| 행사 상태(예정/진행/종료)를 DB에 저장하지 않고 조회 시 계산 | 날짜가 지나면 상태가 자동으로 바뀌어 배치 작업이 필요 없음. 테스트는 `Clock`을 고정해 검증 |
| 공지 조회수는 `UPDATE ... SET view_count = view_count + 1` | "읽고 +1 후 저장"은 동시 요청에서 증가분이 유실됨(lost update) |
| 스키마는 Flyway 마이그레이션, JPA는 `ddl-auto: validate` | 운영 DB 스키마를 코드 리뷰 가능한 SQL로 관리하고, 엔티티와 어긋나면 기동 시 바로 실패 |
| 액세스 토큰은 응답 body, 리프레시 토큰은 HttpOnly 쿠키 | 프론트가 액세스 토큰을 메모리(Zustand)에만 두고 새로고침 시 쿠키로 `/auth/reissue`하는 구조에 맞춤. 쿠키는 JS에서 읽을 수 없어 XSS로 탈취되지 않음 |
| 리프레시 토큰은 DB에 SHA-256 해시만 저장하고 재발급마다 회전 | DB가 유출돼도 토큰 원문을 알 수 없고, 한 번 쓴 토큰은 다시 쓸 수 없음. 동시 재발급은 `DELETE` 영향 행 수로 한쪽만 성공 |
| 소셜 로그인 직후는 `ROLE_TEMP`, 회원가입 후 `ROLE_MEMBER` | 프론트 `/auth/callback`이 role로 회원가입 화면 이동을 결정. TEMP는 가입·프로필 이미지 업로드만 가능 |
| 탈퇴는 개인정보를 비우는 소프트 삭제 | 이후 단계의 게시글·채팅이 회원 행을 참조. 같은 소셜 계정으로 다시 들어오면 새 회원 |
| 업로드는 서명(HMAC)·만료가 들어간 PUT URL | 프론트 `uploadToS3`(PUT) 흐름을 그대로 쓰면서 로컬에서도 동작. 배포 단계에서 `UploadUrlIssuer`를 S3 presigned URL 구현으로 교체 |
| OAuth 키가 없는 제공자는 등록하지 않음 | 키 없이도 서버·테스트·CI가 뜨고, 키를 넣은 제공자만 켜짐 |
| 상품 설명 HTML은 저장 전에 jsoup 허용 목록으로 정리 | 프론트가 설명을 `dangerouslySetInnerHTML`로 렌더링하므로, `<script>`·`onerror`·`javascript:` 링크를 서버에서 제거해 저장형 XSS 차단 |
| 상품 권한은 `?uuid=` 쿼리가 아니라 JWT 회원으로 판단 | 프론트가 붙여 보내는 uuid 파라미터는 위조 가능. 소유자 확인은 토큰 주체로만 함 |
| 검색은 제목 `LIKE` + 와일드카드 이스케이프 | "100%" 검색이 전체 검색이 되지 않게 `%`, `_`를 일반 문자로 취급. 이스케이프 문자는 MySQL 문자열에서 재해석되는 `\` 대신 `!` |
| 상품 삭제는 `status = DELETED` | 이후 거래 채팅·찜이 상품을 참조하므로 행은 유지 |
| 모임 참가는 모임 행을 `SELECT ... FOR UPDATE`로 잠그고 인원 확인·증가 | "정원 확인 후 추가"를 동시에 하면 정원을 넘는다. 8명이 동시에 남은 2자리에 참가하는 테스트로 정확히 2명만 성공함을 검증 |
| 모임 일시는 UTC(`toISOString()`)로 받아 서울 시각으로 저장 | 프론트 등록 폼이 UTC로 보내고 응답은 시간대 없는 문자열로 읽으므로, 계약 테스트에서 실제 폼 매퍼로 "14:00 입력 → 14:00 표시" 왕복을 확인 |
| 채팅은 STOMP(SockJS) + 서버 메모리 SimpleBroker | 프론트가 이미 `@stomp/stompjs` + SockJS로 구현돼 있음. 서버 한 대 기준이며, 여러 대로 늘리면 외부 브로커(RabbitMQ 등) 릴레이로 교체 |
| STOMP 인증은 CONNECT 헤더의 JWT, 구독은 경로별 인가 | 1:1 방은 참여자만, 내 목록 토픽은 본인만, 그룹 채팅은 누구나 읽기. 토큰이 무효면 ERROR 프레임으로 즉시 거절 |
| 클라이언트 SEND는 `/app/**`만 허용 | SimpleBroker는 `/topic/**`로 온 SEND를 그대로 전파하므로, 막지 않으면 남의 이름으로 메시지를 위조할 수 있음 |
| `setPreserveReceiveOrder`/`setPreservePublishOrder` | 기본 스레드 풀은 "구독 → 전송" 순서나 메시지 순서가 섞일 수 있음. 이 설정에서는 인터셉터 예외가 클라이언트로 전달되지 않아 CONNECT 거절은 ERROR 프레임을 직접 보냄(계약 테스트가 발견) |
| 그룹 채팅 접속자 수는 서버 메모리에서 세션 단위로 집계 | 구독·해제·연결 종료 이벤트로 증감. 서버 한 대 기준 |
| 상품 찜은 상품 행을 `SELECT ... FOR UPDATE`로 먼저 잠그고, `INSERT IGNORE` 영향 행이 있을 때만 찜 수 `+1` | "있는지 보고 추가"는 동시 클릭에서 중복·이중 증가가 생김. 또 잠금 없이 INSERT(FK 검사로 상품 행 공유 잠금) 후 UPDATE(배타 잠금)를 하면 여러 회원이 동시에 찜할 때 MySQL 데드락이 남(QA가 재현, H2 테스트로는 안 잡힘). 잠금 순서를 통일하고 MySQL 계약 테스트로 12명 동시 찜·취소를 검증 |
| 최근 본 상품·검색어는 `INSERT ... ON DUPLICATE KEY UPDATE`로 시각만 갱신, 한도(20·10) 초과분 삭제 | 같은 상품을 다시 보면 목록 맨 앞으로 오고 행이 늘지 않음 |
| 검색어 기록은 검색 API에서 이벤트로 분리, 별도 트랜잭션 + 실패 무시 | 기록 실패(예: 방금 탈퇴한 토큰)가 검색 결과를 막지 않게 함 |
| 탈퇴 시 `UserWithdrawnEvent`로 찜·기록 정리 | 회원 패키지가 찜·기록 패키지를 몰라도 되고, 같은 트랜잭션에서 함께 커밋/롤백 |
| `open-in-view: false` | 트랜잭션 밖 지연 로딩을 막아 쿼리가 서비스 계층에서만 일어나게 함 |

## 진행 상황
- [x] 1단계: 공개 콘텐츠 — 행사 목록·상세, 배너, 공지 (`/api/v1/events`, `/banners`, `/notices`)
- [x] 2단계: 회원·인증 — 구글·카카오 OAuth, JWT + 리프레시 쿠키 재발급, 회원가입·로그아웃·탈퇴, 프로필 조회·수정, 프로필 이미지 업로드 URL (`/api/v1/auth/**`, `/api/v1/user/**`, `/api/v1/files/**`)
- [x] 3단계: 마켓 — 상품 등록·수정·상태 변경·삭제, 목록·검색, 상세(조회수), 판매자 상점, 이미지 업로드 URL (`/api/v1/products/**`, `/api/v1/sellers/**`)
- [x] 4단계: 모임 — 등록·수정·삭제, 목록(진행/종료)·상세·멤버, 참가·탈퇴(정원·종료·중복 검사), 썸네일 업로드 URL (`/api/v1/meetups/**`)
- [x] 5단계: 채팅 — STOMP 1:1 거래 채팅(방 생성·목록·내역·읽음·나가기, 이미지 업로드 URL)·행사/모임 그룹 채팅(접속자 수) (`/api/v1/chat/**`, `/ws/chat`)
- [x] 6단계: 찜(상품·행사·모임)·최근 본 상품·최근 검색어, 1:1 문의(Q&A) (`/api/v1/users/{uuid}/favorite*`, `/recently-viewed`, `/search-keywords`, `/qna-posts`)
- [x] 배포 준비: Docker 이미지(멀티 스테이지, 비root, amd64·arm64), 운영 compose(MySQL + 서버 + Caddy 자동 HTTPS), CI 이미지 빌드 검사
- [ ] 클라우드 배포

## 배포 (VM 한 대)
```bash
cd server
cp prod.env.example .env   # 값 채우기 (아래 환경 변수 표 참고)
docker compose -f docker-compose.prod.yml up -d --build
```
- MySQL 포트는 외부에 열지 않고, Caddy가 `DOMAIN`으로 HTTPS 인증서를 자동 발급해 `server:8080`으로 넘깁니다. 도메인이 없으면 `<공인IP를 -로 이은 값>.sslip.io`를 쓸 수 있습니다.
- 업로드 파일과 DB는 도커 볼륨(`uploads`, `mysql-data`)에 남습니다.
- 운영에서는 `dev-login`이 꺼져 있습니다(404). 프론트(Vercel)에는 `NEXT_PUBLIC_API_BASE_URL=https://{DOMAIN}`을 넣고 데모 모드를 끕니다.
- 같은 구성을 로컬 Docker에서 띄워 MySQL 8.4 마이그레이션(V1~V6) → 서버 기동 → Caddy HTTPS 응답(200), SockJS 엔드포인트, dev-login 차단(404), 비root 실행을 확인했습니다.

## 환경 변수 (운영)
| 이름 | 설명 |
|---|---|
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | MySQL 접속 정보 |
| `JWT_SECRET` | 액세스 토큰 서명 키(32바이트 이상). **기본값 없음** |
| `FRONTEND_BASE_URL` | 소셜 로그인 후 돌아갈 프론트 주소 (예: `https://www.llowa.kr`) |
| `CORS_ALLOWED_ORIGINS` | 쿠키를 보낼 수 있는 프론트 도메인 |
| `GOOGLE_CLIENT_ID/SECRET`, `KAKAO_CLIENT_ID/SECRET` | 비워 두면 해당 로그인은 꺼짐. 리다이렉트 URI: `{API 주소}/login/oauth2/code/google-user`, `.../kakao-user` |
| `AUTH_COOKIE_SECURE`, `AUTH_COOKIE_SAME_SITE`, `AUTH_COOKIE_DOMAIN` | 기본값 `true`, `None`, 없음 (프론트와 API 도메인이 다를 때 기준) |
| `PUBLIC_BASE_URL`, `STORAGE_LOCAL_DIR` | 업로드 URL에 쓸 서버 외부 주소, 파일 저장 위치 |

## 남은 과제
- 탈퇴 시 찜 수 복구를 상품 id 순서로 잠그도록 정리(찜이 겹치는 두 회원의 동시 탈퇴 대비, 저위험)
- 운영자 Q&A 답변 작성 API(관리자 화면이 생기면)
- X(트위터) 로그인: 프론트 버튼은 있으나 X 개발자 앱 승인이 필요해 아직 등록하지 않음
- 상품 검색: 데이터가 많아지면 MySQL FULLTEXT(ngram) 인덱스로 전환
- 이미 회전된 리프레시 토큰이 다시 들어오면 해당 회원의 모든 세션을 끊는 재사용 탐지(토큰 패밀리 추적)
- 목록 상한: 페이징이 없는 목록(모임, Q&A, 찜 목록)은 서버가 최신순 최대 100건(`ListLimits.MAX_LIST_SIZE`)만 돌려줍니다. 페이징은 프론트 계약 변경 시 도입
- STOMP 세션은 CONNECT 시점 토큰 기준이며 장기 연결 재검증 없음(SEND는 매번 참여 여부 확인)
- 1:1 문의는 프론트 명세상 공개 목록이며, 비공개 전환은 남은 과제
