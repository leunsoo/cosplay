# 0001 · 코스프레 행사 일정 크롤러 (독립 수집 모듈)

- 상태: Approved (v2, 독립 검토·QA 반영)
- 작성일: 2026-12-16
- 관련 이슈/요청: "LLOWA에서 코스프레 행사 일정을 다른 사이트들에서 크롤링해야 한다. 면밀히 조사하고 작업 진행."

## 배경 / 목적

LLOWA는 코스프레 행사 일정을 보여주지만, 백엔드가 재구축 중이라 행사 데이터를 채울 수단이 없다.
외부 사이트에서 행사 일정의 **사실 정보**를 수집하는 독립 모듈을 만든다. 이 모듈은 Next 앱(src/, FSD)과
분리하고, JSON 파일을 만들거나 백엔드 수집 API로 전송하는 것까지만 맡는다.

2026-12-16에 브라우저로 직접 확인한 소스:

1. **코믹월드 서브컬쳐 행사일정** https://comicw.net/c/8 (comicw.co.kr은 comicw.net로 302)
   - 그누보드 기반 서버 렌더링. 페이지 안의
     `<script type="application/json" id="cwcal-data">{"events":[...],"today":...,"category":...,"syncUrl":...}</script>`에
     전체 행사 408건(2025-01~2026-12)이 들어 있다. 요청 1번으로 전체 수집 가능.
   - 이벤트 예: `{"id":421,"title":"코믹월드 WINTER 2026","start":"2026-12-12","end":"2026-12-13","category":"종합이벤트","region":"경기도","place":"일산 킨텍스 제1전시장","url":"/c/421"}`
   - category 값: 종합이벤트, 온리전, 전시·체험, 온라인, 무대공연. region에는 해외(도쿄, 로스앤젤레스, 삿포로,
     올랜도, 요코하마 등)와 "지역 미정"도 있다. place는 "-"일 수 있다.
   - 상세 /c/{id}에 `<dl class="cw-detail-facts"><div><dt>분야</dt><dd>동인행사</dd></div>...<div><dt>키워드</dt><dd>코믹월드, 만화,애니메이션,동인행사,코스프레</dd></div></dl>`가 있다. 이미지 없음.
   - robots.txt: 다수 봇에 /bbs/new.php, /my/ 만 Disallow. 푸터 "Copyright © Comicw.co.kr All rights reserved."
2. **SUBFES** https://subfes.com (서브컬처 행사 캘린더, 카테고리에 '코스프레' 있음)
   - /sitemap.xml에 /events/{id} 75건. 각 상세에 schema.org Event JSON-LD(name, startDate, endDate, url, image[],
     organizer{name,url}, location{name, address{addressRegion, addressLocality, streetAddress}, geo{latitude, longitude}},
     eventStatus, description).
   - robots.txt: Allow / ; Disallow /admin /account /bookmarks /notes/ /calendar/day /logout /calendar/feed/ /booths?
     /events/\*/booths? /notifications/ /telegram/ /health.
   - 약관 5조: 자동화된 수단으로 과도한 요청을 보내 서비스 운영을 방해하는 행위 금지. 8조: SUBFES가 쓴 소개글·가이드의
     대량 복제·이전 자제 요청, 행사명·로고·포스터 권리는 주최측. → description은 저장하지 않고 사실 정보 + 원문 링크 +
     organizer.url만 취한다.
3. **한국관광공사 TourAPI KorService2** (공공데이터포털, 이용허락범위 제한 없음, 무료, 인증키 필요, 개발계정 1,000회/일)
   - `GET https://apis.data.go.kr/B551011/KorService2/searchFestival2?serviceKey&MobileOS=ETC&MobileApp=<앱명>&_type=json&eventStartDate=YYYYMMDD[&eventEndDate][&pageNo&numOfRows&arrange]`
   - item 필드: title, addr1, addr2, contentid, contenttypeid, eventstartdate, eventenddate(YYYYMMDD), firstimage,
     firstimage2, mapx, mapy, tel, modifiedtime 등. areaCode는 폐지 예정. 대형 행사만 포함되므로 제목 키워드 필터 필요.
     키가 없으면 소스 비활성.
4. X/인스타그램은 무료 수집 불가이므로 범위 제외.
5. 법적 맥락: 저작권법 데이터베이스제작자 권리(잡코리아-사람인 민사, 야놀자-여기어때 대법원 2021도1533), 부정경쟁방지법
   (카)목. → 사실 정보만, 상당한 부분 복제·소개글 복제 금지, 출처 링크 보존, 저빈도(1일 1회), robots.txt 준수, 식별 가능한
   User-Agent, 호스트당 요청 간 지연.

## ⚠️ 독립 검토 반영 변경사항 (v2 — 아래 FR/AC와 충돌하면 이 절이 우선)

독립 설계 검토(CHANGES, 필수 7 + 선택 5) 결과를 반영한다.

- V1 (범위 축소) **tourapi 어댑터는 1차 범위에서 제외**한다(2단계). 코스프레 수확이 적고 공개 sourceUrl 규칙이 미확인.
  FR-6, tourapi 관련 AC, TOURAPI_SERVICE_KEY secret은 이번에 구현하지 않는다. 단, 어댑터 인터페이스(`SourceAdapter`)는
  소스를 추가하기 쉽게 두고, README의 "소스 추가 방법"에 TourAPI를 예시로 적는다(출처표시 "한국관광공사", Decoding 키 +
  URLSearchParams 주의 포함). 병합 우선순위는 comicw > subfes.
