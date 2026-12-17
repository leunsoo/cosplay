// @vitest-environment node
import { mkdtemp, readFile, rm } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { parseCliArgs, runCli } from '../cli.ts';
import { createHttpClient } from '../http/client.ts';
import {
  reportAnnotations,
  reportToMarkdown,
  writeStepSummary,
} from '../output/report.ts';
import { createDefaultAdapters, runCrawl } from '../pipeline/run.ts';
import { CrawledEventSchema, MergedEventSchema } from '../schema.ts';
import {
  COMICW_OFFICIAL_ROWS,
  comicwListHtml,
  comicwFairInfoJson,
  ROBOTS_COMICW,
  ROBOTS_SUBFES,
  SUBFES_SITEMAP_XML,
  subfesEventHtml,
} from '../__fixtures__/fixtures.ts';
import { fakeClock, NOW, opts, routedFetch, textRes } from './helpers.ts';

const okRoutes = {
  'https://comicw.net/robots.txt': ROBOTS_COMICW,
  'https://comicw.net/d/ajax.main.php': comicwFairInfoJson([
    COMICW_OFFICIAL_ROWS.ok1,
  ]),
  'https://comicw.net/c/8': comicwListHtml(),
  'https://subfes.com/robots.txt': ROBOTS_SUBFES,
  'https://subfes.com/sitemap.xml': SUBFES_SITEMAP_XML,
  'https://subfes.com/events/84': subfesEventHtml(),
  'https://subfes.com/events/91': subfesEventHtml({ name: '서브 코스프레전' }),
  'https://subfes.com/events/7': subfesEventHtml({ name: '다른 행사' }),
};

function crawl(routes: Parameters<typeof routedFetch>[0], over = {}) {
  const clock = fakeClock();
  const { fetchImpl, calls } = routedFetch(routes);
  const http = createHttpClient({
    fetchImpl,
    now: clock.now,
    sleep: clock.sleep,
  });
  return {
    calls,
    result: runCrawl({
      adapters: createDefaultAdapters(),
      http,
      options: opts(over),
      now: NOW,
    }),
  };
}

describe('runCrawl', () => {
  it('정상: records(병합 전)와 events(병합 뷰), report ok', async () => {
    const { result } = crawl(okRoutes);
    const r = await result;
    expect(r.exitCode).toBe(0);
    expect(r.report.sources.map((s) => [s.source, s.status])).toEqual([
      ['comicw', 'ok'],
      ['comicw-official', 'ok'],
      ['subfes', 'ok'],
    ]);
    // comicw: 421(과거), 432(무관), 434/435(해외) 제외 -> 430,431,433
    expect(
      r.records.filter((e) => e.source === 'comicw').map((e) => e.sourceEventId)
    ).toEqual(['430', '431', '433']);
    for (const rec of r.records)
      expect(CrawledEventSchema.safeParse(rec).success).toBe(true);
    for (const e of r.events) {
      expect(MergedEventSchema.safeParse(e).success).toBe(true);
      expect(e.sourceUrl).toBeTruthy();
      expect(e.sourceUrls.length).toBeGreaterThan(0);
    }
    expect(r.events.length).toBeLessThanOrEqual(r.records.length);
  });

  it('보조 소스(subfes)만 failed면 exit 0 + 경고, comicw 결과는 유지', async () => {
    const { result } = crawl({
      ...okRoutes,
      'https://subfes.com/sitemap.xml': () => textRes('', 500),
    });
    const r = await result;
    expect(r.exitCode).toBe(0);
    expect(r.report.sources.find((s) => s.source === 'subfes')?.status).toBe(
      'failed'
    );
    expect(r.report.sources.find((s) => s.source === 'comicw')?.status).toBe(
      'ok'
    );
    expect(r.report.warnings.length).toBe(1);
    expect(r.records.length).toBeGreaterThan(0);
  });

  it('주 소스(comicw)가 failed면 exit 1, subfes는 계속 수집', async () => {
    const { result } = crawl({
      ...okRoutes,
      'https://comicw.net/c/8': '<html>changed</html>',
      'https://comicw.net/d/ajax.main.php': '<html>changed</html>',
    });
    const r = await result;
    expect(r.exitCode).toBe(1);
    expect(r.report.sources[0]).toMatchObject({
      source: 'comicw',
      status: 'failed',
    });
    expect(r.report.sources[2]?.status).toBe('ok');
    expect(r.records.some((e) => e.source === 'subfes')).toBe(true);
  });

  it('원시 이벤트 0건이면 failed("0 events")', async () => {
    const { result } = crawl({
      ...okRoutes,
      'https://comicw.net/c/8': comicwListHtml([]),
      'https://comicw.net/d/ajax.main.php': comicwFairInfoJson([]),
    });
    const r = await result;
    expect(r.report.sources[0]).toMatchObject({
      status: 'failed',
      error: expect.stringContaining('0 events'),
    });
    expect(r.exitCode).toBe(1);
  });

  it('adapter가 throw해도 프로세스가 죽지 않고 나머지 결과가 남는다', async () => {
    const clock = fakeClock();
    const { fetchImpl } = routedFetch(okRoutes);
    const http = createHttpClient({
      fetchImpl,
      now: clock.now,
      sleep: clock.sleep,
    });
    const [comicw, , subfes] = createDefaultAdapters();
    const boom = {
      ...subfes!,
      run: async () => {
        throw new Error('boom');
      },
    };
    const r = await runCrawl({
      adapters: [comicw!, boom],
      http,
      options: opts(),
      now: NOW,
    });
    expect(r.report.sources.map((s) => s.status)).toEqual(['ok', 'failed']);
    expect(r.exitCode).toBe(0);
  });

  it('전 소스 failed면 exit 1', async () => {
    const { result } = crawl({});
    const r = await result;
    expect(r.report.sources.every((s) => s.status === 'failed')).toBe(true);
    expect(r.exitCode).toBe(1);
  });

  it('--sources로 선택한 소스만 실행', async () => {
    const { result, calls } = crawl(okRoutes, { sources: ['subfes'] });
    await result;
    expect(calls.some((c) => c.url.includes('comicw.net'))).toBe(false);
  });
});

