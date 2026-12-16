// 손으로 만든 최소 fixture (실제 사이트 페이지 전체가 아님)

export const COMICW_EVENTS = [
  {
    id: 421,
    title: '코믹월드 WINTER 2026',
    start: '2026-12-12',
    end: '2026-12-13',
    category: '종합이벤트',
    region: '경기도',
    place: '일산 킨텍스 제1전시장',
    url: '/c/421',
  },
  {
    id: 430,
    title: '코믹월드 SPRING 2027',
    start: '2027-03-06',
    end: '2027-03-07',
    category: '종합이벤트',
    region: '경기도',
    place: '일산 킨텍스 제1전시장',
    url: '/c/430',
  },
  {
    id: 431,
    title: '러브라이브 온리전',
    start: '2027-01-10',
    end: '2027-01-10',
    category: '온리전',
    region: '서울',
    place: '-',
    url: '/c/431',
  },
  {
    id: 432,
    title: '서브컬처 전시회',
    start: '2027-02-01',
    end: '2027-02-03',
    category: '전시·체험',
    region: '부산광역시',
    place: '벡스코',
    url: '/c/432',
  },
  {
    id: 433,
    title: '코스프레 전시',
    start: '2027-02-10',
    end: '2027-02-11',
    category: '전시·체험',
    region: '부산광역시',
    place: '벡스코',
    url: '/c/433',
  },
  {
    id: 434,
    title: '코믹월드 도쿄',
    start: '2027-04-01',
    end: '2027-04-02',
    category: '종합이벤트',
    region: '도쿄',
    place: '-',
    url: '/c/434',
  },
  {
    id: 435,
    title: '온라인 페스타',
    start: '2027-05-01',
    end: '2027-05-02',
    category: '온라인',
    region: '온라인',
    place: '-',
    url: '/c/435',
  },
];

