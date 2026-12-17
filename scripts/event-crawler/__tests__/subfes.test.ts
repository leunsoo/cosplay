// @vitest-environment node
import { describe, expect, it } from 'vitest';
import { createHttpClient } from '../http/client.ts';
import {
  createSubfesAdapter,
  extractLdEvents,
  extractSubfesEventUrls,
  mapLdEvent,
} from '../sources/subfes.ts';
import { CrawledEventSchema } from '../schema.ts';
import {
  ROBOTS_SUBFES,
  SUBFES_DESCRIPTION,
  SUBFES_SITEMAP_XML,
  subfesEventHtml,
} from '../__fixtures__/fixtures.ts';
import { fakeClock, NOW, opts, routedFetch } from './helpers.ts';

const AT = NOW.toISOString();
const URL84 = 'https://subfes.com/events/84';

describe('subfes', () => {
  it('주소가 없으면 장소명으로 시·도를 추정한다(실측: 주소 없는 행사 다수)', () => {
    const ld = {
      '@type': 'Event',
      name: '코믹월드 341 일산',
      startDate: '2027-01-09',
      endDate: '2027-01-10',
      location: { '@type': 'Place', name: '경기 고양 일산 킨텍스 제1전시장' },
    };
    const r = mapLdEvent(ld, URL84, AT);
    if (r.kind !== 'event') throw new Error('expected event');
    expect(r.event).toMatchObject({ region: '경기도', isOverseas: false });
  });

  it('sitemap에서 /events/{숫자}만 추출한다', () => {
    expect(extractSubfesEventUrls(SUBFES_SITEMAP_XML).sort()).toEqual([
      'https://subfes.com/events/7',
      'https://subfes.com/events/84',
      'https://subfes.com/events/91',
    ]);
  });

  it('여러 JSON-LD 중 Event만 골라 FR-5대로 매핑한다', () => {
    const lds = extractLdEvents(subfesEventHtml());
    expect(lds.length).toBe(1);
    const r = mapLdEvent(lds[0], URL84, AT);
    if (r.kind !== 'event') throw new Error('expected event');
    const e = r.event;
    expect(e).toMatchObject({
      source: 'subfes',
      sourceEventId: '84',
      sourceUrl: URL84,
      title: 'AGF KOREA 2027',
      startDate: '2027-12-04',
      endDate: '2027-12-06',
      venue: 'KINTEX 제1전시장 1~5홀',
      region: '경기도',
      address: '경기도 고양시 일산서구 킨텍스로 217-60',
      lat: 37.6691579,
      lng: 126.7455958,
      imageUrl: 'https://www.agfkorea.com/poster.jpg',
      officialUrl: 'https://www.agfkorea.com/event?idx=1',
      organizerName: '애니플러스·대원미디어',
      isCosplayRelated: true, // 제목 AGF
      isOverseas: false,
    });
    expect(CrawledEventSchema.safeParse(e).success).toBe(true);
  });

  it('description은 출력 어디에도 없고 스키마에도 description 계열 키가 없다', () => {
    const lds = extractLdEvents(subfesEventHtml());
    const r = mapLdEvent(lds[0], URL84, AT);
    expect(JSON.stringify(r)).not.toContain(SUBFES_DESCRIPTION);
    expect(
      Object.keys(CrawledEventSchema.shape).filter((k) => /desc/i.test(k))
    ).toEqual([]);
  });

  it('EventCancelled 제외, EventPostponed는 status=postponed', () => {
    const cancelled = extractLdEvents(
      subfesEventHtml({ eventStatus: 'https://schema.org/EventCancelled' })
    );
    expect(mapLdEvent(cancelled[0], URL84, AT).kind).toBe('cancelled');
    const postponed = mapLdEvent(
      extractLdEvents(
        subfesEventHtml({ eventStatus: 'https://schema.org/EventPostponed' })
      )[0],
      URL84,
      AT
    );
    expect(postponed.kind === 'event' && postponed.event.status).toBe(
      'postponed'
    );
  });

  it('잘못된 레코드(빈 name, 날짜 오류)는 invalid', () => {
    for (const bad of [
      { name: '' },
      { startDate: '12/04/2027', endDate: '12/06/2027' },
    ]) {
      const lds = extractLdEvents(subfesEventHtml(bad));
      expect(mapLdEvent(lds[0], URL84, AT).kind).toBe('invalid');
    }
  });

  it('어댑터: id 내림차순 + 소스별 maxDetail 상한, 상세는 enrich 옵션과 무관', async () => {
    const clock = fakeClock();
    const { fetchImpl, calls } = routedFetch({
      'https://subfes.com/robots.txt': ROBOTS_SUBFES,
      'https://subfes.com/sitemap.xml': SUBFES_SITEMAP_XML,
      'https://subfes.com/events/91': subfesEventHtml({
        name: 'B 코스프레',
        url: 'x',
      }),
      'https://subfes.com/events/84': subfesEventHtml(),
      'https://subfes.com/events/7': subfesEventHtml({ name: 'C' }),
    });
    const http = createHttpClient({
      fetchImpl,
      now: clock.now,
      sleep: clock.sleep,
    });
    const r = await createSubfesAdapter().run({
      http,
      options: opts({ maxDetail: 2, enrichDetail: false }),
      now: NOW,
    });
    const details = calls
      .map((c) => c.url)
      .filter((u) => /events\/\d+$/.test(u));
    expect(details).toEqual([
      'https://subfes.com/events/91',
      'https://subfes.com/events/84',
    ]);
    expect(r.fetched).toBe(2);
    expect(r.events.map((e) => e.sourceEventId)).toEqual(['91', '84']);
    expect(JSON.stringify(r)).not.toContain(SUBFES_DESCRIPTION);
  });

  it('상세 일부가 실패해도 계속하고 invalid/warnings에 반영', async () => {
    const clock = fakeClock();
    const { fetchImpl } = routedFetch({
      'https://subfes.com/robots.txt': ROBOTS_SUBFES,
      'https://subfes.com/sitemap.xml': SUBFES_SITEMAP_XML,
      'https://subfes.com/events/84': subfesEventHtml(),
      'https://subfes.com/events/7': '<html>no jsonld</html>',
    });
    const http = createHttpClient({
      fetchImpl,
      now: clock.now,
      sleep: clock.sleep,
    });
    const r = await createSubfesAdapter().run({
      http,
      options: opts(),
      now: NOW,
    });
    expect(r.events.length).toBe(1);
    expect(r.invalid).toBe(2); // 91(404) + 7(JSON-LD 없음)
    expect(r.warnings?.length).toBe(2);
  });
});