describe('report', () => {
  it('마크다운 표, 주석, GITHUB_STEP_SUMMARY append', async () => {
    const dir = await mkdtemp(join(tmpdir(), 'crawler-sum-'));
    try {
      const report = {
        sources: [
          {
            source: 'comicw' as const,
            status: 'ok' as const,
            fetched: 3,
            invalid: 0,
            kept: 2,
          },
          {
            source: 'subfes' as const,
            status: 'failed' as const,
            fetched: 0,
            invalid: 0,
            kept: 0,
            error: 'a|b\nc',
          },
        ],
        warnings: ['secondary source subfes failed'],
      };
      const md = reportToMarkdown(report);
      expect(md).toContain('| comicw | ok | 3 | 0 | 2 |');
      expect(md).toContain('a\\|b');
      const ann = reportAnnotations(report);
      expect(ann[0]).toMatch(/^::error::subfes failed/);
      expect(ann[0]).not.toContain('\n');
      expect(ann[1]).toMatch(/^::warning::/);
      const file = join(dir, 'summary.md');
      await writeStepSummary(report, { GITHUB_STEP_SUMMARY: file });
      await writeStepSummary(report, { GITHUB_STEP_SUMMARY: file });
      expect(
        ((await readFile(file, 'utf8')).match(/Event crawler report/g) ?? [])
          .length
      ).toBe(2);
      await writeStepSummary(report, {}); // 환경변수 없으면 no-op
    } finally {
      await rm(dir, { recursive: true, force: true });
    }
  });
});