- V2 (멱등성) **ingest는 병합하지 않은 소스별 레코드(`records`)를 보낸다.** upsert 키는 source+sourceEventId 그대로.
  병합(FR-8)은 사람 검토용 `events` 뷰에만 적용한다. 출력 JSON은 `{generatedAt, report, records, events}`.
  각 `events[i]`에는 결정적인 `mergeKey`(정규화 제목 + "|" + startDate)를 넣는다. docs/event-ingest-api.md에도
  "중복 병합은 백엔드 책임, mergeKey는 힌트"라고 적는다.
- V3 (모듈 타입) `scripts/event-crawler/package.json`에 `{"type":"module","private":true}`만 둔다.
  AC: `node scripts/event-crawler/main.ts --help`가 오류 **및 MODULE_TYPELESS 경고 없이** 사용법을 출력한다.
- V4 (테스트 환경) 크롤러 테스트 파일 첫 줄에 `// @vitest-environment node`. 실행 명령은 `npx vitest run scripts/event-crawler`.
  vitest.config.ts는 수정하지 않는다. 테스트는 fetch를 주입하므로 MSW와 충돌하지 않아야 한다.
- V5 (관측성)
  - 소스별 최소 건수: 파싱은 성공했지만 원시 이벤트 0건이면 그 소스는 failed("0 events — structure changed?").
  - 주 소스(comicw)가 failed면 exit 1. 보조 소스(subfes)만 failed면 exit 0 + 경고.
  - `GITHUB_STEP_SUMMARY` 환경변수가 있으면 소스별 리포트를 마크다운 표로 append. 실패 시 `::warning::`/`::error::` 출력.
- V6 (`--max-detail`) **소스별** 상한(기본 60).
  - subfes: 상세 수집이 유일한 수단이므로 `--enrich-detail`과 무관하게 항상 수행. 후보는 sitemap의 /events/{id}를 id 숫자 내림차순으로 정렬 후 상한까지(결정적).
  - comicw: `--enrich-detail`일 때만, 필터(국내·미래) 통과 후보를 startDate 오름차순 → id 오름차순으로 정렬 후 상한까지.
- V7 (robots·리다이렉트, RFC 9309)
  - robots.txt 응답 4xx 전체 = 전체 허용, 5xx·네트워크 오류 = 해당 호스트 요청 거부. 리다이렉트는 따라가되 최대 5회.
  - 일반 요청은 `redirect: 'manual'`로 직접 따라가며, 호스트가 바뀌면 **새 호스트 기준 robots 검사와 호스트별 간격**을 다시 적용. 최대 5회.
  - 시작 URL은 처음부터 최종 호스트(comicw.net, subfes.com)를 쓴다.
  - robots의 `Crawl-delay`가 있으면 호스트 간격 = max(1000ms, crawl-delay×1000), 상한 30초.
  - 그룹 선택/최장 매칭/`*`·`$`는 유지(이미 FR-9).
- V8 (선택 반영)
  - subfes JSON-LD `eventStatus`가 EventCancelled면 제외, EventPostponed/EventRescheduled면 선택 필드 `status`("postponed")로 표기.
  - UA는 `LLOWA-EventBot/1.0 (+https://www.llowa.kr)` 유지(별도 봇 페이지는 범위 밖, README에 연락 방법 기재).
  - 타입검사: 루트 tsconfig.json의 `exclude`에 `scripts/event-crawler` 추가(1줄 수준)하고, `scripts/event-crawler/tsconfig.json`을
    별도로 두어 `allowImportingTsExtensions`, `noEmit`, `strict`, `verbatimModuleSyntax`, `erasableSyntaxOnly`(설치된 TS가
    지원할 때), `types: ["node"]`, `module/moduleResolution: nodenext` 등을 켠다. AC: `npx tsc -p scripts/event-crawler` 통과.
    단, 설치된 typescript/@types/node 버전이 옵션을 지원하지 않으면 해당 옵션만 빼고 근거를 로그에 남긴다.
  - `.dockerignore`와 `.gitignore`에 `.crawl-output` 추가. ESLint가 scripts/event-crawler를 검사할 때 통과해야 한다.

- V9 (커버리지 조사 반영, 2026-12-16 추가) **comicw-official 어댑터 추가.** 코믹월드 캘린더(/c/8)에는 코믹월드 자체 차기
  행사(341~345, 2027-01~04)가 빠져 있고, 2026-05 이후 등록 건수가 급감했다(4월 22건 → 5월 6건, 2027년 0건). 반면
  https://comicw.net/ 메인의 `table#comic-info-table`에 자체 행사가 있다. 행 구조(실측):
  `<tr class="fare-info"><th><span class="end no">진행중</span><span class="event-title">코믹월드 341 일산</span></th><th class="event-theme">…<span class="event-tag">#1코일산</span>…</th><th class="mobile-align event-date-cell"><span class="event-date">기간 : </span>2027-01-09 <span class="mobile-display mobile"></span><span class="mobile-display">~</span> 2027-01-10<span class="event-place-mobile">일산 킨텍스</span></th><th class="mobile-align">…<span class="event-place-desktop"><span class="event-place">장소 : </span>일산 킨텍스</span></th></tr>`
  다음 `<tr>`의 `td.fare-btn`에 `<a href="https://comicw.net/e/341">부스 신청</a>`이 있다.
  - source `"comicw-official"`, sourceEventId = /e/{n}의 n(없으면 제목+시작일 해시 대신 건너뛰고 invalid), sourceUrl = `https://comicw.net/e/{n}`,
    officialUrl 동일, organizerName "코믹월드", category "종합이벤트", isCosplayRelated = true(코믹월드는 코스프레 핵심 행사).
  - region은 장소로 추정하지 않고 venue 기반 간단 매핑(킨텍스/일산/수원메쎄→경기, 벡스코/부산→부산, 오스코/청주→충북,
    세텍/코엑스/aT센터/서울→서울, 그 외 빈 문자열 = 국내 판단 불가 → 필터 기본 제외 대상이 되므로 매핑 표를 region.ts에 둔다).
  - 같은 호스트(comicw.net)라 robots·간격 공유. 요청 1회. 0건이면 failed(구조 변경 감지).
  - 병합 우선순위: comicw-official > comicw > subfes. 주 소스 판정(V5)은 comicw와 comicw-official 둘 다 failed일 때 exit 1.
  - 해당 AC: fixture 2행 이상 파싱, /e/{n} id 추출, 날짜 파싱, 장소→region 매핑, 0건 failed, subfes의 같은 행사("코믹월드 341 일산", 2027-01-09)와 병합.