export function comicwListHtml(events: unknown[] = COMICW_EVENTS): string {
  // 실제 페이지처럼 슬래시를 \/ 로 이스케이프한다.
  const json = JSON.stringify({
    events,
    today: '2026-12-16',
    category: '',
    syncUrl: 'https://comicw.net/sync',
  }).replace(/\//g, '\\/');
  return `<html><body><script type="application/json" id="cwcal-data">${json}</script></body></html>`;
}

export const COMICW_DETAIL_HTML = `<html><body>
<dl class="cw-detail-facts">
 <div><dt>분야</dt><dd>동인행사</dd></div>
 <div><dt>지역</dt><dd>경기도</dd></div>
 <div><dt>일정</dt><dd>2027-03-06 ~ 2027-03-07</dd></div>
 <div><dt>장소</dt><dd>일산 킨텍스 제1전시장</dd></div>
 <div><dt>키워드</dt><dd>코믹월드, 만화,애니메이션,동인행사,코스프레</dd></div>
</dl></body></html>`;

export const COMICW_DETAIL_NO_COSPLAY_HTML = `<dl class="cw-detail-facts">
 <div><dt>분야</dt><dd>전시</dd></div>
 <div><dt>키워드</dt><dd>전시, 굿즈</dd></div>
</dl>`;

export const SUBFES_SITEMAP_XML = `<?xml version="1.0" encoding="UTF-8"?>
<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">
<url><loc>https://subfes.com/events</loc></url>
<url><loc>https://subfes.com/events/84</loc></url>
<url><loc>https://subfes.com/events/7</loc></url>
<url><loc>https://subfes.com/events/91</loc></url>
<url><loc>https://subfes.com/guides/how-to</loc></url>
<url><loc>https://subfes.com/events/84/booths</loc></url>
<url><loc>https://subfes.com/events/abc</loc></url>
</urlset>`;

export const SUBFES_DESCRIPTION = 'SECRET-DESCRIPTION-TEXT-DO-NOT-STORE';

export function subfesEventHtml(
  overrides: Record<string, unknown> = {}
): string {
  const ld = {
    '@context': 'https://schema.org',
    '@type': 'Event',
    name: 'AGF KOREA 2027',
    startDate: '2027-12-04',
    endDate: '2027-12-06',
    description: SUBFES_DESCRIPTION,
    url: 'https://subfes.com/events/84',
    inLanguage: 'ko-KR',
    image: ['https://www.agfkorea.com/poster.jpg'],
    organizer: {
      '@type': 'Organization',
      name: '애니플러스·대원미디어',
      url: 'https://www.agfkorea.com/event?idx=1',
    },
    eventStatus: 'https://schema.org/EventScheduled',
    location: {
      '@type': 'Place',
      name: 'KINTEX 제1전시장 1~5홀',
      address: {
        '@type': 'PostalAddress',
        addressRegion: '경기도',
        addressLocality: '고양시',
        streetAddress: '일산서구 킨텍스로 217-60',
        addressCountry: 'KR',
      },
      geo: {
        '@type': 'GeoCoordinates',
        latitude: 37.6691579,
        longitude: 126.7455958,
      },
    },
    ...overrides,
  };
  const other = { '@context': 'https://schema.org', '@type': 'BreadcrumbList' };
  return `<html><head>
<script type="application/ld+json">${JSON.stringify(other)}</script>
<script type="application/ld+json">${JSON.stringify(ld)}</script>
</head></html>`;
}

export const ROBOTS_COMICW = `User-agent: *\nDisallow: /bbs/new.php\nDisallow: /my/\n`;
export const ROBOTS_SUBFES = `User-agent: *\nAllow: /\nDisallow: /admin\nDisallow: /events/*/booths?\n`;

// comicw.net 메인 table#comic-info-table 최소 fixture (실측 행 구조를 손으로 축약)
function officialRow(o: {
  title: string;
  dates: string;
  place: string;
  href?: string;
  noMobilePlace?: boolean;
}): string {
  const mobile = o.noMobilePlace
    ? ''
    : `<span class="event-place-mobile">${o.place}</span>`;
  return `<tr class="fare-info"><th><span class="end no">진행중</span><span class="event-title">${o.title}</span></th><th class="event-theme"><span class="event-tag">#태그</span></th><th class="mobile-align event-date-cell"><span class="event-date">기간 : </span>${o.dates}${mobile}</th><th class="mobile-align"><span class="event-place-desktop"><span class="event-place">장소 : </span>${o.place}</span></th></tr>
<tr><td class="fare-btn">${o.href ? `<a href="${o.href}">부스 신청</a>` : ''}</td></tr>`;
}

export const COMICW_OFFICIAL_ROWS = {
  ok1: officialRow({
    title: '코믹월드 341 일산',
    dates:
      '2027-01-09 <span class="mobile-display mobile"></span><span class="mobile-display">~</span> 2027-01-10',
    place: '일산 킨텍스',
    href: 'https://comicw.net/e/341',
  }),
  ok2: officialRow({
    title: '코믹월드 342 부산',
    dates: '2027-02-06 <span class="mobile-display">~</span> 2027-02-07',
    place: '부산 벡스코',
    href: 'https://comicw.net/e/342',
  }),
  noLink: officialRow({
    title: '링크 없는 행사',
    dates: '2027-03-06 <span class="mobile-display">~</span> 2027-03-07',
    place: '서울 세텍',
  }),
  noMobilePlace: officialRow({
    title: '코믹월드 345 청주',
    dates: '2027-04-24 <span class="mobile-display">~</span> 2027-04-25',
    place: '청주 오스코',
    href: 'https://comicw.net/e/345',
    noMobilePlace: true,
  }),
  badDate: officialRow({
    title: '날짜 오류 행사',
    dates: '2027-13-40 <span class="mobile-display">~</span> 2027-13-41',
    place: '서울 코엑스',
    href: 'https://comicw.net/e/344',
  }),
};

export function comicwMainHtml(rows: string[]): string {
  return `<html><body><table id="comic-info-table"><tbody>${rows.join('\n')}</tbody></table></body></html>`;
}
