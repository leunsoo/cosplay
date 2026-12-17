import { SOURCE_PRIORITY } from '../config.ts';
import type { CrawledEvent, MergedEvent } from '../schema.ts';

export function normalizeTitle(title: string): string {
  return title
    .normalize('NFKC')
    .toLowerCase()
    .replace(/[\s\p{P}\p{S}]/gu, '');
}

/** 병합 힌트용 결정적 키: 정규화 제목 + "|" + startDate */
export function mergeKeyOf(e: Pick<CrawledEvent, 'title' | 'startDate'>) {
  return `${normalizeTitle(e.title)}|${e.startDate}`;
}

function isEmpty(v: unknown): boolean {
  return (
    v === undefined ||
    v === null ||
    v === '' ||
    (Array.isArray(v) && v.length === 0)
  );
}

function priorityOf(e: CrawledEvent): number {
  const i = SOURCE_PRIORITY.indexOf(e.source);
  return i < 0 ? SOURCE_PRIORITY.length : i;
}

/**
 * 사람 검토용 병합 뷰. 같은 mergeKey는 하나로 합치고,
 * 필드 우선순위는 comicw > subfes > tourapi, 빈 필드는 다른 소스 값으로 채운다.
 */
export function dedupeEvents(events: CrawledEvent[]): MergedEvent[] {
  const groups = new Map<string, CrawledEvent[]>();
  for (const e of events) {
    const key = mergeKeyOf(e);
    const g = groups.get(key);
    if (g) g.push(e);
    else groups.set(key, [e]);
  }

  const merged: MergedEvent[] = [];
  for (const [mergeKey, group] of groups) {
    const sorted = [...group].sort((a, b) => priorityOf(a) - priorityOf(b));
    const base: Record<string, unknown> = { ...sorted[0] };
    for (const other of sorted.slice(1)) {
      for (const [k, v] of Object.entries(other)) {
        if (isEmpty(base[k]) && !isEmpty(v)) base[k] = v;
      }
    }
    const sourceUrls = [
      ...new Set(sorted.flatMap((e) => e.sourceUrls ?? [e.sourceUrl])),
    ];
    merged.push({
      ...(base as unknown as CrawledEvent),
      isCosplayRelated: sorted.some((e) => e.isCosplayRelated),
      sourceUrls,
      mergeKey,
    });
  }

  return merged.sort(
    (a, b) =>
      a.startDate.localeCompare(b.startDate) ||
      a.mergeKey.localeCompare(b.mergeKey)
  );
}
