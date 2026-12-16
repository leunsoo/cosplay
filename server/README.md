# LLOWA Server

LLOWA 프론트엔드(Next.js)를 실제 데이터로 동작시키는 Spring Boot 백엔드입니다.
프론트가 이미 호출하는 `/api/v1/**` 엔드포인트와 Zod 스키마를 **API 계약서**로 삼아, 응답 모양을 그대로 맞추는 방식으로 개발합니다.

## 기술 스택
Java 21 · Spring Boot 3.5 · Spring Data JPA · MySQL 8.4 · Flyway · JUnit 5 / MockMvc (H2 MySQL 모드) · GitHub Actions

## 실행
```bash
docker compose up -d                       # MySQL (또는 로컬 MySQL + DB_URL/DB_USERNAME/DB_PASSWORD)
./gradlew bootRun --args='--spring.profiles.active=local'   # 데모 시드 데이터 포함
```

## 테스트와 검증
| 명령 | 확인하는 것 |
|---|---|
| `./gradlew test` | 단위·통합 테스트 (MockMvc + H2 MySQL 모드). 상태 계산 경계값, 정렬·필터, 에러 코드, 조회수 증가 |
| `./scripts/verify.sh` | 위 테스트 → **실제 MySQL**에 Flyway 마이그레이션을 적용해 서버 기동 → 루트의 `npm run test:contract`로 실제 HTTP 응답을 **프론트의 Zod 스키마**(`src/shared/api/endpoints/**`)로 검증 |

계약 테스트(`contract/*.contract.test.ts`)는 프론트가 실제로 쓰는 스키마를 그대로 import하므로, 서버 응답 필드가 하나라도 어긋나면 실패합니다. CI(`server-ci`)는 MySQL 서비스 컨테이너로 `verify.sh` 전체를 실행합니다.
프론트는 `.env.local`에 `NEXT_PUBLIC_API_BASE_URL=http://localhost:8080`을 넣고 데모 모드를 끄면 이 서버를 사용합니다.

## 설계 메모
| 결정 | 이유 |
|---|---|
| 응답을 `ApiResponse{status, message, data, error}`로 통일 | 프론트 `response.ts`와 같은 모양. 프론트는 `data`만 Zod로 검증하고, 실패 시 `error.code`로 분기 |
| 행사 상태(예정/진행/종료)를 DB에 저장하지 않고 조회 시 계산 | 날짜가 지나면 상태가 자동으로 바뀌어 배치 작업이 필요 없음. 테스트는 `Clock`을 고정해 검증 |
| 공지 조회수는 `UPDATE ... SET view_count = view_count + 1` | "읽고 +1 후 저장"은 동시 요청에서 증가분이 유실됨(lost update) |
| 스키마는 Flyway 마이그레이션, JPA는 `ddl-auto: validate` | 운영 DB 스키마를 코드 리뷰 가능한 SQL로 관리하고, 엔티티와 어긋나면 기동 시 바로 실패 |
| `open-in-view: false` | 트랜잭션 밖 지연 로딩을 막아 쿼리가 서비스 계층에서만 일어나게 함 |

## 진행 상황
- [x] 1단계: 공개 콘텐츠 — 행사 목록·상세, 배너, 공지 (`/api/v1/events`, `/banners`, `/notices`)
- [ ] 2단계: 회원·인증 (JWT, 쿠키 기반 reissue) — `/api/v1/auth/**`, `/user`
- [ ] 3단계: 마켓 — 상품 CRUD, 검색, Presigned URL 업로드
- [ ] 4단계: 모임 — 생성·참가·탈퇴, 멤버
- [ ] 5단계: 채팅 — STOMP 1:1 거래 채팅·그룹 채팅, 읽음 처리
- [ ] 6단계: 즐겨찾기·최근 본 상품·검색어, Q&A
- [ ] 배포 (Docker 이미지 + 클라우드)
