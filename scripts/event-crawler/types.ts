import type { CrawledEvent } from './schema.ts';
import type { HttpClient } from './http/client.ts';

export type SourceId = 'comicw' | 'comicw-official' | 'subfes' | 'tourapi';

export interface CrawlOptions {
  sources: SourceId[];
  includePast: boolean;
  includeOverseas: boolean;
  includeUnrelated: boolean;
  enrichDetail: boolean;
  /** 소스별 상세 요청 상한 */
  maxDetail: number;
  out: string;
  ingest: boolean;
}

export interface SourceContext {
  http: HttpClient;
  options: CrawlOptions;
  now: Date;
}

export interface SourceResult {
  events: CrawledEvent[];
  /** 원시(raw) 이벤트 수. 0이면 구조 변경으로 간주해 failed 처리한다. */
  fetched: number;
  /** 스키마 검증 실패 등으로 버린 레코드 수 */
  invalid: number;
  warnings?: string[];
}

/** 새 소스를 추가하려면 이 인터페이스를 구현해 pipeline/run.ts 레지스트리에 등록한다. */
export interface SourceAdapter {
  id: SourceId;
  /** 주 소스. 선택된 주 소스가 모두 failed일 때만 exit 1(하나라도 ok면 나머지 failed는 경고) */
  primary: boolean;
  run(ctx: SourceContext): Promise<SourceResult>;
}

export interface SourceReport {
  source: SourceId;
  status: 'ok' | 'skipped' | 'failed';
  fetched: number;
  invalid: number;
  /** 필터 통과 후 records 수 */
  kept: number;
  error?: string;
  warnings?: string[];
}

export interface CrawlReport {
  sources: SourceReport[];
  warnings: string[];
}