- V10 (조사 결과 제외 확정) 윗치폼(witchform.com)은 푸터에 "스크래핑 및 크롤링은 엄격히 금지" 명시 → 제외. otamonth.com은
  배포 중단(HTTP 402) → 제외. subcalendar.app(게임 픽업 일정)·ankr.kr(DJ 이벤트)는 오프라인 코스프레 행사 소스가 아님 → 제외.
  주최측 개별 사이트(일러스타 등)는 행사 1~2건만 있고 SPA라 유지비 대비 이득이 적음(일러스타 15는 SUBFES에 있음) → 제외.
  X(트위터) 공지 온리전·촬영회는 공식 API 유료 → 범위 밖, 대신 앱 내 행사 제보 기능을 후속 과제로 README에 기록.

## 요구사항 (Functional Requirements)

- FR-1 독립 모듈: `scripts/event-crawler/`에 둔다. src/와 서로 import하지 않는다. Next 번들에 포함되지 않는다.
- FR-2 소스 어댑터: comicw(주), subfes(보조), tourapi(`TOURAPI_SERVICE_KEY`가 있을 때만). 각 어댑터는 raw 추출 → zod 검증
  → 공통 스키마 정규화. 검증 실패 레코드는 건너뛰고 리포트에 카운트한다.
- FR-3 공통 스키마(`CrawledEvent`, zod)
  - 필수: source(`"comicw"|"subfes"|"tourapi"`), sourceEventId(string), sourceUrl(절대 URL), title, startDate,
    endDate(YYYY-MM-DD, startDate ≤ endDate), category, region, venue(빈 문자열 허용), isCosplayRelated(boolean),
    isOverseas(boolean), collectedAt(ISO).
  - 선택: address, lat, lng, imageUrl(원본 URL만, 파일 복사 금지), officialUrl, organizerName, keywords(string[]).
  - 병합 결과용: sourceUrls(string[]).
  - description 등 소개글 필드는 스키마에 두지 않는다.
- FR-4 comicw 어댑터
  - https://comicw.net/c/8 을 1회 GET해 `script#cwcal-data` JSON의 events를 파싱한다. url은 https://comicw.net 기준으로
    절대화한다. place가 "-"이면 venue를 빈 문자열로 둔다.
  - 기본 관련성 규칙(결정 D1): 제목에 코스프레 관련 키워드(코스프레, 코스, cosplay, 코믹월드, 코믹, 일러스타, AGF, 동인 등
    config 상수)가 있거나, category가 `종합이벤트`/`온리전`이면 true. 그 외(전시·체험, 무대공연, 온라인) false.
  - `--enrich-detail`이면 국내·미래 후보에 한해 상세 /c/{id}를 받아 `키워드`·`분야`를 keywords로 저장하고, 키워드에
    "코스프레"가 있으면 isCosplayRelated=true로 올린다(내리지는 않는다). 상세 요청 수는 `--max-detail`(기본 60)로 제한.
- FR-5 subfes 어댑터
  - /sitemap.xml에서 /events/{숫자} URL만 추출하고, 각 상세의 application/ld+json 중 @type이 Event인 것을 파싱한다.
  - description은 저장하지 않는다(파싱 단계에서 버린다).
  - organizer.url → officialUrl, organizer.name → organizerName, image[0] → imageUrl, geo → lat/lng,
    address(addressRegion + addressLocality + streetAddress) → address, addressRegion → region(시·도 정규화), location.name → venue.
  - 관련성: 제목 키워드 규칙(D1의 키워드)로 판정. category 정보가 JSON-LD에 없으므로 키워드만 사용.
  - robots Disallow 경로는 요청하지 않는다. 상세 요청 수는 `--max-detail`로 제한.
- FR-6 tourapi 어댑터
  - 키가 없으면 `skipped`(사유 "no key")로 리포트하고 fetch를 호출하지 않는다.
  - searchFestival2를 eventStartDate=오늘(KST)로 호출, numOfRows=100, 최대 5페이지. YYYYMMDD → YYYY-MM-DD.
  - items가 빈 문자열/배열/단일 객체인 경우 모두 처리.
  - 제목 키워드 필터 통과분만 isCosplayRelated=true. areaCode는 쓰지 않는다. region은 addr1 앞 토큰으로 시·도 정규화.
  - serviceKey는 로그·리포트·에러 메시지에 절대 노출하지 않는다(URL 로깅 시 마스킹).
- FR-7 필터
  - isCosplayRelated=true만 출력(`--include-unrelated`로 전체).
  - 국내만 출력. 국내 시·도 화이트리스트(서울·부산·대구·인천·광주·대전·울산·세종·경기·강원·충북·충남·전북·전남·경북·경남·제주의
    정식/약식 표기)에 없는 region(해외, "지역 미정", 온라인)은 제외. `--include-overseas`로 포함(결정 D3: 온라인도 기본 제외).
  - `--include-past`가 없으면 endDate < 오늘(KST)인 행사를 제외. endDate == 오늘은 포함.
