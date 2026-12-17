// @vitest-environment node
import { describe, expect, it } from 'vitest';
import { createHttpClient } from '../http/client.ts';
import { dedupeEvents } from '../pipeline/dedupe.ts';
import { createDefaultAdapters, runCrawl } from '../pipeline/run.ts';
import { regionFromVenue } from '../region.ts';
import { CrawledEventSchema } from '../schema.ts';
import { parseComicwOfficial } from '../sources/comicw-official.ts';
import {
  COMICW_OFFICIAL_ROWS as R,
  comicwListHtml,
  comicwFairInfoJson,
  ROBOTS_COMICW,
  ROBOTS_SUBFES,
  SUBFES_SITEMAP_XML,
  subfesEventHtml,
} from '../__fixtures__/fixtures.ts';
import { fakeClock, NOW, opts, routedFetch } from './helpers.ts';

const AT = NOW.toISOString();

describe('parseComicwOfficial', () => {
  it('JSON 행을 파싱하고 submitLink의 /e/{n}에서 id를 추출한다', () => {
    const r = parseComicwOfficial(comicwFairInfoJson([R.ok1, R.ok2]), AT);
    expect(r).toMatchObject({ fetched: 2, invalid: 0 });
    const [a, b] = r.events;
    expect(a).toMatchObject({
      source: 'comicw-official',
      sourceEventId: '341',
      sourceUrl: 'https://comicw.net/e/341',
      officialUrl: 'https://comicw.net/e/341',
      title: '코믹월드 341 일산',
      startDate: '2027-01-09',
      endDate: '2027-01-10',
      venue: '일산 킨텍스',
      region: '경기도',
      category: '종합이벤트',
      organizerName: '코믹월드',
      isCosplayRelated: true,
      isOverseas: false,
    });
    expect(b).toMatchObject({
      sourceEventId: '342',
      region: '부산광역시',
      venue: '부산 벡스코',
    });
    for (const e of r.events) {
      expect(CrawledEventSchema.safeParse(e).success).toBe(true);
    }
  });

  it('링크가 없으면 제목 회차로 id를 정하고, 그것도 없거나 날짜가 틀리면 invalid', () => {
    const r = parseComicwOfficial(
      comicwFairInfoJson([R.ok1, R.noLink, R.noId, R.badDate]),
      AT
    );
    expect(r.fetched).toBe(4);
    expect(r.invalid).toBe(2);
    expect(r.events.map((e) => e.sourceEventId)).toEqual(['341', '345']);
    expect(r.events[1]).toMatchObject({
      sourceUrl: 'https://comicw.net/e/345',
      venue: '청주 오스코',
      region: '충청북도',
    });
  });

  it('JSON이 아니거나 배열이 아니면 throw(구조 변경)', () => {
    expect(() => parseComicwOfficial('<html></html>', AT)).toThrow(/not JSON/);
    expect(() => parseComicwOfficial('{"a":1}', AT)).toThrow(/not an array/);
  });

  it('장소 -> 시·도 매핑 표', () => {
    expect(regionFromVenue('일산 킨텍스')).toBe('경기도');
    expect(regionFromVenue('수원메쎄')).toBe('경기도');
    expect(regionFromVenue('부산 벡스코')).toBe('부산광역시');
    expect(regionFromVenue('청주 오스코')).toBe('충청북도');
    expect(regionFromVenue('세텍')).toBe('서울특별시');
    expect(regionFromVenue('코엑스')).toBe('서울특별시');
    expect(regionFromVenue('aT센터')).toBe('서울특별시');
    expect(regionFromVenue('도쿄 빅사이트')).toBe('');
    expect(regionFromVenue('')).toBe('');
  });
});

function crawl(routes: Parameters<typeof routedFetch>[0], over = {}) {
  const clock = fakeClock();
  const { fetchImpl, calls } = routedFetch(routes);
  const http = createHttpClient({
    fetchImpl,
    now: clock.now,
    sleep: clock.sleep,
  });
  return {
    calls,
    result: runCrawl({
      adapters: createDefaultAdapters(),
      http,
      options: opts(over),
      now: NOW,
    }),
  };
}

const routes = {
  'https://comicw.net/robots.txt': ROBOTS_COMICW,
  'https://comicw.net/d/ajax.main.php': comicwFairInfoJson([R.ok1, R.ok2]),
  'https://comicw.net/c/8': comicwListHtml(),
  'https://subfes.com/robots.txt': ROBOTS_SUBFES,
  'https://subfes.com/sitemap.xml': SUBFES_SITEMAP_XML,
  'https://subfes.com/events/84': subfesEventHtml(),
  'https://subfes.com/events/91': subfesEventHtml(),
  'https://subfes.com/events/7': subfesEventHtml(),
};

