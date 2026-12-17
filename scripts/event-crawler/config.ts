import type { SourceId } from './types.ts';

export const USER_AGENT = 'LLOWA-EventBot/1.0 (+https://www.llowa.kr)';
/** robots.txt 그룹 선택에 쓰는 UA 토큰 */
export const ROBOTS_TOKEN = 'LLOWA-EventBot';

export const MIN_INTERVAL_MS = 1000;
export const MAX_CRAWL_DELAY_MS = 30_000;
export const REQUEST_TIMEOUT_MS = 15_000;
export const MAX_RETRIES = 2;
export const BACKOFF_BASE_MS = 1000;
export const MAX_RETRY_AFTER_MS = 60_000;
export const MAX_REDIRECTS = 5;

export const DEFAULT_MAX_DETAIL = 60;
export const DEFAULT_OUT = '.crawl-output/events.json';

export const COMICW_BASE = 'https://comicw.net';
export const COMICW_MAIN_URL = `${COMICW_BASE}/`;
/** 메인 '행사정보' 표가 브라우저에서 불러오는 공개 조회 엔드포인트(POST type=comic, JSON 배열) */
export const COMICW_FAIR_INFO_URL = `${COMICW_BASE}/d/ajax.main.php`;
export const COMICW_LIST_URL = `${COMICW_BASE}/c/8`;
export const SUBFES_BASE = 'https://subfes.com';
export const SUBFES_SITEMAP_URL = `${SUBFES_BASE}/sitemap.xml`;

/** 제목에 포함되면 코스프레 관련으로 보는 키워드(소문자 비교) */
export const COSPLAY_KEYWORDS = [
  '코스프레',
  '코스',
  'cosplay',
  '코믹월드',
  '코믹',
  '일러스타',
  'agf',
  '동인',
  // 실측(2026-12-17) SUBFES에서 놓친 동인·서브컬처 행사 보완: 디. 페스타, ○○ 온리전, 게임 페스티벌
  '온리전',
  '페스타',
  '페스티벌',
];
/** comicw category 중 기본적으로 관련 행사로 보는 값 */
export const COSPLAY_CATEGORIES = ['종합이벤트', '온리전'];

/** 병합 우선순위(앞이 높음) */
export const SOURCE_PRIORITY: SourceId[] = [
  'comicw-official',
  'comicw',
  'subfes',
  'tourapi',
];
/** 이번 단계에서 구현된 소스 */
export const IMPLEMENTED_SOURCES: SourceId[] = [
  'comicw',
  'comicw-official',
  'subfes',
];

export const KST_OFFSET_MS = 9 * 60 * 60 * 1000;