- FR-8 중복 제거: 정규화한 제목 + startDate가 같으면 병합.
  - 제목 정규화: NFKC, 소문자화, 공백·특수문자 제거.
  - sourceUrls에 모든 출처 URL 보존, 필드 우선순위 comicw > subfes > tourapi, 빈 필드는 다른 소스 값으로 채움.
    isCosplayRelated는 OR.
- FR-9 정중한 수집(공통 HTTP 클라이언트)
  - User-Agent `LLOWA-EventBot/1.0 (+https://www.llowa.kr)`.
  - 호스트당 최소 1000ms 간격, 요청 타임아웃 기본 15초.
  - 재시도 최대 2회, 지수 백오프. 5xx·네트워크 오류·429에서만 재시도, Retry-After(초) 존중(상한 60초). 그 외 4xx 재시도 없음.
  - 호스트별 robots.txt를 먼저 가져와(캐시) Disallow 경로를 요청하지 않는다. 그룹 선택: UA 토큰 `LLOWA-EventBot` 그룹이 있으면
    그것, 없으면 `*`. 가장 긴 매칭 규칙 우선, 동률이면 Allow. `*`·`$` 지원. robots 404/410 = 전체 허용, 5xx·네트워크 오류 =
    해당 호스트 요청 거부(소스 failed).
- FR-10 부분 실패 허용
  - 한 소스가 실패해도 나머지는 계속. 리포트에 소스별 status(ok|skipped|failed), fetched, invalid, error 메시지.
  - 전부 failed면 exit 1, 일부 실패는 exit 0 + 경고(결정 D4). skipped는 실패로 세지 않는다.
- FR-11 출력
  - 기본 dry-run: `.crawl-output/events.json`(`{generatedAt, report, events[]}`)만 쓰고 전송하지 않는다. `--out`으로 경로 변경.
    (`/out/`은 Next 정적 export 경로라 피한다.) `.crawl-output/`을 .gitignore에 추가.
  - `--ingest`이고 `EVENT_INGEST_URL`·`EVENT_INGEST_TOKEN`이 모두 있을 때만 POST. 인증 `Authorization: Bearer`,
    본문 `{events}`, upsert 키 source+sourceEventId. 하나라도 없으면 경고 후 dry-run.
  - 백엔드 API 계약은 `docs/event-ingest-api.md`에 **제안**으로만 쓴다. 수집 결과는 관리자 검수 후 공개(초기 상태 PENDING_REVIEW 제안).
- FR-12 실행
  - 로컬: `node scripts/event-crawler/main.ts [옵션]` (Node 22.18+ type stripping).
  - 옵션: `--sources=comicw,subfes,tourapi`, `--include-past`, `--include-overseas`, `--include-unrelated`,
    `--enrich-detail`, `--max-detail=N`, `--out=<path>`, `--ingest`.
  - package.json에 `"crawl:events": "node scripts/event-crawler/main.ts"` 한 줄만 추가. 의존성 추가 없음.
- FR-13 스케줄: `.github/workflows/event-crawler.yml`
  - schedule cron `0 19 * * *`(UTC = KST 04:00), workflow_dispatch(ingest boolean 입력).
  - setup-node 22 → npm ci → `npm run crawl:events -- --enrich-detail` → `.crawl-output/events.json` artifact 업로드.
  - secrets: TOURAPI_SERVICE_KEY, EVENT_INGEST_URL, EVENT_INGEST_TOKEN. permissions: contents: read.
  - `--ingest`는 workflow_dispatch에서 ingest=true일 때만. schedule 실행은 dry-run.

## Acceptance Criteria

구조·격리

- [x] scripts/event-crawler/ 아래에 어댑터 3종, 스키마, HTTP 클라이언트(robots·지연·재시도), 필터, 중복제거, 출력, main.ts가 모듈로 분리되어 있다.
      근거: V1로 어댑터는 comicw·subfes 2종(tourapi는 2단계). sources/{comicw,subfes}.ts, schema.ts, http/{client,robots}.ts, pipeline/{filter,dedupe,run}.ts, output/{write-json,ingest,report}.ts, cli.ts, main.ts, config.ts, region.ts
- [x] `grep -rE "from ['\"]@/" scripts/event-crawler` 결과 0건, src/와 app/에서 scripts/event-crawler를 import하는 곳 0건.
      근거: `grep -rE "from ['\"]@/" scripts/event-crawler | wc -l` = 0, `grep -rn event-crawler src app` = 0건
- [x] 크롤러 코드는 Node type stripping으로 실행 가능한 문법만 쓴다(enum/namespace/parameter property 없음, 상대 import는 .ts 확장자, 타입은 `import type`). `node scripts/event-crawler/main.ts --help`가 오류 없이 사용법을 출력한다.
      근거: `node scripts/event-crawler/main.ts --help` 사용법 출력, exit 0, MODULE_TYPELESS 경고 없음(scripts/event-crawler/package.json type:module). enum/namespace/parameter property grep 0건
- [x] package.json 변경은 scripts.crawl:events 한 줄뿐이고 새 의존성이 없다. README.md는 수정하지 않았다.
      근거: package.json diff는 scripts.crawl:events 1줄(+앞줄 쉼표)뿐, 의존성/README.md 무변경(git status)
