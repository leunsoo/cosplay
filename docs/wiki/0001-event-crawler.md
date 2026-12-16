# 0001 · 코스프레 행사 일정 크롤러 (독립 수집 모듈)

- 완료일: 2026-12-16
- 명세서: [specs/0001-event-crawler.md](../../specs/0001-event-crawler.md)
- QA 판정: Approved (반려 0회, 1차 검증에서 APPROVE 후 지적 2건 수정·재검증)

## 배경

LLOWA는 코스프레 행사 일정을 보여주지만 백엔드가 재구축 중이라 행사 데이터를 채울 수단이 없다. 외부 사이트에서 행사 일정의 사실 정보를 수집하는 독립 모듈(`scripts/event-crawler/`)을 만들었다. Next 앱(`src/`)과 서로 import하지 않으며, JSON 파일 생성과 백엔드 수집 API 전송까지만 담당한다.

### 소스 선정 결과

| 구분 | 소스                              | 판단 | 근거                                                                        |
| ---- | --------------------------------- | ---- | --------------------------------------------------------------------------- |
| 채택 | comicw-official (comicw.net 메인) | 채택 | 코믹월드 자체 차기 행사(캘린더 /c/8에 누락)를 포함. 요청 1회                |
| 채택 | comicw (comicw.net/c/8)           | 채택 | 서버 렌더링 JSON 1회로 전체 일정 수집. 단 2026-05 이후 등록 건수가 급감     |
| 채택 | SUBFES (subfes.com)               | 채택 | schema.org Event JSON-LD, robots Allow. comicw에 없는 행사 보완             |
| 보류 | 한국관광공사 TourAPI              | 보류 | 코스프레 수확이 적고 공개 sourceUrl 규칙 미확인. 2단계 후보                 |
| 제외 | 윗치폼 (witchform.com)            | 제외 | 푸터에 "스크래핑 및 크롤링은 엄격히 금지" 명시                              |
| 제외 | otamonth.com                      | 제외 | 서비스 배포 중단(HTTP 402)                                                  |
| 제외 | subcalendar.app, ankr.kr          | 제외 | 게임 픽업 일정·DJ 이벤트로 오프라인 코스프레 행사 소스가 아님               |
| 제외 | 주최 개별 사이트(일러스타 등)     | 제외 | 행사 1~2건뿐이고 SPA라 유지비 대비 이득이 적음(일러스타 15는 SUBFES에 있음) |
| 제외 | X(트위터)                         | 제외 | 공지 온리전·촬영회는 있으나 공식 API가 유료                                 |

## 변경 요약

### 구조

- 신규 `scripts/event-crawler/` (독립 모듈, Next 번들 미포함)
  - `main.ts`, `cli.ts`, `config.ts`, `schema.ts`, `region.ts`, `types.ts`
  - `http/{client,robots}.ts`: UA, 호스트별 간격, 재시도, robots.txt(RFC 9309)
  - `sources/{comicw,comicw-official,subfes}.ts`: 어댑터 3종
  - `pipeline/{filter,dedupe,run}.ts`, `output/{write-json,ingest,report}.ts`
  - `package.json`(`{"type":"module","private":true}`), `tsconfig.json`, `README.md`, 테스트·fixture
- 신규 `.github/workflows/event-crawler.yml`, `docs/event-ingest-api.md`(계약 제안)
- 최소 수정: `package.json`(`scripts.crawl:events` 1줄, 의존성 추가 없음), 루트 `tsconfig.json`(exclude), `.gitignore`/`.dockerignore`(`.crawl-output`)
- `src/`, `app/` 변경 없음

### 실행

```bash
npm run crawl:events                      # 기본 dry-run
node scripts/event-crawler/main.ts --help
node scripts/event-crawler/main.ts --enrich-detail --max-detail=30
```

| 옵션                                      | 설명                                                          |
| ----------------------------------------- | ------------------------------------------------------------- |
| `--sources=comicw,comicw-official,subfes` | 수집할 소스(기본 전체)                                        |
| `--include-past`                          | 종료된 행사 포함(기본: endDate < 오늘(KST) 제외)              |
| `--include-overseas`                      | 해외·온라인·지역 미정 포함(기본 제외)                         |
| `--include-unrelated`                     | 코스프레 관련성 false도 포함                                  |
| `--enrich-detail`                         | comicw 상세 페이지로 키워드 보강                              |
| `--max-detail=N`                          | 소스별 상세 요청 상한(기본 60)                                |
| `--out=<path>`                            | 출력 경로(기본 `.crawl-output/events.json`, git 무시됨)       |
| `--ingest`                                | `EVENT_INGEST_URL`·`EVENT_INGEST_TOKEN`이 모두 있을 때만 POST |

