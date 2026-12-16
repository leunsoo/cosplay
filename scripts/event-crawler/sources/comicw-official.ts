import { COMICW_BASE, COMICW_MAIN_URL } from '../config.ts';
import { isDomesticRegion, regionFromVenue } from '../region.ts';
import { CrawledEventSchema, type CrawledEvent } from '../schema.ts';
import type { SourceAdapter, SourceResult } from '../types.ts';

const TABLE_RE =
  /<table\b[^>]*\bid=["']comic-info-table["'][^>]*>([\s\S]*?)<\/table>/i;
const ROW_RE = /<tr\b([^>]*)>([\s\S]*?)<\/tr>/gi;
const EVENT_HREF_RE = /href=["'](?:https?:\/\/comicw\.net)?\/e\/(\d+)\/?["']/i;
const DATE_RE = /\d{4}-\d{2}-\d{2}/g;

function decode(s: string): string {
  return s
    .replace(/&amp;/g, '&')
    .replace(/&lt;/g, '<')
    .replace(/&gt;/g, '>')
    .replace(/&quot;/g, '"')
    .replace(/&#0?39;/g, "'")
    .replace(/&nbsp;/g, ' ');
}

function text(html: string): string {
  return decode(html.replace(/<[^>]*>/g, ''))
    .replace(/\s+/g, ' ')
    .trim();
}

function spanInner(html: string, className: string): string | undefined {
  const re = new RegExp(
    `<span\\b[^>]*class=["'][^"']*\\b${className}\\b[^"']*["'][^>]*>([\\s\\S]*?)</span>`,
    'i'
  );
  return re.exec(html)?.[1];
}

/**
 * 모바일 span이 없을 때의 대체 경로: span.event-place-desktop부터 그 칸(</th>) 끝까지 자른 뒤
 * "장소 :" 라벨 span을 지운다. (지연 매칭으로 안쪽 라벨의 </span>에서 멈추는 문제 방지)
 */
function desktopPlace(rowBody: string): string {
  const cell =
    /<span\b[^>]*class=["'][^"']*\bevent-place-desktop\b[^"']*["'][^>]*>([\s\S]*?)<\/th>/i.exec(
      rowBody
    )?.[1] ?? '';
  return cell.replace(
    /<span\b[^>]*class=["'][^"']*\bevent-place\b[^"']*["'][^>]*>[\s\S]*?<\/span>/i,
    ''
  );
}

/**
 * 메인 페이지 table#comic-info-table에서 코믹월드 자체 행사를 파싱한다.
 * `tr.fare-info` 행이 행사이고, 바로 다음 행의 td.fare-btn 링크(/e/{n})에서 id를 얻는다.
 * 테이블이 없으면 throw(구조 변경). 링크 없음/날짜 오류 등은 invalid로 센다.
 */
export function parseComicwOfficial(
  html: string,
  collectedAt: string
): { events: CrawledEvent[]; fetched: number; invalid: number } {
  const table = TABLE_RE.exec(html);
  if (!table) {
    throw new Error('table#comic-info-table not found — structure changed?');
  }
  const rows = [...(table[1] ?? '').matchAll(ROW_RE)].map((m) => ({
    attrs: m[1] ?? '',
    body: m[2] ?? '',
  }));

  const events: CrawledEvent[] = [];
  let fetched = 0;
  let invalid = 0;
  rows.forEach((row, i) => {
    if (!/\bfare-info\b/.test(row.attrs)) return;
    fetched++;

    const title = text(spanInner(row.body, 'event-title') ?? '');
    const id = EVENT_HREF_RE.exec(rows[i + 1]?.body ?? '')?.[1];
    if (!id) {
      invalid++;
      return;
    }

    const dateCell = /<th\b[^>]*event-date-cell[^>]*>([\s\S]*?)<\/th>/i.exec(
      row.body
    )?.[1];
    const dates = (dateCell ?? '').match(DATE_RE) ?? [];
    const startDate = dates[0] ?? '';
    const endDate = dates[1] ?? startDate;

    const venue = text(
      spanInner(dateCell ?? '', 'event-place-mobile') ?? desktopPlace(row.body)
    );
    const region = regionFromVenue(venue);
    const url = `${COMICW_BASE}/e/${id}`;

    const parsed = CrawledEventSchema.safeParse({
      source: 'comicw-official',
      sourceEventId: id,
      sourceUrl: url,
      officialUrl: url,
      title,
      startDate,
      endDate,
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
  });
  return { events, fetched, invalid };
}

export function createComicwOfficialAdapter(): SourceAdapter {
  return {
    id: 'comicw-official',
    primary: true,
    async run({ http, now }): Promise<SourceResult> {
      const res = await http.get(COMICW_MAIN_URL);
      return parseComicwOfficial(res.text, now.toISOString());
    },
  };
}