- [x] `npm run build`가 통과한다(또는 이 환경에서 빌드가 크롤러와 무관한 이유로 불가하면 `npx tsc --noEmit -p .`로 타입체크 통과를 근거로 남긴다). tsconfig 변경은 최소이고 근거가 실행 로그에 있다.
      근거(AC 대체 조항 적용): `npm run build`는 'Compiled successfully' + 'Running TypeScript' 통과 후 'Collecting page data'에서 `TypeError: Invalid URL input: 'undefined'`(앱 쪽 env 미설정, NEXT_PUBLIC_API_BASE_URL을 줘도 동일)로 실패 — 크롤러와 무관. 대체 근거: `npx tsc --noEmit -p .` 통과, 루트 tsconfig 변경은 exclude에 scripts/event-crawler 추가 1건 + scripts/event-crawler/tsconfig.json

어댑터 (모두 fixture 기반 Vitest)

- [x] comicw: fixture HTML의 script#cwcal-data에서 events를 CrawledEvent[]로 변환한다. sourceUrl은 https://comicw.net/c/{id}, place:"-"이면 venue가 빈 문자열, sourceEventId는 문자열 id.
      근거: **tests**/comicw.test.ts 'fixture를 CrawledEvent[]로 변환한다' 등, `npx vitest run scripts/event-crawler` 60/60 통과
- [x] comicw: 스크립트 부재 또는 JSON 깨짐 fixture에서 프로세스가 죽지 않고 해당 소스가 failed로 리포트된다.
      근거: comicw.test.ts '스크립트 부재/JSON 깨짐/events 누락은 throw' + run-cli.test.ts '주 소스(comicw)가 failed면 exit 1, subfes는 계속 수집'
- [x] comicw: D1 규칙대로 관련성이 판정된다(종합이벤트/온리전 true, 전시·체험 false, 전시·체험이라도 제목에 "코스프레"가 있으면 true).
      근거: comicw.test.ts 'D1 관련성 규칙'
- [x] comicw 상세 fixture(dl.cw-detail-facts)의 키워드에 "코스프레"가 있으면 enrich 후 isCosplayRelated=true, keywords가 채워진다.
      근거: comicw.test.ts '상세' + 'enrich: 국내·미래 후보만...' (keywords, isCosplayRelated 상향)
- [x] subfes: sitemap fixture에서 /events/{숫자}만 추출하고, JSON-LD fixture를 FR-5대로 매핑한다.
      근거: subfes.test.ts 'sitemap에서 /events/{숫자}만 추출한다', '여러 JSON-LD 중 Event만 골라 FR-5대로 매핑한다'
- [x] subfes: 출력 어디에도 JSON-LD description 값이 없다(테스트로 단언). 스키마에 description 계열 키가 없다.
      근거: subfes.test.ts 'description은 출력 어디에도 없고...' (JSON.stringify에 값 없음, CrawledEventSchema.shape에 desc 키 없음)
- [x] tourapi: items.item 배열/단일 객체/0건(빈 문자열) 처리, YYYYMMDD 변환, 제목 키워드 필터. 키 없으면 skipped이고 fetch 미호출.
      근거: N/A — V1로 tourapi 이번 범위 제외(README '소스 추가 방법'에 예시만). CLI는 --sources=tourapi를 exit 2로 거부(run-cli.test.ts)
- [x] tourapi: 에러 메시지·리포트에 serviceKey 원문이 없다(테스트로 단언).
      근거: N/A — V1로 tourapi 제외(키를 다루는 코드 자체가 없음)
- [x] 스키마 위반 레코드(날짜 형식 오류, startDate > endDate, 빈 title)는 건너뛰고 invalid 카운트에 반영된다.
      근거: comicw.test.ts '스키마 위반(날짜 형식, start>end, 빈 title)은 건너뛰고 invalid로 센다' (events 1, invalid 5)

필터·중복제거

- [x] endDate < 오늘(KST, 주입 가능한 clock)은 기본 제외, --include-past에서 포함, endDate == 오늘은 포함.
      근거: filter-dedupe.test.ts 'endDate < 오늘 제외, == 오늘 포함, --include-past' (now 주입, KST 경계 테스트 포함)
- [x] 해외 region·"지역 미정"·온라인은 기본 제외, --include-overseas에서 포함.
      근거: filter-dedupe.test.ts '해외·지역 미정·온라인은 기본 제외, --include-overseas면 포함'
- [x] 제목 표기(공백·대소문자·특수문자·전각)만 다른 같은 행사가 comicw와 tourapi에 있으면 1건으로 병합, sourceUrls에 두 URL, 우선순위 comicw > subfes > tourapi.
      근거: filter-dedupe.test.ts '표기만 다른 같은 행사는 1건으로 병합...' (V1에 따라 comicw+subfes 쌍으로 검증; 우선순위 comicw > subfes)
- [x] 제목이 같아도 startDate가 다르면 병합되지 않는다.
      근거: filter-dedupe.test.ts '제목이 같아도 startDate가 다르면 병합하지 않는다'

정중한 수집

- [x] 모든 요청에 UA `LLOWA-EventBot/1.0 (+https://www.llowa.kr)`가 붙는다(fetch mock 단언).
      근거: client.test.ts '모든 요청(robots 포함)에 UA가 붙는다'
- [x] 같은 호스트 연속 요청 간격 1000ms 이상(주입한 clock/sleep으로 단언), 다른 호스트끼리는 서로 지연시키지 않는다.
      근거: client.test.ts '같은 호스트는 1000ms 이상 간격, 다른 호스트는...' + Crawl-delay 테스트(주입 clock/sleep)
- [x] robots 파서 테스트: Disallow, Allow, `*`/`$` 와일드카드, 그룹 선택, 빈 Disallow, 최장 매칭, 404=전체 허용, 5xx=요청 거부.
      근거: robots.test.ts 6건(Disallow/Allow/빈 Disallow/\*·$/최장 매칭/그룹 선택) + client.test.ts robots 404=허용, 5xx·네트워크 오류=거부, 리다이렉트 호스트 재검사
