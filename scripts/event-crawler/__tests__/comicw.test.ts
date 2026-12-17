// @vitest-environment node
import { describe, expect, it } from 'vitest';
import { createHttpClient } from '../http/client.ts';
import {
  createComicwAdapter,
  parseComicwDetail,
  parseComicwList,
} from '../sources/comicw.ts';
import { CrawledEventSchema } from '../schema.ts';
import { isCosplayRelatedByRule } from '../relevance.ts';
import {
  COMICW_DETAIL_HTML,
  COMICW_DETAIL_NO_COSPLAY_HTML,
  COMICW_EVENTS,
  comicwListHtml,
  ROBOTS_COMICW,
} from '../__fixtures__/fixtures.ts';
import { fakeClock, NOW, opts, routedFetch } from './helpers.ts';

const AT = NOW.toISOString();

describe('comicw parseComicwList', () => {
  it('fixture를 CrawledEvent[]로 변환한다', () => {
    const { events, fetched, invalid } = parseComicwList(comicwListHtml(), AT);
    expect(fetched).toBe(COMICW_EVENTS.length);
    expect(invalid).toBe(0);
    const e = events.find((x) => x.sourceEventId === '421')!;
    expect(e.sourceUrl).toBe('https://comicw.net/c/421');
    expect(e.source).toBe('comicw');
    expect(typeof e.sourceEventId).toBe('string');
    expect(e.venue).toBe('일산 킨텍스 제1전시장');
    expect(e.region).toBe('경기도');
    expect(e.isOverseas).toBe(false);
    for (const ev of events)
      expect(CrawledEventSchema.safeParse(ev).success).toBe(true);
  });

  it('place가 "-"이면 venue는 빈 문자열, 서울 약식은 정식 명칭으로 정규화', () => {
    const e = parseComicwList(comicwListHtml(), AT).events.find(
      (x) => x.sourceEventId === '431'
    )!;
    expect(e.venue).toBe('');
    expect(e.region).toBe('서울특별시');
  });

  it('D1 관련성 규칙', () => {
    const byId = Object.fromEntries(
      parseComicwList(comicwListHtml(), AT).events.map((e) => [
        e.sourceEventId,
        e,
      ])
    );
    expect(byId['430']!.isCosplayRelated).toBe(true); // 종합이벤트
    expect(byId['431']!.isCosplayRelated).toBe(true); // 온리전
    expect(byId['432']!.isCosplayRelated).toBe(false); // 전시·체험
    expect(byId['433']!.isCosplayRelated).toBe(true); // 제목에 코스프레
    expect(byId['435']!.isCosplayRelated).toBe(false); // 온라인
  });

  it('해외/온라인 region은 isOverseas=true', () => {
    const byId = Object.fromEntries(
      parseComicwList(comicwListHtml(), AT).events.map((e) => [
        e.sourceEventId,
        e,
      ])
    );
    expect(byId['434']!.isOverseas).toBe(true);
    expect(byId['435']!.isOverseas).toBe(true);
  });

  it('스키마 위반(날짜 형식, start>end, 빈 title)은 건너뛰고 invalid로 센다', () => {
    const base = COMICW_EVENTS[1]!;
    const html = comicwListHtml([
      base,
      { ...base, id: 900, start: '2027/03/06' },
      { ...base, id: 901, start: '2027-03-08', end: '2027-03-07' },
      { ...base, id: 902, title: '   ' },
      { ...base, id: 903, start: '2027-02-30', end: '2027-02-30' },
      { nope: true },
    ]);
    const r = parseComicwList(html, AT);
    expect(r.events.length).toBe(1);
    expect(r.invalid).toBe(5);
    expect(r.fetched).toBe(6);
  });

  it('스크립트 부재/JSON 깨짐/events 누락은 throw', () => {
    expect(() => parseComicwList('<html></html>', AT)).toThrow(/cwcal-data/);
    expect(() =>
      parseComicwList('<script id="cwcal-data">{broken</script>', AT)
    ).toThrow(/parse failed/);
    expect(() =>
      parseComicwList('<script id="cwcal-data">{"a":1}</script>', AT)
    ).toThrow(/not an array/);
  });
});