describe('comicw-official 파이프라인', () => {
  it('원시 행 0건이면 failed("0 events")', async () => {
    const { result } = crawl(
      {
        ...routes,
        'https://comicw.net/d/ajax.main.php': comicwFairInfoJson([]),
      },
      { sources: ['comicw-official'] }
    );
    const r = await result;
    expect(r.report.sources[0]).toMatchObject({
      source: 'comicw-official',
      status: 'failed',
      error: expect.stringContaining('0 events'),
    });
    expect(r.exitCode).toBe(1);
  });

  it('응답 행이 전부 invalid면 failed("all ... invalid")', async () => {
    const { result } = crawl(
      {
        ...routes,
        'https://comicw.net/d/ajax.main.php': JSON.stringify([
          { name: '필드명이 바뀐 행', start_date: '2027-01-09' },
        ]),
      },
      { sources: ['comicw-official'] }
    );
    const r = await result;
    expect(r.report.sources[0]).toMatchObject({
      status: 'failed',
      error: expect.stringContaining('invalid'),
    });
  });

  it('type=comic 폼 POST 1회이고 comicw와 robots를 공유한다', async () => {
    const { result, calls } = crawl(routes, {
      sources: ['comicw', 'comicw-official'],
    });
    const r = await result;
    expect(r.exitCode).toBe(0);
    expect(
      calls.filter((c) => c.url === 'https://comicw.net/d/ajax.main.php').length
    ).toBe(1);
    expect(
      calls.filter((c) => c.url === 'https://comicw.net/robots.txt').length
    ).toBe(1);
    const post = calls.find(
      (c) => c.url === 'https://comicw.net/d/ajax.main.php'
    );
    expect(post?.init?.method).toBe('POST');
    expect(String(post?.init?.body)).toBe('type=comic');
    expect(
      (post?.init?.headers as Record<string, string>)['content-type']
    ).toContain('application/x-www-form-urlencoded');
    expect(r.records.filter((e) => e.source === 'comicw-official').length).toBe(
      2
    );
  });

  it('주 소스 판정: 둘 다 failed면 exit 1, 하나라도 ok면 exit 0 + 경고', async () => {
    const bothBad = await crawl(
      {
        ...routes,
        'https://comicw.net/d/ajax.main.php': '<html></html>',
        'https://comicw.net/c/8': '<html></html>',
      },
      { sources: ['comicw', 'comicw-official', 'subfes'] }
    ).result;
    expect(bothBad.exitCode).toBe(1);

    const officialBad = await crawl(
      { ...routes, 'https://comicw.net/d/ajax.main.php': '<html></html>' },
      { sources: ['comicw', 'comicw-official', 'subfes'] }
    ).result;
    expect(officialBad.exitCode).toBe(0);
    expect(officialBad.report.warnings.join('\n')).toContain('comicw-official');

    const comicwBad = await crawl(
      { ...routes, 'https://comicw.net/c/8': '<html></html>' },
      { sources: ['comicw', 'comicw-official', 'subfes'] }
    ).result;
    expect(comicwBad.exitCode).toBe(0);
  });
});

describe('comicw-official 병합', () => {
  it('subfes의 같은 행사와 병합되고 comicw-official 값이 우선한다', () => {
    const official = parseComicwOfficial(comicwFairInfoJson([R.ok1]), AT)
      .events[0]!;
    const comicw = {
      ...official,
      source: 'comicw' as const,
      sourceEventId: '999',
      sourceUrl: 'https://comicw.net/c/999',
      venue: 'comicw 장소',
    };
    const subfes = {
      ...official,
      source: 'subfes' as const,
      sourceEventId: '5',
      sourceUrl: 'https://subfes.com/events/5',
      title: '코믹월드 341 일산',
      venue: 'subfes 장소',
      address: '경기도 고양시',
    };
    const merged = dedupeEvents([subfes, comicw, official]);
    expect(merged).toHaveLength(1);
    expect(merged[0]).toMatchObject({
      source: 'comicw-official',
      venue: '일산 킨텍스',
      address: '경기도 고양시',
    });
    expect(merged[0]?.sourceUrls).toEqual(
      expect.arrayContaining([
        'https://comicw.net/e/341',
        'https://comicw.net/c/999',
        'https://subfes.com/events/5',
      ])
    );
  });
});
