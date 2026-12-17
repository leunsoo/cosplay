// @vitest-environment node
import { describe, expect, it } from 'vitest';
import { dedupeEvents, normalizeTitle } from '../pipeline/dedupe.ts';
import { filterEvents, todayKst } from '../pipeline/filter.ts';
import { MergedEventSchema, type CrawledEvent } from '../schema.ts';
import { NOW } from './helpers.ts';

function ev(over: Partial<CrawledEvent> = {}): CrawledEvent {
  return {
    source: 'comicw',
    sourceEventId: '1',
    sourceUrl: 'https://comicw.net/c/1',
    title: '코믹월드 SPRING 2027',
    startDate: '2027-03-06',
    endDate: '2027-03-07',
    category: '종합이벤트',
    region: '경기도',
    venue: '',
    isCosplayRelated: true,
    isOverseas: false,
    collectedAt: NOW.toISOString(),
    ...over,
  };
}

const F = {
  includePast: false,
  includeOverseas: false,
  includeUnrelated: false,
};

describe('filter', () => {
  it('KST 기준 오늘 날짜 (UTC 15:00 이후는 다음 날)', () => {
    expect(todayKst(new Date('2026-12-15T14:59:59Z'))).toBe('2026-12-15');
    expect(todayKst(new Date('2026-12-15T15:00:00Z'))).toBe('2026-12-16');
  });

  it('endDate < 오늘 제외, == 오늘 포함, --include-past면 포함', () => {
    const past = ev({
      sourceEventId: 'p',
      startDate: '2026-12-10',
      endDate: '2026-12-15',
    });
    const today = ev({
      sourceEventId: 't',
      startDate: '2026-12-10',
      endDate: '2026-12-16',
    });
    expect(
      filterEvents([past, today], F, NOW).map((e) => e.sourceEventId)
    ).toEqual(['t']);
    expect(
      filterEvents([past, today], { ...F, includePast: true }, NOW).length
    ).toBe(2);
  });

  it('해외·지역 미정·온라인은 기본 제외, --include-overseas면 포함', () => {
    const list = ['도쿄', '지역 미정', '온라인', ''].map((region, i) =>
      ev({ sourceEventId: String(i), region, isOverseas: true })
    );
    expect(
      filterEvents(
        [...list, ev({ sourceEventId: 'kr', region: '서울특별시' })],
        F,
        NOW
      ).map((e) => e.sourceEventId)
    ).toEqual(['kr']);
    expect(
      filterEvents(list, { ...F, includeOverseas: true }, NOW).length
    ).toBe(4);
  });

  it('관련 없는 행사는 --include-unrelated에서만 포함', () => {
    const e = ev({ isCosplayRelated: false });
    expect(filterEvents([e], F, NOW)).toEqual([]);
    expect(
      filterEvents([e], { ...F, includeUnrelated: true }, NOW).length
    ).toBe(1);
  });
});

describe('dedupe', () => {
  it('제목 정규화: NFKC·대소문자·공백·특수문자', () => {
    expect(normalizeTitle('코믹월드　Spring-2027!')).toBe(
      normalizeTitle('코믹월드 SPRING 2027')
    );
    expect(normalizeTitle('ＡＧＦ　ＫＯＲＥＡ')).toBe('agfkorea');
  });

  it('표기만 다른 같은 행사는 1건으로 병합, sourceUrls 보존, comicw > subfes', () => {
    const c = ev({ venue: '', address: undefined });
    const s = ev({
      source: 'subfes',
      sourceEventId: '84',
      sourceUrl: 'https://subfes.com/events/84',
      title: '코믹월드　spring-2027',
      venue: 'KINTEX',
      address: '경기도 고양시',
      region: '경기',
      category: '서브컬처',
      isCosplayRelated: false,
      imageUrl: 'https://img.test/a.jpg',
    });
    const merged = dedupeEvents([s, c]);
    expect(merged.length).toBe(1);
    const m = merged[0]!;
    expect(m.source).toBe('comicw');
    expect(m.title).toBe('코믹월드 SPRING 2027'); // 우선순위
    expect(m.region).toBe('경기도');
    expect(m.venue).toBe('KINTEX'); // 빈 필드 채움
    expect(m.address).toBe('경기도 고양시');
    expect(m.imageUrl).toBe('https://img.test/a.jpg');
    expect(m.isCosplayRelated).toBe(true); // OR
    expect(m.sourceUrls).toEqual([
      'https://comicw.net/c/1',
      'https://subfes.com/events/84',
    ]);
    expect(m.mergeKey).toBe(`${normalizeTitle(c.title)}|2027-03-06`);
    expect(MergedEventSchema.safeParse(m).success).toBe(true);
  });

  it('제목이 같아도 startDate가 다르면 병합하지 않는다', () => {
    const merged = dedupeEvents([
      ev(),
      ev({
        sourceEventId: '2',
        startDate: '2027-09-01',
        endDate: '2027-09-02',
      }),
    ]);
    expect(merged.length).toBe(2);
    expect(merged[0]!.mergeKey).not.toBe(merged[1]!.mergeKey);
  });

  it('입력 순서와 무관하게 결정적', () => {
    const a = ev();
    const b = ev({
      source: 'subfes',
      sourceEventId: '9',
      sourceUrl: 'https://subfes.com/events/9',
    });
    expect(dedupeEvents([a, b])).toEqual(dedupeEvents([b, a]));
  });
});
