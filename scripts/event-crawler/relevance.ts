import { COSPLAY_CATEGORIES, COSPLAY_KEYWORDS } from './config.ts';

export function titleHasCosplayKeyword(title: string): boolean {
  const lower = title.toLowerCase();
  return COSPLAY_KEYWORDS.some((k) => lower.includes(k));
}

/** 결정 D1: 제목 키워드 OR category가 종합이벤트/온리전 */
export function isCosplayRelatedByRule(
  title: string,
  category?: string | null
): boolean {
  return (
    titleHasCosplayKeyword(title) ||
    (category != null && COSPLAY_CATEGORIES.includes(category.trim()))
  );
}