describe('cli', () => {
  let dir: string;
  beforeEach(async () => {
    dir = await mkdtemp(join(tmpdir(), 'crawler-cli-'));
  });
  afterEach(async () => {
    await rm(dir, { recursive: true, force: true });
  });

  function run(
    args: string[],
    env: Record<string, string | undefined> = {},
    routes: Parameters<typeof routedFetch>[0] = okRoutes
  ) {
    const clock = fakeClock();
    const base = routedFetch(routes);
    const posts: { url: string; init: RequestInit }[] = [];
    const fetchImpl = (async (
      input: string | URL | Request,
      init?: RequestInit
    ) => {
      // 수집용 POST(comicw ajax.main.php)는 크롤링이고, 그 외 POST만 ingest로 본다.
      if (init?.method === 'POST' && !String(input).includes('ajax.main.php')) {
        posts.push({ url: String(input), init });
        return textRes('{}', 200);
      }
      return base.fetchImpl(input, init);
    }) as typeof fetch;
    const out: string[] = [];
    const err: string[] = [];
    const code = runCli(args, {
      env,
      fetchImpl,
      now: () => NOW,
      sleep: clock.sleep,
      log: (l) => out.push(l),
      error: (l) => err.push(l),
    });
    return { code, posts, out, err };
  }

  it('--help와 잘못된 옵션/소스', async () => {
    const h = run(['--help']);
    expect(await h.code).toBe(0);
    expect(h.out.join('\n')).toContain('Usage');
    expect(await run(['--bogus']).code).toBe(2);
    expect(await run(['--sources=tourapi']).code).toBe(2);
    expect(await run(['--max-detail=-1']).code).toBe(2);
    expect(
      parseCliArgs(['--sources=subfes', '--max-detail=5']).options
    ).toMatchObject({
      sources: ['subfes'],
      maxDetail: 5,
    });
  });

  it('기본 실행은 POST 없이 {generatedAt, report, records, events} 파일만 쓴다', async () => {
    const outPath = join(dir, 'nested', 'events.json');
    const r = run([`--out=${outPath}`]);
    expect(await r.code).toBe(0);
    expect(r.posts.length).toBe(0);
    const json = JSON.parse(await readFile(outPath, 'utf8'));
    expect(Object.keys(json)).toEqual([
      'generatedAt',
      'report',
      'records',
      'events',
    ]);
    for (const e of json.events)
      expect(MergedEventSchema.safeParse(e).success).toBe(true);
    for (const e of json.records)
      expect(CrawledEventSchema.safeParse(e).success).toBe(true);
  });

  it('--ingest여도 URL 또는 TOKEN이 없으면 POST 없이 경고', async () => {
    for (const env of [
      {},
      { EVENT_INGEST_URL: 'https://api.test/ingest' },
      { EVENT_INGEST_TOKEN: 't' },
    ]) {
      const r = run([`--out=${join(dir, 'e.json')}`, '--ingest'], env);
      expect(await r.code).toBe(0);
      expect(r.posts.length).toBe(0);
      expect(r.err.join('\n')).toContain('dry-run');
    }
  });

  it('--ingest + 둘 다 있으면 Bearer 헤더로 records(병합 전)를 POST, 토큰은 로그에 없음', async () => {
    const r = run([`--out=${join(dir, 'e.json')}`, '--ingest'], {
      EVENT_INGEST_URL: 'https://api.test/ingest',
      EVENT_INGEST_TOKEN: 'super-secret-token',
    });
    expect(await r.code).toBe(0);
    expect(r.posts.length).toBe(1);
    const post = r.posts[0]!;
    expect(post.url).toBe('https://api.test/ingest');
    const headers = post.init.headers as Record<string, string>;
    expect(headers['authorization']).toBe('Bearer super-secret-token');
    expect(headers['content-type']).toBe('application/json');
    const body = JSON.parse(post.init.body as string);
    expect(Array.isArray(body.records)).toBe(true);
    expect(body.events).toBeUndefined();
    const file = JSON.parse(await readFile(join(dir, 'e.json'), 'utf8'));
    expect(body.records).toEqual(file.records);
    expect([...r.out, ...r.err].join('\n')).not.toContain('super-secret-token');
  });

  it('ingest 실패 시 exit 1이고 토큰이 메시지에 없다', async () => {
    const clock = fakeClock();
    const base = routedFetch(okRoutes);
    const fetchImpl = (async (
      input: string | URL | Request,
      init?: RequestInit
    ) =>
      init?.method === 'POST' && !String(input).includes('ajax.main.php')
        ? textRes('no', 500)
        : base.fetchImpl(input, init)) as typeof fetch;
    const out: string[] = [];
    const code = await runCli([`--out=${join(dir, 'e.json')}`, '--ingest'], {
      env: {
        EVENT_INGEST_URL: 'https://api.test/i',
        EVENT_INGEST_TOKEN: 'tok-xyz',
      },
      fetchImpl,
      now: () => NOW,
      sleep: clock.sleep,
      log: (l) => out.push(l),
      error: (l) => out.push(l),
    });
    expect(code).toBe(1);
    expect(out.join('\n')).not.toContain('tok-xyz');
  });

  it('전 소스 failed면 리포트가 파일에 남고 exit 1', async () => {
    const outPath = join(dir, 'e.json');
    const r = run([`--out=${outPath}`], {}, {});
    expect(await r.code).toBe(1);
    const json = JSON.parse(await readFile(outPath, 'utf8'));
    expect(
      json.report.sources.map((s: { status: string }) => s.status)
    ).toEqual(['failed', 'failed', 'failed']);
    expect(r.out.join('\n')).toContain('::error::');
  });
});
