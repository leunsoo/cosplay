const CANONICAL: Record<string, string[]> = {
  서울특별시: ['서울', '서울시', '서울특별시'],
  부산광역시: ['부산', '부산시', '부산광역시'],
  대구광역시: ['대구', '대구시', '대구광역시'],
  인천광역시: ['인천', '인천시', '인천광역시'],
  광주광역시: ['광주', '광주시', '광주광역시'],
  대전광역시: ['대전', '대전시', '대전광역시'],
  울산광역시: ['울산', '울산시', '울산광역시'],
  세종특별자치시: ['세종', '세종시', '세종특별자치시'],
  경기도: ['경기', '경기도'],
  강원특별자치도: ['강원', '강원도', '강원특별자치도'],
  충청북도: ['충북', '충청북도'],
  충청남도: ['충남', '충청남도'],
  전북특별자치도: ['전북', '전라북도', '전북특별자치도'],
  전라남도: ['전남', '전라남도'],
  경상북도: ['경북', '경상북도'],
  경상남도: ['경남', '경상남도'],
  제주특별자치도: ['제주', '제주도', '제주특별자치도'],
};

const ALIAS = new Map<string, string>();
for (const [canonical, aliases] of Object.entries(CANONICAL)) {
  for (const a of aliases) ALIAS.set(a, canonical);
}

/** 국내 시·도 표기면 정식 명칭으로, 아니면 trim한 원문을 반환한다. */
export function normalizeRegion(raw: string | null | undefined): string {
  const text = (raw ?? '').trim();
  if (!text) return '';
  const direct = ALIAS.get(text);
  if (direct) return direct;
  const first = text.split(/\s+/)[0] ?? '';
  return ALIAS.get(first) ?? text;
}

export function isDomesticRegion(region: string | null | undefined): boolean {
  const text = (region ?? '').trim();
  if (!text) return false;
  return ALIAS.has(text) || ALIAS.has(text.split(/\s+/)[0] ?? '');
}

/**
 * 장소(venue) 키워드 -> 시·도 정식 명칭. 위에서부터 먼저 매칭되는 항목을 쓴다.
 * 표에 없으면 빈 문자열(국내 판단 불가 -> 기본 필터에서 제외)이다.
 */
export const VENUE_REGION_TABLE: ReadonlyArray<readonly [string, string]> = [
  ['킨텍스', '경기도'],
  ['일산', '경기도'],
  ['수원메쎄', '경기도'],
  ['수원', '경기도'],
  ['벡스코', '부산광역시'],
  ['부산', '부산광역시'],
  ['오스코', '충청북도'],
  ['청주', '충청북도'],
  ['세텍', '서울특별시'],
  ['코엑스', '서울특별시'],
  ['aT센터', '서울특별시'],
  ['서울', '서울특별시'],
];

/** 장소 문자열로 시·도를 추정한다. 매핑 표에 없으면 빈 문자열. */
export function regionFromVenue(venue: string | null | undefined): string {
  const text = (venue ?? '').normalize('NFKC').toLowerCase();
  if (!text) return '';
  for (const [keyword, region] of VENUE_REGION_TABLE) {
    if (text.includes(keyword.toLowerCase())) return region;
  }
  return '';
}
