import { z } from 'zod';
import { COMICW_BASE, COMICW_LIST_URL } from '../config.ts';
import { RobotsDeniedError } from '../http/client.ts';
import { passesScope } from '../pipeline/filter.ts';
import { isCosplayRelatedByRule } from '../relevance.ts';
import { isDomesticRegion, normalizeRegion } from '../region.ts';
import { CrawledEventSchema, type CrawledEvent } from '../schema.ts';
import type { SourceAdapter, SourceResult } from '../types.ts';

const RawEventSchema = z.object({
  id: z.union([z.number(), z.string()]),
  title: z.string(),
  start: z.string(),
  end: z.string().nullish(),
  category: z.string().nullish(),
  region: z.string().nullish(),
  place: z.string().nullish(),
  url: z.string().nullish(),
});

const DATA_SCRIPT_RE =
  /<script\b[^>]*\bid=["']cwcal-data["'][^>]*>([\s\S]*?)<\/script>/i;

/** 목록 HTML의 script#cwcal-data에서 원시 이벤트 배열을 꺼낸다. 구조가 다르면 throw. */
export function extractComicwRawEvents(html: string): unknown[] {
  const m = DATA_SCRIPT_RE.exec(html);
  if (!m) throw new Error('script#cwcal-data not found — structure changed?');
  let data: unknown;
  try {
    data = JSON.parse(m[1] ?? '');
  } catch (e) {
    throw new Error(
      `cwcal-data JSON parse failed: ${e instanceof Error ? e.message : e}`
    );
  }
  const events = (data as { events?: unknown } | null)?.events;
  if (!Array.isArray(events)) {
    throw new Error('cwcal-data.events is not an array — structure changed?');
  }
  return events;
}

export function parseComicwList(
  html: string,
  collectedAt: string
): { events: CrawledEvent[]; fetched: number; invalid: number } {
  const raws = extractComicwRawEvents(html);
  const events: CrawledEvent[] = [];
  let invalid = 0;
  for (const raw of raws) {
    const parsedRaw = RawEventSchema.safeParse(raw);
    if (!parsedRaw.success) {
      invalid++;
      continue;
    }
    const r = parsedRaw.data;
    const id = String(r.id);
    const title = r.title.trim();
    const region = normalizeRegion(r.region);
    const place = (r.place ?? '').trim();
    const category = (r.category ?? '').trim();
    let sourceUrl = `${COMICW_BASE}/c/${id}`;
    if (r.url) {
      try {
        sourceUrl = new URL(r.url, COMICW_BASE).href;
      } catch {
        // 상대 경로 해석 실패 시 /c/{id} 사용
      }
    }
    const candidate = {
      source: 'comicw',
      sourceEventId: id,
      sourceUrl,
      title,
      startDate: r.start.trim(),
      endDate: (r.end ?? '').trim() || r.start.trim(),
      category,
      region,
      venue: place === '-' ? '' : place,
      isCosplayRelated: isCosplayRelatedByRule(title, category),
      isOverseas: !isDomesticRegion(region),
      collectedAt,
    };
    const parsed = CrawledEventSchema.safeParse(candidate);
    if (parsed.success) events.push(parsed.data);
    else invalid++;
  }
  return { events, fetched: raws.length, invalid };
}

function stripTags(s: string): string {
  return s
    .replace(/<[^>]*>/g, '')
    .replace(/&amp;/g, '&')
    .replace(/&lt;/g, '<')
    .replace(/&gt;/g, '>')
    .replace(/&quot;/g, '"')
    .replace(/&#0?39;/g, "'")
    .trim();
}

/** 상세 페이지 dl.cw-detail-facts의 dt/dd 쌍을 { 분야: '...', 키워드: '...' } 로 반환 */
export function parseComicwDetailFacts(html: string): Record<string, string> {
  const dl =
    /<dl\b[^>]*class=["'][^"']*\bcw-detail-facts\b[^"']*["'][^>]*>([\s\S]*?)<\/dl>/i.exec(
      html
    );
  const facts: Record<string, string> = {};
  if (!dl) return facts;
  const pairRe = /<dt[^>]*>([\s\S]*?)<\/dt>\s*<dd[^>]*>([\s\S]*?)<\/dd>/gi;
  for (const m of (dl[1] ?? '').matchAll(pairRe)) {
    facts[stripTags(m[1] ?? '')] = stripTags(m[2] ?? '');
  }
  return facts;
}

export function parseComicwDetail(html: string): {
  keywords: string[];
  hasCosplayKeyword: boolean;
} {
  const facts = parseComicwDetailFacts(html);
  const keywordList = (facts['키워드'] ?? '')
    .split(',')
    .map((s) => s.trim())
    .filter(Boolean);
  const field = (facts['분야'] ?? '').trim();
  const keywords = [...new Set([...(field ? [field] : []), ...keywordList])];
  return {
    keywords,
    hasCosplayKeyword: keywordList.some((k) => k.includes('코스프레')),
  };
}

export function createComicwAdapter(): SourceAdapter {
  return {
    id: 'comicw',
    primary: true,
    async run({ http, options, now }): Promise<SourceResult> {
      const list = await http.get(COMICW_LIST_URL);
      const parsed = parseComicwList(list.text, now.toISOString());
      const warnings: string[] = [];

      if (options.enrichDetail && options.maxDetail > 0) {
        const candidates = parsed.events
          .filter((e) => passesScope(e, options, now))
          .sort(
            (a, b) =>
              a.startDate.localeCompare(b.startDate) ||
              Number(a.sourceEventId) - Number(b.sourceEventId)
          )
          .slice(0, options.maxDetail);

        for (const ev of candidates) {
          try {
            const detail = await http.get(ev.sourceUrl);
            const { keywords, hasCosplayKeyword } = parseComicwDetail(
              detail.text
            );
            if (keywords.length > 0) ev.keywords = keywords;
            // 올리기만 하고 내리지는 않는다.
            if (hasCosplayKeyword) ev.isCosplayRelated = true;
          } catch (e) {
            const reason =
              e instanceof RobotsDeniedError ? 'robots' : 'request failed';
            warnings.push(`detail skipped (${reason}): ${ev.sourceUrl}`);
          }
        }
      }

      return { ...parsed, warnings };
    },
  };
}