- [x] 재시도: 5xx·429·네트워크 오류에서 최대 2회 재시도 후 실패, Retry-After 존중, 404 재시도 없음, 타임아웃(AbortSignal) 동작.
      근거: client.test.ts '5xx는 최대 2회 재시도 후 실패(총 3회)', '429 + Retry-After', '네트워크 오류도 재시도', '404는 재시도하지 않는다', '타임아웃(AbortSignal)'
- [x] 한 소스가 throw해도 나머지 결과가 출력되고 report에 failed/ok가 구분된다. 전 소스 failed면 exit code 1.
      근거: run-cli.test.ts 'adapter가 throw해도...', '전 소스 failed면 exit 1', 실제 실행: `node scripts/event-crawler/main.ts`(네트워크 없음) -> 두 소스 failed 리포트, exit=1

출력·실행

- [x] 기본 실행은 POST하지 않고 `.crawl-output/events.json`만 쓴다. 구조 `{generatedAt, report, events}`, events 전체가 CrawledEvent 스키마를 통과. `.crawl-output/`이 .gitignore에 있다.
      근거: run-cli.test.ts '기본 실행은 POST 없이 {generatedAt, report, records, events}...' (V2: records 추가), .gitignore에 .crawl-output
- [x] --ingest여도 EVENT_INGEST_URL 또는 EVENT_INGEST_TOKEN이 없으면 POST 없이 경고. 둘 다 있을 때만 Bearer 헤더로 JSON POST(mock 단언). 토큰이 로그에 나오지 않는다.
      근거: run-cli.test.ts '--ingest여도 URL 또는 TOKEN이 없으면...', '--ingest + 둘 다 있으면 Bearer...', 'ingest 실패 시 exit 1이고 토큰이 메시지에 없다' (V2: 병합 전 records 전송)
- [x] docs/event-ingest-api.md에 계약 제안(엔드포인트 예시, 인증, 본문 스키마, upsert 키, PENDING_REVIEW, 멱등성, 에러 코드)과 "제안이며 백엔드 구현은 별도" 문구가 있다.
      근거: docs/event-ingest-api.md (엔드포인트, Bearer, 본문, upsert 키, PENDING_REVIEW, 멱등성, 에러 코드, '제안' 문구, mergeKey는 힌트)
- [x] .github/workflows/event-crawler.yml에 schedule(cron `0 19 * * *`, KST 04:00 주석), workflow_dispatch(ingest 입력), permissions: contents: read, artifact 업로드가 있고 schedule 실행은 ingest하지 않는다.
      근거: .github/workflows/event-crawler.yml (cron '0 19 \* \* \*' KST 04:00 주석, workflow_dispatch ingest, permissions contents: read, upload-artifact, ingest 단계는 workflow_dispatch && inputs.ingest일 때만)
- [x] 단위 테스트는 실제 네트워크를 호출하지 않는다(fetch 주입, 손으로 만든 최소 fixture).
      근거: 모든 테스트가 fetchImpl 주입(손으로 만든 fixture: **fixtures**/fixtures.ts); client 기본 fetch 테스트도 spyOn mock
- [x] 크롤러 테스트가 `npx vitest run --project <jsdom 프로젝트> scripts/event-crawler` 또는 `npm run test:run`에서 실제로 실행되고 통과한다. `npm run lint`, `npm run format:check`(변경 파일 기준) 통과.
      근거: `npx vitest run scripts/event-crawler` -> Test Files 6 passed, Tests 60 passed; `npx eslint scripts/event-crawler` 0 오류(`npm run lint` 전체는 기존 파일 .storybook/main.ts, eslint.config.mjs, src/shared/api/\*, vitest.config.ts, vitest.shims.d.ts의 prettier 오류 97건이 선재하며 크롤러 파일 0건); `npx prettier --check`(변경 파일) 통과

법적·정책

- [x] 출력의 모든 이벤트에 sourceUrl과 sourceUrls가 있다. 이미지는 원본 URL만 담고 다운로드·저장 코드가 없다.
      근거: MergedEventSchema가 sourceUrls.min(1) 강제, run-cli.test.ts에서 events 전체 검증. 이미지는 URL 문자열만(다운로드 코드 없음)
- [x] scripts/event-crawler/README.md에 소스별 수집 항목, 비수집 항목(소개글), robots/약관 준수 방침, 호출 빈도(1일 1회), UA, 실행법, 소스 추가 방법이 있다.
      근거: scripts/event-crawler/README.md (소스별 수집 항목, 비수집 항목, robots/약관 방침, 1일 1회, UA, 실행법, 소스 추가 방법+TourAPI 예시)

comicw-official / 제외 소스 기록 (V9, V10)

- [x] comicw-official: fixture(2~3행, 링크 없는 행/잘못된 날짜 행 포함) 파싱, /e/{n} id 추출, 날짜 파싱, 장소->region 매핑, 0건 failed
      근거: **tests**/comicw-official.test.ts (파싱 2행, id 341/342, 2027-01-09~10, 킨텍스->경기도·벡스코->부산광역시, 링크없음·날짜오류 invalid 2, 0건 failed '0 events'), `npx vitest run scripts/event-crawler` 7 files / 68 tests 통과
- [x] 병합 우선순위 comicw-official > comicw > subfes, subfes의 같은 행사("코믹월드 341 일산", 2027-01-09)와 병합
      근거: config.ts SOURCE_PRIORITY, comicw-official.test.ts '병합' (3소스 1건 병합, comicw-official 값 우선, sourceUrls 3개)
