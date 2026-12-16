import type { CrawlOptions } from '../types.ts';

export const NOW = new Date('2026-12-16T03:00:00Z'); // KST 2026-12-16 12:00

export function opts(over: Partial<CrawlOptions> = {}): CrawlOptions {
  return {
    sources: ['comicw', 'comicw-official', 'subfes'],
    includePast: false,
    includeOverseas: false,
    includeUnrelated: false,
    enrichDetail: false,
    maxDetail: 60,
    out: '.crawl-output/events.json',
    ingest: false,
    ...over,
  };
}

export function textRes(
  body: string,
  status = 200,
  headers: Record<string, string> = {}
): Response {
  return new Response(body, { status, headers });
}

/** 시계와 sleep을 함께 움직이는 가짜 시간 */
export function fakeClock() {
  let t = 1_000_000;
  const sleeps: number[] = [];
  return {
    sleeps,
    now: () => t,
    sleep: async (ms: number) => {
      sleeps.push(ms);
      t += ms;
    },
  };
}

export type Route = (url: URL, init: RequestInit | undefined) => Response;

/** URL 문자열 -> 응답 라우팅 fetch. 매칭 실패 시 404. 호출 URL을 기록한다. */
export function routedFetch(routes: Record<string, string | Route>) {
  const calls: { url: string; init: RequestInit | undefined }[] = [];
  const fetchImpl = (async (
    input: string | URL | Request,
    init?: RequestInit
  ) => {
    const url = String(input);
    calls.push({ url, init });
    const r = routes[url];
    if (r === undefined) return textRes('not found', 404);
    return typeof r === 'string' ? textRes(r) : r(new URL(url), init);
  }) as typeof fetch;
  return { fetchImpl, calls };
}
