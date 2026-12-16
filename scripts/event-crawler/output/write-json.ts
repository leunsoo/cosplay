import { mkdir, writeFile } from 'node:fs/promises';
import { dirname } from 'node:path';
import type { CrawlResult } from '../pipeline/run.ts';

export type OutputFile = Pick<
  CrawlResult,
  'generatedAt' | 'report' | 'records' | 'events'
>;

export async function writeOutput(
  path: string,
  result: CrawlResult
): Promise<void> {
  const body: OutputFile = {
    generatedAt: result.generatedAt,
    report: result.report,
    records: result.records,
    events: result.events,
  };
  await mkdir(dirname(path), { recursive: true });
  await writeFile(path, `${JSON.stringify(body, null, 2)}\n`, 'utf8');
}
