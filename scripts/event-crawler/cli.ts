import { parseArgs } from 'node:util';
import {
  DEFAULT_MAX_DETAIL,
  DEFAULT_OUT,
  IMPLEMENTED_SOURCES,
} from './config.ts';
import { createHttpClient } from './http/client.ts';
import { ingestRecords } from './output/ingest.ts';
import {
  reportAnnotations,
  reportToMarkdown,
  writeStepSummary,
} from './output/report.ts';
import { writeOutput } from './output/write-json.ts';
import { createDefaultAdapters, runCrawl } from './pipeline/run.ts';
import type { CrawlOptions, SourceAdapter, SourceId } from './types.ts';

export const USAGE = `Usage: node scripts/event-crawler/main.ts [options]

Options:
  --sources=comicw,comicw-official,subfes
                            수집할 소스 (기본: ${IMPLEMENTED_SOURCES.join(',')})
  --include-past            종료된 행사도 포함
  --include-overseas        해외/온라인/지역 미정 행사도 포함
  --include-unrelated       코스프레 관련성 판정이 false인 행사도 포함
  --enrich-detail           comicw 상세 페이지로 키워드 보강
  --max-detail=N            소스별 상세 요청 상한 (기본 ${DEFAULT_MAX_DETAIL})
  --out=<path>              출력 JSON 경로 (기본 ${DEFAULT_OUT})
  --ingest                  EVENT_INGEST_URL/EVENT_INGEST_TOKEN이 있으면 records를 POST
  -h, --help                도움말

기본 실행은 dry-run이며 JSON 파일만 씁니다.
`;

export class CliError extends Error {}

export function parseCliArgs(argv: string[]): {
  options: CrawlOptions;
  help: boolean;
} {
  let values;
  try {
    ({ values } = parseArgs({
      args: argv,
      strict: true,
      allowPositionals: false,
      options: {
        sources: { type: 'string' },
        'include-past': { type: 'boolean' },
        'include-overseas': { type: 'boolean' },
        'include-unrelated': { type: 'boolean' },
        'enrich-detail': { type: 'boolean' },
        'max-detail': { type: 'string' },
        out: { type: 'string' },
        ingest: { type: 'boolean' },
        help: { type: 'boolean', short: 'h' },
      },
    }));
  } catch (e) {
    throw new CliError(e instanceof Error ? e.message : String(e));
  }

  let sources: SourceId[] = [...IMPLEMENTED_SOURCES];
  if (values.sources !== undefined) {
    const requested = values.sources
      .split(',')
      .map((s) => s.trim())
      .filter(Boolean);
    const unknown = requested.filter(
      (s) => !(IMPLEMENTED_SOURCES as string[]).includes(s)
    );
    if (unknown.length > 0 || requested.length === 0) {
      throw new CliError(
        `unsupported source(s): ${unknown.join(',') || '(empty)'} (available: ${IMPLEMENTED_SOURCES.join(',')})`
      );
    }
    sources = [...new Set(requested)] as SourceId[];
  }

  let maxDetail = DEFAULT_MAX_DETAIL;
  if (values['max-detail'] !== undefined) {
    const n = Number(values['max-detail']);
    if (!Number.isInteger(n) || n < 0) {
      throw new CliError('--max-detail must be a non-negative integer');
    }
    maxDetail = n;
  }

  return {
    help: values.help === true,
    options: {
      sources,
      includePast: values['include-past'] === true,
      includeOverseas: values['include-overseas'] === true,
      includeUnrelated: values['include-unrelated'] === true,
      enrichDetail: values['enrich-detail'] === true,
      maxDetail,
      out: values.out ?? DEFAULT_OUT,
      ingest: values.ingest === true,
    },
  };
}

export interface CliDeps {
  env: Record<string, string | undefined>;
  fetchImpl?: typeof fetch;
  now?: () => Date;
  sleep?: (ms: number) => Promise<void>;
  adapters?: SourceAdapter[];
  log?: (line: string) => void;
  error?: (line: string) => void;
}

/** 종료 코드를 반환한다(0 성공, 1 수집 실패, 2 사용법 오류). */
export async function runCli(argv: string[], deps: CliDeps): Promise<number> {
  const log = deps.log ?? ((l) => console.log(l));
  const error = deps.error ?? ((l) => console.error(l));

  let parsed;
  try {
    parsed = parseCliArgs(argv);
  } catch (e) {
    error(`error: ${e instanceof Error ? e.message : String(e)}`);
    error(USAGE);
    return 2;
  }
  if (parsed.help) {
    log(USAGE);
    return 0;
  }
  const { options } = parsed;
  const now = (deps.now ?? (() => new Date()))();

  const http = createHttpClient({
    fetchImpl: deps.fetchImpl,
    sleep: deps.sleep,
  });
  const result = await runCrawl({
    adapters: deps.adapters ?? createDefaultAdapters(),
    http,
    options,
    now,
  });

  log(reportToMarkdown(result.report));
  for (const line of reportAnnotations(result.report)) log(line);
  try {
    await writeStepSummary(result.report, deps.env);
  } catch (e) {
    error(`warning: could not write step summary: ${String(e)}`);
  }

  await writeOutput(options.out, result);
  log(
    `wrote ${options.out} (records=${result.records.length}, events=${result.events.length})`
  );

  let exitCode = result.exitCode;
  if (options.ingest) {
    const url = deps.env['EVENT_INGEST_URL'];
    const token = deps.env['EVENT_INGEST_TOKEN'];
    if (!url || !token) {
      error(
        'warning: --ingest requires EVENT_INGEST_URL and EVENT_INGEST_TOKEN; running as dry-run (no POST)'
      );
    } else if (result.records.length === 0) {
      error('warning: no records to ingest; skipping POST');
    } else {
      try {
        const res = await ingestRecords({
          url,
          token,
          generatedAt: result.generatedAt,
          records: result.records,
          fetchImpl: deps.fetchImpl,
        });
        log(`ingested ${result.records.length} records (HTTP ${res.status})`);
      } catch (e) {
        error(
          `error: ${(e instanceof Error ? e.message : String(e)).split(token).join('***')}`
        );
        exitCode = 1;
      }
    }
  }
  return exitCode;
}