- [x] 주 소스 판정: comicw·comicw-official 둘 다 failed일 때만 exit 1, 하나라도 ok면 나머지 failed는 경고
      근거: pipeline/run.ts, comicw-official.test.ts '주 소스 판정' (둘 다 failed=1, 한쪽만 failed=0 + 경고)
- [x] source enum/타입/--sources 기본값/CLI help/README/docs/event-ingest-api.md 갱신, 같은 호스트 robots 공유·요청 1회
      근거: schema.ts, types.ts, config.ts, cli.ts, README.md, docs/event-ingest-api.md; `node scripts/event-crawler/main.ts --help` 기본값 comicw,comicw-official,subfes; 테스트 '메인 요청은 1회이고 comicw와 robots를 공유한다'. 워크플로는 --sources를 지정하지 않아 변경 없음
- [x] V10: README에 소스 선정 근거 표(채택/보류/제외/후속)
      근거: scripts/event-crawler/README.md '소스 선정 근거'

UI가 없는 작업이라 반응형 기준은 해당 없음.

## 기술적 접근 방식

디렉터리(소폭 조정 가능):
`scripts/event-crawler/{main.ts, cli.ts, config.ts, schema.ts, region.ts, http/client.ts, http/robots.ts, sources/{comicw,subfes,tourapi}.ts, pipeline/{filter,dedupe,run}.ts, output/{write-json,ingest}.ts, __fixtures__/*, __tests__/*.test.ts, README.md}`

- 실행: Node type stripping, tsx 미추가. node 22.23 기본 지원, 의존성 0개. 제약: `@/*` alias 불가, `.ts` 확장자 상대 import, enum/namespace/parameter property 불가.
- tsconfig: include가 `**/*.ts`라 next build가 scripts/\*\*도 타입체크한다. `.ts` 확장자 import에는 `allowImportingTsExtensions`(noEmit: true 확인됨)가 필요하다. 루트 tsconfig에 이 1줄 추가가 최소 변경이다(다른 대안: scripts/event-crawler exclude + 별도 tsconfig). developer가 택하고 근거를 로그에 남긴다.
- HTML 파싱: 의존성 추가 없음. JSON이 script 태그에 있으므로 정규식으로 `script#cwcal-data`와 `application/ld+json`을 추출해 JSON.parse. 상세 dl/dt/dd도 좁은 정규식. 구조 변경 시 failed 리포트.
- zod 4 사용(이미 의존성). 날짜 형식 + startDate ≤ endDate refine.
- 날짜 기준 KST, now/fetchImpl/sleep 주입 가능.
- FSD/Next 스킬 규칙은 src/ 대상이므로 이 모듈에는 적용하지 않는다. 프론트 EventDTOSchema로의 매핑은 백엔드 책임.
- 영향 파일: 신규 scripts/event-crawler/\*\*, .github/workflows/event-crawler.yml, docs/event-ingest-api.md. 최소 수정: package.json(1줄), tsconfig.json(필요 시), vitest.config.ts(필요 시), .gitignore(.crawl-output/).

## Out of Scope

- X/인스타그램 수집
- 백엔드 수집 API 구현, 관리자 검수 UI, src/ 프론트 변경
- 이미지 파일 다운로드·호스팅
- 소개글/description 저장, 주최측 포스터·로고 복제
- 1일 1회 초과 빈도, 실시간 크롤링, 헤드리스 브라우저
- 로그인 영역과 robots Disallow 경로
- 가격(price) 수집(신뢰할 소스 필드 없음)

## 가정 (Assumptions) / 열린 질문 (Open Questions)

- A1. 수집 결과는 자동 공개되지 않고 관리자 검수 후 공개된다.
- A2. https://www.llowa.kr 을 UA 연락처 URL로 쓴다(README에 기재된 서비스 주소).
- A3. comicw 목록에 없는 행사는 tourapi 키가 있을 때만 보완된다. 키 발급은 사용자 판단.
- A4. 소스 구조는 2026-12-16 스냅샷이다. 변경은 failed 리포트로 감지한다.
- A5. GitHub Actions를 사용할 수 있다(.github/는 현재 없음).
- A6. 법률 해석은 개발 가이드이며 법률 자문이 아니다. 서비스 확대 전 comicw·SUBFES 운영자에게 이용 허락 문의 권장.
- 결정 D1(마스터): comicw 기본 관련성 = 제목 키워드 OR category ∈ {종합이벤트, 온리전}.
- 결정 D2(마스터): Actions 스케줄에서 --enrich-detail 사용(상한 60건).
- 결정 D3(마스터): 온라인 행사는 기본 제외(LLOWA는 오프라인 행사 중심).
- 결정 D4(마스터): 전 소스 실패만 잡 실패 처리.
- Q1. 병합 기준(제목+시작일)의 오탐/미탐 — 제목 유사도는 1차에서 도입하지 않는다.

## 리스크

- 소스 구조 변경으로 파서가 깨짐 → zod 검증, failed 리포트, fixture 테스트.
- 법적 리스크(DB제작자 권리, 약관) → 사실 정보만, 1일 1회, robots 준수, 출처 링크, 소개글 미저장. 잔여 리스크는 A6.
- SUBFES 약관 5조 → 상세 ≤ 60건 × 1초 지연, 일 1회.
- type stripping과 tsconfig 충돌로 next build 실패 가능 → AC에 build/타입체크 명시.
- TourAPI 일 1,000회 한도 → 최대 5페이지.
- 중복 병합 오탐/미탐 → 정규화 단위 테스트.
- Actions secrets 노출 → 마스킹, schedule은 ingest 안 함.

