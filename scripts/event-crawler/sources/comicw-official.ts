import { z } from 'zod';
import { COMICW_BASE, COMICW_FAIR_INFO_URL } from '../config.ts';
import { isDomesticRegion, regionFromVenue } from '../region.ts';
import { CrawledEventSchema, type CrawledEvent } from '../schema.ts';
import type { SourceAdapter, SourceResult } from '../types.ts';

/**
 * 코믹월드 자체 행사.
 *
 * comicw.net 메인의 '행사정보' 표(table#comic-info-table)는 서버 HTML에서는 비어 있고,
 * 브라우저가 `POST /d/ajax.main.php` (type=comic)로 받은 JSON 배열을 그려 넣는다(2026-12-17 실측).
 * 그래서 HTML 대신 이 공개 조회 엔드포인트의 JSON을 그대로 읽는다.
 */
const RowSchema = z.object({
  title: z.string(),
  place: z.string().nullish(),
  startDate: z.string(),
  endDate: z.string().nullish(),
  submitLink: z.string().nullish(),
  guideLink: z.string().nullish(),
});
const ResponseSchema = z.array(z.unknown());

const EVENT_PATH_RE = /\/e\/(\d+)(?:\/|$)/;
const TITLE_NO_RE = /코믹월드\s*(\d+)/;

/** /e/{n} 링크가 있으면 그 n, 없으면(접수 전 행사) 제목의 회차 번호. */
function eventNo(row: z.infer<typeof RowSchema>): string | undefined {
  for (const link of [row.submitLink, row.guideLink]) {
    const m = EVENT_PATH_RE.exec(link ?? '');
    if (m) return m[1];
  }
  return TITLE_NO_RE.exec(row.title)?.[1];
}

export function parseComicwOfficial(
  body: string,
  collectedAt: string
): { events: CrawledEvent[]; fetched: number; invalid: number } {
  let json: unknown;
  try {
    json = JSON.parse(body);
  } catch {
    throw new Error('ajax.main.php response is not JSON — structure changed?');
  }
  const rows = ResponseSchema.safeParse(json);
  if (!rows.success) {
    throw new Error(
      'ajax.main.php response is not an array — structure changed?'
    );
  }

  const events: CrawledEvent[] = [];
  let invalid = 0;
  for (const item of rows.data) {
    const row = RowSchema.safeParse(item);
    const id = row.success ? eventNo(row.data) : undefined;
    if (!row.success || !id) {
      invalid++;
      continue;
    }
    const r = row.data;
    const venue = (r.place ?? '').trim();
    const region = regionFromVenue(venue);
    const url = `${COMICW_BASE}/e/${id}`;
    const parsed = CrawledEventSchema.safeParse({
      source: 'comicw-official',
      sourceEventId: id,
      sourceUrl: url,
      officialUrl: url,
      title: r.title.trim(),
      startDate: r.startDate.trim(),
      endDate: (r.endDate ?? '').trim() || r.startDate.trim(),
      category: '종합이벤트',
      region,
      venue,
      organizerName: '코믹월드',
      isCosplayRelated: true,
      isOverseas: region !== '' && !isDomesticRegion(region),
      collectedAt,
    });
    if (parsed.success) events.push(parsed.data);
    else invalid++;
  }
  return { events, fetched: rows.data.length, invalid };
}

export function createComicwOfficialAdapter(): SourceAdapter {
  return {
    id: 'comicw-official',
    primary: true,
    async run({ http, now }): Promise<SourceResult> {
      const res = await http.postForm(COMICW_FAIR_INFO_URL, { type: 'comic' });
      return parseComicwOfficial(res.text, now.toISOString());
    },
  };
}
