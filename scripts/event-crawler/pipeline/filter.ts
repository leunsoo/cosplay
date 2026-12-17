import { KST_OFFSET_MS } from '../config.ts';
import { isDomesticRegion } from '../region.ts';
import type { CrawledEvent } from '../schema.ts';
import type { CrawlOptions } from '../types.ts';

type FilterOptions = Pick<
  CrawlOptions,
  'includePast' | 'includeOverseas' | 'includeUnrelated'
>;

/** 오늘 날짜(KST) YYYY-MM-DD */
export function todayKst(now: Date): string {
  return new Date(now.getTime() + KST_OFFSET_MS).toISOString().slice(0, 10);
}

/** 관련성 외 조건(국내·미래)만 판정. 상세 수집 후보 선정에도 쓴다. */
export function passesScope(
  e: Pick<CrawledEvent, 'region' | 'endDate'>,
  options: Pick<CrawlOptions, 'includePast' | 'includeOverseas'>,
  now: Date
): boolean {
  if (!options.includeOverseas && !isDomesticRegion(e.region)) return false;
  if (!options.includePast && e.endDate < todayKst(now)) return false;
  return true;
}

export function filterEvents(
  events: CrawledEvent[],
  options: FilterOptions,
  now: Date
): CrawledEvent[] {
  return events.filter(
    (e) =>
      passesScope(e, options, now) &&
      (options.includeUnrelated || e.isCosplayRelated)
  );
}
