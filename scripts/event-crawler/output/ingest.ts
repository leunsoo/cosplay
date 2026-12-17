import { REQUEST_TIMEOUT_MS } from '../config.ts';
import type { CrawledEvent } from '../schema.ts';

export interface IngestDeps {
  url: string;
  token: string;
  generatedAt: string;
  /** 병합 전 소스별 레코드 */
  records: CrawledEvent[];
  fetchImpl?: typeof fetch;
}

/** 백엔드 수집 API로 records를 POST한다. 토큰은 오류 메시지에 포함하지 않는다. */
export async function ingestRecords(
  deps: IngestDeps
): Promise<{ status: number }> {
  const doFetch = deps.fetchImpl ?? ((...a) => globalThis.fetch(...a));
  const res = await doFetch(deps.url, {
    method: 'POST',
    headers: {
      'content-type': 'application/json',
      authorization: `Bearer ${deps.token}`,
      'user-agent': 'LLOWA-EventBot/1.0 (+https://www.llowa.kr)',
    },
    body: JSON.stringify({
      generatedAt: deps.generatedAt,
      records: deps.records,
    }),
    signal: AbortSignal.timeout(REQUEST_TIMEOUT_MS * 2),
  });
  if (!res.ok) {
    throw new Error(`ingest failed: HTTP ${res.status}`);
  }
  return { status: res.status };
}