---

## 실행 로그

<!-- 마스터 AI가 각 서브에이전트 핸드오프마다 한 줄씩 이어서 기록합니다 -->

- [master → planner] 지시: 조사 결과(comicw/subfes/tourapi 구조·약관·robots, 법적 맥락) 기반 명세 작성 요청
- [planner → master] 응답: 명세 본문 반환(Write 도구 없음 → 마스터가 저장). AC 7묶음, Q1~Q5
- [master] 검토: /out/은 Next export 경로라 `.crawl-output/`으로 변경, noEmit:true 확인, Q1·Q2·Q4·Q5를 D1~D4로 결정 → 독립 검토자에게 전달
- [master → qa-reviewer(opus)] 지시: v2(V1~V10) 기준 독립 검증, 법적·정책·멱등성·테스트 품질 확인
- [qa-reviewer → master] 응답: APPROVE (AC 전 항목 PASS). AC 밖 버그 1건(comicw-official 모바일 장소 span 없을 때 venue가 "장소 :"로 잡힘), 커밋 전 조치 1건(scripts/event-crawler/node_modules 캐시), 사소한 제안 8건
- [master] 직접 수정: desktopPlace() 대체 경로 + fixture/테스트 추가, robots 그룹 선택을 제품 토큰 완전 일치로(RFC 9309) + 테스트, .gitignore `/node_modules` → `node_modules`, 캐시 폴더 삭제. `npx vitest run scripts/event-crawler` 70/70 통과, tsc(크롤러·루트)·eslint·prettier 통과
- [master] 참고: `npm run build` 실패는 app/layout.tsx의 `NEXT_PUBLIC_BASE_URL` 미설정(기존 환경 문제), 변수 지정 시 빌드 통과(QA 확인)

## QA 판정

**APPROVE** (2026-12-16, qa-reviewer). AC 전 항목 PASS. AC 밖 지적 2건은 마스터가 수정 후 재검증(테스트 70/70).
남은 개선 제안(후속): robots 실패 원인 메시지 보존, ::error::/::warning:: 중복, 키워드 '코스' 부분일치 오탐, '광주' 별칭 모호성, Actions SHA 고정, 응답 크기 상한, subfes UTC 시각 날짜 처리.

- [master → 독립 검토자(opus)] 지시: 업계 정석·최고 수준·과설계·실현 가능성 기준 명세 검토
- [검토자 → master] 응답: CHANGES (필수 7: 병합/upsert 멱등성, tourapi sourceUrl, MODULE_TYPELESS 경고, vitest 환경, 관측성, max-detail 모호, RFC 9309 robots/리다이렉트 · 선택 5)
- [master] 반영: 명세 상단 "v2 변경사항" 절 추가(V1~V8), tourapi는 2단계로 연기 → developer에게 전달

- [developer] 구현 완료(V1~V8 반영). 검증: vitest 60/60, tsc(크롤러/루트) 통과, 크롤러 eslint/prettier 통과, --help 경고 없음, 무네트워크 실행 exit 1. build는 앱 쪽 Invalid URL(env)로 실패(크롤러 무관).
- [developer] V9/V10 구현. 검증: `npx vitest run scripts/event-crawler` 7 files/68 tests 통과, `npx tsc -p scripts/event-crawler` 0, `npx tsc --noEmit -p .` 0, `npx eslint scripts/event-crawler` 0, `npx prettier --check scripts/event-crawler docs/event-ingest-api.md .github` 통과, `node scripts/event-crawler/main.ts --help` exit 0. 기존 테스트는 3소스 기본값에 맞게 갱신(회귀 아님: 주 소스 판정 규칙 변경 반영).

### 실사이트 검증 (2026-12-17, 마스터)

- 사용자 브라우저로 실제 응답을 받아 파서에 통과시킴. comicw `/c/8`의 `script#cwcal-data`(408건)와 상세 `dl.cw-detail-facts`는 서버 HTML에 그대로 있어 기존 파서로 정상.
- **버그 발견:** comicw.net 메인 `table#comic-info-table`은 서버 HTML에서 비어 있고 JS가 `POST /d/ajax.main.php`(type=comic) JSON으로 채움 → 기존 comicw-official 파서는 실제로는 항상 0건(failed)이었음. 또 실제 `submitLink`는 따옴표 없는 href라 DOM 기준 정규식도 맞지 않았음.
- 수정: comicw-official을 JSON 엔드포인트 폼 POST로 변경(`HttpClient.postForm`, robots·간격·재시도 동일 적용), 링크 없는 행(345 청주)은 제목 회차 번호로 id. SUBFES는 실측상 주소 없는 행사가 많아 장소명으로 시·도 추정 보완. 관련성 키워드에 온리전·페스타·페스티벌 추가(디. 페스타 등 누락 확인).
- 실데이터 결과(2026-12-17 기준 미래·국내·관련): 코믹월드 341~345, 일러스타 페스 15, 디. 페스타 36·37회, 다이스 페스타, 픽셀아트 온리전, 명일방주 페스티벌. 코믹월드 341은 comicw-official과 subfes가 1건으로 병합됨.
- `npx vitest run scripts/event-crawler` 71/71, tsc(크롤러·루트)·eslint·prettier 통과.
- [qa-reviewer] 추가 수정분 APPROVE(71/71). 권고 1(행 전부 invalid면 ok로 보이는 조용한 0건) 반영: run.ts에서 failed 처리 + 테스트, 72/72 통과. comicw.net robots.txt는 사용자 브라우저로 실측해 `/d/` Disallow 없음 확인(Disallow는 /bbs/new.php, /my/뿐).
