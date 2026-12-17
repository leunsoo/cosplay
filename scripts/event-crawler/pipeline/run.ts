import type { HttpClient } from '../http/client.ts';
import { createComicwAdapter } from '../sources/comicw.ts';
import { createComicwOfficialAdapter } from '../sources/comicw-official.ts';
import { createSubfesAdapter } from '../sources/subfes.ts';
import type { CrawledEvent, MergedEvent } from '../schema.ts';
import type {
  CrawlOptions,
  CrawlReport,
  SourceAdapter,
  SourceReport,
} from '../types.ts';
import { dedupeEvents } from './dedupe.ts';
import { filterEvents } from './filter.ts';

/** 소스 레지스트리. 새 소스는 여기에 등록한다(README "소스 추가 방법" 참고). */
export function createDefaultAdapters(): SourceAdapter[] {
  return [
    createComicwAdapter(),
    createComicwOfficialAdapter(),
    createSubfesAdapter(),
  ];
}

export interface CrawlResult {
  generatedAt: string;
  report: CrawlReport;
  /** 병합 전 소스별 레코드(ingest 대상, upsert 키 source+sourceEventId) */
  records: CrawledEvent[];
  /** 사람 검토용 병합 뷰 */
  events: MergedEvent[];
  exitCode: number;
}

export interface RunDeps {
  adapters: SourceAdapter[];
  http: HttpClient;
  options: CrawlOptions;
  now: Date;
}

function errorMessage(e: unknown): string {
  return e instanceof Error ? e.message : String(e);
}

/**
 * 한 소스가 실패해도 나머지를 계속 수집한다.
 * exit code: 선택된 주 소스(comicw, comicw-official)가 모두 failed 또는 전 소스 failed -> 1,
 * 주 소스 중 하나라도 ok면 나머지 failed는 exit 0 + 경고.
 */
export async function runCrawl(deps: RunDeps): Promise<CrawlResult> {
  const { http, options, now } = deps;
  const selected = deps.adapters.filter((a) => options.sources.includes(a.id));
  const reports: SourceReport[] = [];
  const records: CrawledEvent[] = [];
  const warnings: string[] = [];
  let exitCode = 0;

  for (const adapter of selected) {
    const report: SourceReport = {
      source: adapter.id,
      status: 'ok',
      fetched: 0,
      invalid: 0,
      kept: 0,
    };
    try {
      const result = await adapter.run({ http, options, now });
      report.fetched = result.fetched;
      report.invalid = result.invalid;
      if (result.warnings?.length) report.warnings = result.warnings;
      if (result.fetched === 0) {
        throw new Error('0 events — structure changed?');
      }
      // 응답은 왔지만 전부 검증 실패 = 필드명이 바뀐 경우(조용한 0건)도 실패로 드러낸다.
      if (result.events.length === 0 && result.invalid > 0) {
        throw new Error(
          `all ${result.invalid} records invalid — structure changed?`
        );
      }
      const kept = filterEvents(result.events, options, now);
      report.kept = kept.length;
      records.push(...kept);
    } catch (e) {
      report.status = 'failed';
      report.error = errorMessage(e);
    }
    reports.push(report);

    if (report.status === 'failed') {
      warnings.push(
        `${adapter.primary ? 'primary' : 'secondary'} source ${adapter.id} failed: ${report.error ?? ''}`
      );
    }
  }

  // 주 소스가 하나도 ok가 아니면(선택된 주 소스가 모두 failed) exit 1.
  const primaryReports = reports.filter(
    (r) => selected.find((a) => a.id === r.source)?.primary
  );
  if (
    primaryReports.length > 0 &&
    primaryReports.every((r) => r.status === 'failed')
  ) {
    exitCode = 1;
  }

  const allFailed =
    reports.length > 0 && reports.every((r) => r.status === 'failed');
  if (reports.length === 0 || allFailed) exitCode = 1;

  return {
    generatedAt: now.toISOString(),
    report: { sources: reports, warnings },
    records,
    events: dedupeEvents(records),
    exitCode,
  };
}