describe('comicw 상세', () => {
  it('키워드에 코스프레가 있으면 keywords 채우고 cosplay=true', () => {
    const d = parseComicwDetail(COMICW_DETAIL_HTML);
    expect(d.hasCosplayKeyword).toBe(true);
    expect(d.keywords).toEqual([
      '동인행사',
      '코믹월드',
      '만화',
      '애니메이션',
      '코스프레',
    ]);
    expect(
      parseComicwDetail(COMICW_DETAIL_NO_COSPLAY_HTML).hasCosplayKeyword
    ).toBe(false);
    expect(parseComicwDetail('<html/>').keywords).toEqual([]);
  });
});

function adapterRun(
  routes: Parameters<typeof routedFetch>[0],
  over: Parameters<typeof opts>[0] = {}
) {
  const clock = fakeClock();
  const { fetchImpl, calls } = routedFetch({
    'https://comicw.net/robots.txt': ROBOTS_COMICW,
    ...routes,
  });
  const http = createHttpClient({
    fetchImpl,
    now: clock.now,
    sleep: clock.sleep,
  });
  const run = createComicwAdapter().run({
    http,
    options: opts(over),
    now: NOW,
  });
  return { run, calls };
}

describe('comicw adapter enrich', () => {
  const routes = {
    'https://comicw.net/c/8': comicwListHtml(),
    'https://comicw.net/c/430': COMICW_DETAIL_HTML,
    'https://comicw.net/c/431': COMICW_DETAIL_NO_COSPLAY_HTML,
    'https://comicw.net/c/432': COMICW_DETAIL_HTML, // 전시·체험 -> 코스프레 키워드로 상향
    'https://comicw.net/c/433': COMICW_DETAIL_NO_COSPLAY_HTML,
  };

  it('--enrich-detail 없으면 상세를 요청하지 않는다', async () => {
    const { run, calls } = adapterRun(routes);
    await run;
    expect(calls.map((c) => c.url)).toEqual([
      'https://comicw.net/robots.txt',
      'https://comicw.net/c/8',
    ]);
  });

  it('enrich: 국내·미래 후보만, startDate 오름차순 + 소스별 상한', async () => {
    const { run, calls } = adapterRun(routes, {
      enrichDetail: true,
      maxDetail: 2,
    });
    const r = await run;
    const details = calls
      .map((c) => c.url)
      .filter((u) => /\/c\/\d+$/.test(u) && !u.endsWith('/c/8'));
    // 421(과거), 434(해외), 435(온라인) 제외. 후보 정렬: 431(01-10), 432(02-01), 433, 430
    expect(details).toEqual([
      'https://comicw.net/c/431',
      'https://comicw.net/c/432',
    ]);
    const e432 = r.events.find((e) => e.sourceEventId === '432')!;
    expect(e432.isCosplayRelated).toBe(true);
    expect(e432.keywords).toContain('코스프레');
    const e431 = r.events.find((e) => e.sourceEventId === '431')!;
    expect(e431.isCosplayRelated).toBe(true); // 내리지 않는다
  });

  it('상세 요청 실패는 경고만 남기고 계속한다', async () => {
    const { run } = adapterRun(
      { 'https://comicw.net/c/8': comicwListHtml() },
      { enrichDetail: true, maxDetail: 1 }
    );
    const r = await run;
    expect(r.warnings?.length).toBe(1);
    expect(r.events.length).toBeGreaterThan(0);
  });
});

describe('관련성 키워드 (실측 2026-12-17 보완)', () => {
  it('디. 페스타·온리전·게임 페스티벌은 관련 행사, 일반 콘서트는 아님', () => {
    expect(isCosplayRelatedByRule('제36회 디. 페스타')).toBe(true);
    expect(
      isCosplayRelatedByRule(
        '점집 2회 Live Pixel Market (한국 픽셀아트 온리전)'
      )
    ).toBe(true);
    expect(isCosplayRelatedByRule('명일방주: 엔드필드 1주년 페스티벌')).toBe(
      true
    );
    expect(isCosplayRelatedByRule('kanekoayano Live in Seoul 2027')).toBe(
      false
    );
  });
});
