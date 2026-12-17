import { z } from 'zod';
import { SUBFES_BASE, SUBFES_SITEMAP_URL } from '../config.ts';
import { HttpError, RobotsDeniedError } from '../http/client.ts';
import { isCosplayRelatedByRule } from '../relevance.ts';
import {
  isDomesticRegion,
  normalizeRegion,
  regionFromVenue,
} from '../region.ts';
import { CrawledEventSchema, type CrawledEvent } from '../schema.ts';
import type { SourceAdapter, SourceResult } from '../types.ts';

/** sitemap에서 /events/{숫자} URL만 추출한다. */
export function extractSubfesEventUrls(xml: string): string[] {
  const urls = new Set<string>();
  for (const m of xml.matchAll(/<loc>\s*([^<]+?)\s*<\/loc>/gi)) {
    try {
      const u = new URL((m[1] ?? '').trim());
      if (
        u.hostname === 'subfes.com' &&
        /^\/events\/\d+\/?$/.test(u.pathname)
      ) {
        urls.add(`${SUBFES_BASE}${u.pathname.replace(/\/$/, '')}`);
      }
    } catch {
      // 잘못된 URL은 무시
    }
  }
  return [...urls];
}

export function subfesEventId(url: string): number {
  return Number(/\/events\/(\d+)/.exec(url)?.[1] ?? NaN);
}

const NameOrUrl = z.object({
  name: z.string().nullish(),
  url: z.string().nullish(),
});

// description 등 소개글 필드는 일부러 선언하지 않는다(파싱 단계에서 버려짐).
const RawLdEventSchema = z.object({
  name: z.string(),
  startDate: z.string(),
  endDate: z.string().nullish(),
  eventStatus: z.string().nullish(),
  image: z.unknown().optional(),
  organizer: z.union([NameOrUrl, z.array(NameOrUrl)]).nullish(),
  location: z
    .object({
      name: z.string().nullish(),
      address: z
        .union([
          z.string(),
          z.object({
            addressRegion: z.string().nullish(),
            addressLocality: z.string().nullish(),
            streetAddress: z.string().nullish(),
          }),
        ])
        .nullish(),
      geo: z
        .object({
          latitude: z.union([z.number(), z.string()]).nullish(),
          longitude: z.union([z.number(), z.string()]).nullish(),
        })
        .nullish(),
    })
    .nullish(),
});

function typeIsEvent(t: unknown): boolean {
  return t === 'Event' || (Array.isArray(t) && t.includes('Event'));
}

