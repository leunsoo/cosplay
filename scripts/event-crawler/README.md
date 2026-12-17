# event-crawler

LLOWA 코스프레 행사 일정을 외부 사이트에서 수집하는 **독립 모듈**입니다. Next 앱(`src/`)과 서로 import하지 않으며, JSON 파일을 만들거나 백엔드 수집 API로 전송하는 것까지만 맡습니다. 의존성 추가는 없습니다(zod는 앱과 공유).

## 실행

Node 22.18+ (type stripping)이 필요합니다.

```bash
npm run crawl:events                      # = node scripts/event-crawler/main.ts, 기본 dry-run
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
| `--max-detail=N`                          | **소스별** 상세 요청 상한(기본 60)                            |
| `--out=<path>`                            | 출력 경로(기본 `.crawl-output/events.json`, git 무시됨)       |
| `--ingest`                                | `EVENT_INGEST_URL`·`EVENT_INGEST_TOKEN`이 모두 있을 때만 POST |

출력은 `{generatedAt, report, records, events}`입니다. `records`는 병합 전 소스별 레코드(ingest 대상), `events`는 사람 검토용 병합 뷰(`mergeKey`, `sourceUrls` 포함)입니다. 계약 제안은 `docs/event-ingest-api.md`를 보세요.

종료 코드: 주 소스(comicw, comicw-official)가 모두 실패하거나 전 소스 실패 = 1, 주 소스 중 하나라도 ok면 나머지 실패는 0 + 경고(보조 소스 subfes 실패도 0 + 경고), 사용법 오류 = 2. `GITHUB_STEP_SUMMARY`가 있으면 소스별 리포트 표를 append하고 실패 시 `::error::`/`::warning::`를 출력합니다.

## 소스별 수집 항목

- **comicw** (https://comicw.net/c/8, 주 소스): 목록 페이지의 `script#cwcal-data` JSON 1회 요청. 제목, 일정, 분야(category), 지역, 장소, 상세 URL. `--enrich-detail`이면 상세의 `분야`·`키워드`(keywords).
- **comicw-official** (https://comicw.net/ 메인의 '행사정보' 표, 주 소스): 이 표는 서버 HTML에서는 비어 있고 브라우저가 `POST /d/ajax.main.php` (`type=comic`)로 받은 JSON 배열을 그립니다(2026-12-17 실측). 그래서 이 공개 조회 엔드포인트를 폼 POST 1회로 호출해 제목, 기간, 장소, `submitLink`의 `/e/{n}`(없으면 제목의 회차 번호)을 읽습니다. 장소->시·도는 `region.ts`의 매핑 표(표에 없으면 빈 region = 기본 제외). comicw와 같은 호스트라 robots·간격을 공유합니다. 병합 우선순위는 comicw-official > comicw > subfes.
- **subfes** (https://subfes.com, 보조): `/sitemap.xml`의 `/events/{id}` 상세 JSON-LD(Event). 행사명, 일정, 장소명, 주소, 좌표, 대표 이미지 **원본 URL**, 주최자명·주최 공식 URL, 상태(취소는 제외, 연기는 `status: "postponed"`).

## 수집하지 않는 것

- **소개글/description 일체**(SUBFES·comicw가 작성한 소개·가이드 포함). 스키마에 필드가 없고 파싱 단계에서 버립니다.
- 이미지 파일(원본 URL만 보관, 다운로드·저장 코드 없음), 가격, 로그인 영역, X/인스타그램.

## 준수 방침

- 호출 빈도: **1일 1회**(GitHub Actions `0 19 * * *` UTC = KST 04:00).
- robots.txt 준수(RFC 9309): 4xx = 전체 허용, 5xx·네트워크 오류 = 해당 호스트 요청 거부, `Crawl-delay`가 있으면 호스트 간격 = max(1초, delay), 상한 30초. 리다이렉트는 최대 5회, 호스트가 바뀌면 새 호스트 robots·간격을 다시 적용.
- 호스트당 최소 1초 간격, 타임아웃 15초, 5xx·429·네트워크 오류만 최대 2회 재시도(Retry-After 존중, 상한 60초).
- User-Agent: `LLOWA-EventBot/1.0 (+https://www.llowa.kr)`. 문의/차단 요청은 해당 사이트 주소(https://www.llowa.kr)의 운영 연락처로 해 주세요.
- 모든 레코드에 출처 링크(`sourceUrl`, `sourceUrls`)를 보존합니다. 수집 결과는 관리자 검수 후 공개하는 것을 전제로 합니다.
- 법률 해석은 개발 가이드이며 법률 자문이 아닙니다. 서비스 확대 전 comicw·SUBFES 운영자에게 이용 허락 문의를 권장합니다.

## 개발

```bash
npx vitest run scripts/event-crawler   # 테스트(fetch 주입, 실제 네트워크 없음)
npx tsc -p scripts/event-crawler       # 타입검사(루트 tsconfig에서는 exclude)
```

제약: `@/*` alias 불가, 상대 import는 `.ts` 확장자, `import type` 사용, enum/namespace/parameter property 금지(type stripping). 테스트 파일 첫 줄은 `// @vitest-environment node`.

## 소스 추가 방법

1. `sources/<name>.ts`에서 `SourceAdapter`(`types.ts`)를 구현합니다. raw 추출 -> zod 검증(`CrawledEventSchema`) -> 정규화. 검증 실패는 `invalid`로 세고, 원시 건수는 `fetched`로 반환합니다(0이면 자동으로 failed).
2. HTTP는 반드시 주입된 `ctx.http`(robots·간격·재시도 포함)를 사용합니다.
3. `types.ts`의 `SourceId`, `schema.ts`의 source enum, `config.ts`의 `IMPLEMENTED_SOURCES`·`SOURCE_PRIORITY`, `pipeline/run.ts`의 `createDefaultAdapters`에 등록합니다.
4. fixture 기반 테스트를 추가합니다.

예시: **한국관광공사 TourAPI**(`KorService2/searchFestival2`, 2단계 후보 — 이번에는 미구현). 인증키는 `TOURAPI_SERVICE_KEY`(공공데이터포털 **Decoding** 키)를 쓰고, 쿼리는 `URLSearchParams`로 조립해 이중 인코딩을 피합니다. 키가 없으면 `skipped`로 두고, 키는 로그·리포트·에러 메시지에 노출하지 않으며, 공개 시 출처 표시는 "한국관광공사"로 합니다. 병합 우선순위는 comicw-official > comicw > subfes > tourapi입니다.

## 소스 선정 근거

2026-12-16 조사 결과입니다.

| 구분 | 소스                              | 판단 | 근거                                                                               |
| ---- | --------------------------------- | ---- | ---------------------------------------------------------------------------------- |
| 채택 | comicw-official (comicw.net 메인) | 채택 | 코믹월드 자체 차기 행사(캘린더 /c/8에 누락)를 포함. 요청 1회                       |
| 채택 | comicw (comicw.net/c/8)           | 채택 | 서버 렌더링 JSON 1회로 전체 일정 수집. 단 2026-05 이후 등록 건수가 급감            |
| 채택 | SUBFES (subfes.com)               | 채택 | schema.org Event JSON-LD, robots Allow. 일러스타 등 comicw에 없는 행사 보완        |
| 보류 | 한국관광공사 TourAPI              | 보류 | 코스프레 수확이 적고 공개 sourceUrl 규칙 미확인. 2단계 후보(위 "소스 추가 방법")   |
| 제외 | 윗치폼 (witchform.com)            | 제외 | 푸터에 "스크래핑 및 크롤링은 엄격히 금지" 명시                                     |
| 제외 | otamonth.com                      | 제외 | 서비스 배포 중단(HTTP 402)                                                         |
| 제외 | subcalendar.app, ankr.kr          | 제외 | 게임 픽업 일정·DJ 이벤트로 오프라인 코스프레 행사 소스가 아님                      |
| 제외 | 주최 개별 사이트(일러스타 등)     | 제외 | 행사 1~2건뿐이고 SPA라 유지비 대비 이득이 적음(일러스타 15는 SUBFES에 있음)        |
| 제외 | X(트위터)                         | 제외 | 공지 온리전·촬영회는 있으나 공식 API가 유료                                        |
| 후속 | 앱 내 행사 제보 + 관리자 검수     | 후속 | 크롤링으로 닿지 않는 온리전·촬영회는 사용자 제보를 관리자가 검수해 등록(별도 과제) |