- GitHub Actions: 일 1회, `0 19 * * *`(UTC) = KST 04:00. 실행은 `npm run crawl:events -- --enrich-detail`이며 `.crawl-output/events.json`을 artifact로 업로드한다.
- ingest 조건: `workflow_dispatch`에서 `ingest=true`일 때만 `--ingest`가 붙는다. schedule 실행은 dry-run이다. `--ingest`여도 `EVENT_INGEST_URL` 또는 `EVENT_INGEST_TOKEN`이 없으면 POST 없이 경고한다.
- 종료 코드: 주 소스(comicw, comicw-official)가 모두 failed이거나 전 소스 failed이면 1. 주 소스 중 하나라도 ok면 나머지 failed는 0 + 경고. 보조 소스(subfes) 실패는 0 + 경고. 사용법 오류는 2.

### 법적·정책 방침

- 사실 정보만 수집한다. 소개글/description은 스키마에 필드가 없고 파싱 단계에서 버린다.
- 이미지는 원본 URL만 보관하며 다운로드·저장 코드가 없다. 가격, 로그인 영역, robots Disallow 경로는 수집하지 않는다.
- robots.txt 준수(4xx = 전체 허용, 5xx·네트워크 오류 = 해당 호스트 요청 거부, Crawl-delay 반영). 호출은 1일 1회.
- 호스트당 최소 1초 간격, 타임아웃 15초, 5xx·429·네트워크 오류만 최대 2회 재시도.
- UA: `LLOWA-EventBot/1.0 (+https://www.llowa.kr)`.
- 모든 레코드에 `sourceUrl`/`sourceUrls`를 보존한다. 수집 결과는 관리자 검수 후 공개를 전제로 한다.
- 법률 해석은 개발 가이드이며 법률 자문이 아니다. 서비스 확대 전 comicw·SUBFES 운영자에게 이용 허락 문의를 권장한다.

### 출력 형식

- 출력 JSON: `{generatedAt, report, records, events}`
  - `records`: 병합 전 소스별 레코드. ingest 대상이며 upsert 키는 `source + sourceEventId`.
  - `events`: 사람 검토용 병합 뷰. 제목 정규화 + startDate 기준 병합, `sourceUrls` 포함, 각 항목에 결정적인 `mergeKey`(정규화 제목 + `|` + startDate)를 가진다.
- `mergeKey`는 힌트이며, 중복 병합은 백엔드 책임이다(`docs/event-ingest-api.md`).
- 병합 우선순위: comicw-official > comicw > subfes.

## 검증 방법

- 테스트: `npx vitest run scripts/event-crawler` 70/70 통과 (QA 지적 수정 후 재실행). 테스트는 fetch 주입 방식이며 실제 네트워크를 호출하지 않는다.
- 타입검사: `npx tsc -p scripts/event-crawler`, `npx tsc --noEmit -p .` 통과.
- 린트·포맷: `npx eslint scripts/event-crawler` 오류 0건, 변경 파일 `prettier --check` 통과. `npm run lint` 전체의 기존 오류 97건은 선재하며 크롤러 파일은 0건이다.
- `node scripts/event-crawler/main.ts --help`: exit 0, MODULE_TYPELESS 경고 없음.
- 무네트워크 실행: 두 소스 failed 리포트, exit 1.
- `npm run build`: 앱 쪽 환경변수(`NEXT_PUBLIC_BASE_URL`) 미설정으로 실패하며 크롤러와 무관하다. 변수를 지정하면 통과(QA 확인).
- QA 판정: APPROVE, AC 전 항목 PASS.

## 알려진 한계·후속 과제

- 실서버 구조는 스냅샷(2026-12-16) 기준이다. 실제 구조는 첫 Actions 실행 리포트로 확인해야 하며, 구조 변경은 failed 리포트로 감지한다.
- comicw는 2026-05 이후 등록 건수가 급감했다(README).
- 크롤링으로 닿지 않는 온리전·촬영회는 앱 내 행사 제보 기능 + 관리자 검수로 보완한다(별도 과제).
- 백엔드 ingest API 구현은 범위 밖이다. `docs/event-ingest-api.md`는 제안 상태다.
- TourAPI 어댑터는 2단계 후보로 미구현이다. 키가 없으면 소스 비활성이다.
- QA 사소한 제안(후속): robots 실패 원인 메시지 보존, `::error::`/`::warning::` 중복 출력 정리, 키워드 '코스' 부분일치 오탐, '광주' 별칭 모호성, Actions SHA 고정, 응답 크기 상한, subfes UTC 시각 날짜 처리.
- 병합 기준(제목+시작일)의 오탐/미탐에 대해 제목 유사도는 1차에서 도입하지 않았다.

## 관련 링크

- [specs/0001-event-crawler.md](../../specs/0001-event-crawler.md)
- [scripts/event-crawler/README.md](../../scripts/event-crawler/README.md)
- [docs/event-ingest-api.md](../event-ingest-api.md)
- [.github/workflows/event-crawler.yml](../../.github/workflows/event-crawler.yml)