/** 페이지의 모든 application/ld+json에서 @type이 Event인 객체를 찾는다. */
export function extractLdEvents(html: string): unknown[] {
  const found: unknown[] = [];
  const visit = (node: unknown) => {
    if (Array.isArray(node)) return node.forEach(visit);
    if (!node || typeof node !== 'object') return;
    const obj = node as Record<string, unknown>;
    if (typeIsEvent(obj['@type'])) found.push(obj);
    if (obj['@graph']) visit(obj['@graph']);
  };
  const re =
    /<script\b[^>]*type=["']application\/ld\+json["'][^>]*>([\s\S]*?)<\/script>/gi;
  for (const m of html.matchAll(re)) {
    try {
      visit(JSON.parse(m[1] ?? ''));
    } catch {
      // 깨진 JSON-LD 블록은 건너뜀
    }
  }
  return found;
}

function dateOnly(s: string | null | undefined): string {
  const t = (s ?? '').trim();
  return /^\d{4}-\d{2}-\d{2}/.test(t) ? t.slice(0, 10) : t;
}

function firstImage(image: unknown): string | undefined {
  const first = Array.isArray(image) ? image[0] : image;
  if (typeof first === 'string') return first;
  if (first && typeof first === 'object') {
    const url = (first as { url?: unknown }).url;
    if (typeof url === 'string') return url;
  }
  return undefined;
}

function toNumber(v: number | string | null | undefined): number | undefined {
  if (v === null || v === undefined || v === '') return undefined;
  const n = typeof v === 'number' ? v : Number(v);
  return Number.isFinite(n) ? n : undefined;
}

export type LdMapResult =
  | { kind: 'event'; event: CrawledEvent }
  | { kind: 'cancelled' }
  | { kind: 'invalid' };

export function mapLdEvent(
  ld: unknown,
  pageUrl: string,
  collectedAt: string
): LdMapResult {
  const raw = RawLdEventSchema.safeParse(ld);
  if (!raw.success) return { kind: 'invalid' };
  const r = raw.data;
  const statusName = (r.eventStatus ?? '').split('/').pop();
  if (statusName === 'EventCancelled') return { kind: 'cancelled' };

  const addr = r.location?.address;
  const addrObj = typeof addr === 'object' && addr !== null ? addr : undefined;
  const venue = (r.location?.name ?? '').trim();
  const address =
    typeof addr === 'string'
      ? addr.trim()
      : [
          addrObj?.addressRegion,
          addrObj?.addressLocality,
          addrObj?.streetAddress,
        ]
          .map((s) => (s ?? '').trim())
          .filter(Boolean)
          .join(' ');
  // 주소가 없는 행사가 많다(실측 2026-12-17). 그때는 장소명·주소 문자열로 시·도를 추정한다.
  const region =
    normalizeRegion(addrObj?.addressRegion) ||
    regionFromVenue(`${venue} ${address}`);
  const organizer = Array.isArray(r.organizer) ? r.organizer[0] : r.organizer;
  const title = r.name.trim();
  const start = dateOnly(r.startDate);

  const candidate = {
    source: 'subfes',
    sourceEventId: String(subfesEventId(pageUrl)),
    sourceUrl: pageUrl,
    title,
    startDate: start,
    endDate: dateOnly(r.endDate) || start,
    // JSON-LD에 카테고리 정보가 없다.
    category: '서브컬처',
    region,
    venue,
    isCosplayRelated: isCosplayRelatedByRule(title),
    isOverseas: !isDomesticRegion(region),
    collectedAt,
    address: address || undefined,
    lat: toNumber(r.location?.geo?.latitude),
    lng: toNumber(r.location?.geo?.longitude),
    imageUrl: firstImage(r.image),
    officialUrl: organizer?.url ?? undefined,
    organizerName: organizer?.name?.trim() || undefined,
    status:
      statusName === 'EventPostponed' || statusName === 'EventRescheduled'
        ? 'postponed'
        : undefined,
  };
  const parsed = CrawledEventSchema.safeParse(candidate);
  if (parsed.success) return { kind: 'event', event: parsed.data };
  // imageUrl/officialUrl 형식 오류만으로 행사 전체를 버리지 않도록 한 번 더 시도
  const relaxed = CrawledEventSchema.safeParse({
    ...candidate,
    imageUrl: undefined,
    officialUrl: undefined,
  });
  return relaxed.success
    ? { kind: 'event', event: relaxed.data }
    : { kind: 'invalid' };
}

export function createSubfesAdapter(): SourceAdapter {
  return {
    id: 'subfes',
    primary: false,
    async run({ http, options, now }): Promise<SourceResult> {
      const sitemap = await http.get(SUBFES_SITEMAP_URL);
      const urls = extractSubfesEventUrls(sitemap.text)
        .sort((a, b) => subfesEventId(b) - subfesEventId(a))
        .slice(0, Math.max(0, options.maxDetail));

      const events: CrawledEvent[] = [];
      const warnings: string[] = [];
      let fetched = 0;
      let invalid = 0;
      const collectedAt = now.toISOString();

      for (const url of urls) {
        let html: string;
        try {
          html = (await http.get(url)).text;
        } catch (e) {
          invalid++;
          const reason =
            e instanceof RobotsDeniedError
              ? 'robots'
              : e instanceof HttpError && e.status
                ? `HTTP ${e.status}`
                : 'request failed';
          warnings.push(`detail skipped (${reason}): ${url}`);
          continue;
        }
        const lds = extractLdEvents(html);
        if (lds.length === 0) {
          invalid++;
          warnings.push(`no Event JSON-LD: ${url}`);
          continue;
        }
        fetched += lds.length;
        for (const ld of lds) {
          const result = mapLdEvent(ld, url, collectedAt);
          if (result.kind === 'event') events.push(result.event);
          else if (result.kind === 'invalid') invalid++;
        }
      }

      return { events, fetched, invalid, warnings };
    },
  };
}
