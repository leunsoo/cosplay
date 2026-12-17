# LLOWA

> 코스프레 행사 정보, 중고 거래, 모임을 한 곳에서 — 코스플레이어를 위한 커뮤니티 플랫폼

**[데모 사이트 →](https://www.llowa.kr)** (백엔드 없이 목데이터로 동작하는 데모 모드 배포)

---

## 프로젝트 배경

코스플레이어들은 행사 정보, 의상 거래, 모임을
각각 다른 플랫폼(트위터, 번개장터, 오픈카톡)에서 따로 찾아야 하는 불편함이 있었습니다.
이를 하나의 플랫폼으로 통합한 커뮤니티 서비스를 기획·개발했습니다.

실 서비스는 아쉽게도 운영되지 못했습니다. 이후 개인 작업으로 구조를 정리하고 데모 모드를 만들었습니다.

---

## 팀 구성과 내 역할

- **팀 개발 (2026.02 ~ 2026.04)** — FE 1인(leunsoo), BE 3인, 풀스택 1인. leunsoo는 관리자·인증을 제외한 사용자 화면 프론트엔드 전체를 담당했습니다.
- **개인 작업 (2026.07 ~ 2026.09)** — FSD(Feature-Sliced Design) 구조로 리팩터링, 백엔드 없이 동작하는 데모 모드 구축.
- **백엔드 재구축 (진행 중, 미배포)** — 팀 종료 후 `server/`(Spring Boot)를 Claude Code(AI)로 재구축하고 있습니다. leunsoo는 프론트 Zod 스키마(API 계약)와 검증 규칙을 담당하고, 계약 테스트(`contract/`)와 독립 검토를 통과한 변경만 머지합니다. 단계별 명세는 `specs/`에 있습니다.

---

## 주요 기능

- **행사** — 코스프레 행사 목록 조회 및 상세 페이지, 행사 즐겨찾기
- **밋업** — 소규모 코스프레 모임 생성·참가·탈퇴, 멤버 목록, 그룹 채팅
- **마켓** — 코스프레 의상·소품 중고 거래, 상품 등록·수정·삭제, 거래 채팅
- **채팅** — STOMP 기반 실시간 1:1 거래 채팅 / 그룹 채팅
- **커뮤니티** — 공지사항, Q&A 게시판
- **마이페이지** — 프로필 편집, 즐겨찾기, 최근 본 상품, 계정 설정

---

## 기술 스택

| 분류        | 기술                                           |
| ----------- | ---------------------------------------------- |
| Framework   | Next.js 16 (App Router), React 19              |
| Language    | TypeScript 5                                   |
| Styling     | Tailwind CSS 4                                 |
| 상태 관리   | Zustand 5                                      |
| 서버 상태   | TanStack Query 5                               |
| 유효성 검사 | Zod 4, React Hook Form 7                       |
| 실시간 통신 | STOMP / SockJS                                 |
| 편집 에디터 | Tiptap 3                                       |
| 지도        | Kakao Maps SDK                                 |
| 테스트      | Vitest (API·STOMP 계층 단위 테스트), Storybook |
| 배포        | Vercel                                         |

---

## 실행 방법

```bash
npm install
npm run dev
```

환경 변수 (`.env.local`에 설정, 코드의 `process.env.` 참조 기준):

- `NEXT_PUBLIC_API_BASE_URL` — API 서버 주소
- `NEXT_PUBLIC_BASE_URL` — 사이트 주소
- `NEXT_PUBLIC_WS_URL` — STOMP/SockJS 서버 주소
- `NEXT_PUBLIC_KAKAO_MAP_APP_KEY` — 카카오맵 앱 키
- `NEXT_PUBLIC_DEMO_MODE` — `true`면 데모 모드

**데모 모드** — `NEXT_PUBLIC_DEMO_MODE=true`로 실행하면 백엔드 없이 목데이터로 동작합니다 ([`is-demo.ts`](src/shared/lib/is-demo.ts)).

```bash
NEXT_PUBLIC_DEMO_MODE=true npm run dev
```

주요 스크립트: `dev` · `build` · `start` · `lint` · `format:check` · `test:run`(Vitest 1회 실행) · `storybook` · `test:contract`(백엔드 계약 테스트)

---

## 핵심 구현

- **STOMP 클라이언트** — 구독 정보를 클래스 안에 보관하다가 재연결(`onConnect`) 때 다시 구독합니다. [`stomp-client.ts`](src/shared/stomp/stomp-client.ts)
- **API 응답 Zod 검증** — 50여 개 엔드포인트가 `apiClient`의 `*WithValidation`으로 응답을 런타임 검증하고, 실패 시 URL과 이슈를 로그로 남깁니다. [`api-client.ts`](src/shared/api/api-client.ts)
- **에디터 이미지 업로드** — 본문 이미지를 병렬로 변환·업로드하고, 하나라도 실패하면 상품 등록을 중단합니다. [`build-product-body.ts`](src/_pages/market/product-regist/api/build-product-body.ts)

---

## 알려진 한계

- 재연결 중 수신하지 못한 채팅 메시지는 다시 불러오지 않습니다 (재구독만 수행).
- 데모 분기(`IS_DEMO`)가 각 API 함수 안에 있어, API 계층과 목데이터 처리가 섞여 있습니다.
- 상품 등록이 실패해도 이미 업로드된 이미지는 정리하지 않습니다.
