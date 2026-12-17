import { appendFile } from 'node:fs/promises';
import type { CrawlReport } from '../types.ts';

export function reportToMarkdown(report: CrawlReport): string {
  const rows = report.sources.map(
    (s) =>
      `| ${s.source} | ${s.status} | ${s.fetched} | ${s.invalid} | ${s.kept} | ${(s.error ?? '').replace(/\|/g, '\\|')} |`
  );
  return [
    '### Event crawler report',
    '',
    '| source | status | fetched | invalid | kept | error |',
    '| --- | --- | --- | --- | --- | --- |',
    ...rows,
    '',
  ].join('\n');
}

/** GitHub Actions 주석 라인(::warning::/::error::) */
export function reportAnnotations(report: CrawlReport): string[] {
  const lines: string[] = [];
  for (const s of report.sources) {
    if (s.status !== 'failed') continue;
    const msg = `${s.source} failed: ${s.error ?? 'unknown'}`.replace(
      /[\r\n]+/g,
      ' '
    );
    lines.push(`::error::${msg}`);
  }
  for (const w of report.warnings) {
    lines.push(`::warning::${w.replace(/[\r\n]+/g, ' ')}`);
  }
  return lines;
}

/** GITHUB_STEP_SUMMARY가 있으면 마크다운 표를 append한다. */
export async function writeStepSummary(
  report: CrawlReport,
  env: Record<string, string | undefined>
): Promise<void> {
  const file = env['GITHUB_STEP_SUMMARY'];
  if (!file) return;
  await appendFile(file, `${reportToMarkdown(report)}\n`, 'utf8');
}
