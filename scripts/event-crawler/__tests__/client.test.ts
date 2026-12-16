// @vitest-environment node
import { describe, expect, it, vi } from 'vitest';
import {
  createHttpClient,
  HttpError,
  RobotsDeniedError,
} from '../http/client.ts';
import { USER_AGENT } from '../config.ts';
import { fakeClock, routedFetch, textRes } from './helpers.ts';

const ROBOTS_OK = 'User-agent: *\nDisallow: /secret\n';

function setup(routes: Parameters<typeof routedFetch>[0], extra = {}) {
  const clock = fakeClock();
  const { fetchImpl, calls } = routedFetch(routes);
  const http = createHttpClient({
    fetchImpl,
    now: clock.now,
    sleep: clock.sleep,
    ...extra,
  });
  return { http, calls, clock };
}

describe('http client', () => {
  it('모든 요청(robots 포함)에 UA가 붙는다', async () => {
    const { http, calls } = setup({
      'https://a.test/robots.txt': ROBOTS_OK,
      'https://a.test/x': 'ok',
    });
    const res = await http.get('https://a.test/x');
    expect(res.text).toBe('ok');
    expect(calls.length).toBe(2);
    for (const c of calls) {
      expect((c.init?.headers as Record<string, string>)['user-agent']).toBe(
        USER_AGENT
      );
    }
  });

  it('같은 호스트는 1000ms 이상 간격, 다른 호스트는 서로 지연시키지 않는다', async () => {
    const clock = fakeClock();
    const times: Record<string, number[]> = {};
    const fetchImpl = (async (input: string) => {
      const u = new URL(input);
      (times[u.host] ??= []).push(clock.now());
      return textRes(u.pathname === '/robots.txt' ? '' : 'ok');
    }) as unknown as typeof fetch;
    const http = createHttpClient({
      fetchImpl,
      now: clock.now,
      sleep: clock.sleep,
    });

    await http.get('https://a.test/1');
    await http.get('https://a.test/2');
    const afterA = clock.now();
    await http.get('https://b.test/1'); // a 직후라도 b는 지연 없음
    expect(times['b.test']![0]).toBe(afterA); // b의 첫 요청은 a 때문에 지연되지 않음

    const a = times['a.test']!;
    for (let i = 1; i < a.length; i++) {
      expect(a[i]! - a[i - 1]!).toBeGreaterThanOrEqual(1000);
    }
    expect(a.length).toBe(3); // robots + 2
  });

  it('robots Disallow 경로는 요청하지 않는다', async () => {
    const { http, calls } = setup({
      'https://a.test/robots.txt': ROBOTS_OK,
      'https://a.test/secret/x': 'no',
    });
    await expect(http.get('https://a.test/secret/x')).rejects.toBeInstanceOf(
      RobotsDeniedError
    );
    expect(calls.map((c) => c.url)).toEqual(['https://a.test/robots.txt']);
  });

  it('robots 404 = 전체 허용', async () => {
    const { http } = setup({
      'https://a.test/robots.txt': () => textRes('', 404),
      'https://a.test/secret': 'ok',
    });
    expect((await http.get('https://a.test/secret')).text).toBe('ok');
  });

  it('robots 5xx = 해당 호스트 요청 거부(재시도 후)', async () => {
    const { http, calls } = setup({
      'https://a.test/robots.txt': () => textRes('', 503),
      'https://a.test/x': 'ok',
    });
    await expect(http.get('https://a.test/x')).rejects.toBeInstanceOf(
      RobotsDeniedError
    );
    expect(calls.filter((c) => c.url.endsWith('/x')).length).toBe(0);
    expect(calls.length).toBe(3); // 최초 + 재시도 2회
  });

  it('robots 네트워크 오류 = 거부', async () => {
    const clock = fakeClock();
    const fetchImpl = (async () => {
      throw new Error('ECONNREFUSED');
    }) as unknown as typeof fetch;
    const http = createHttpClient({
      fetchImpl,
      now: clock.now,
      sleep: clock.sleep,
    });
    await expect(http.get('https://a.test/x')).rejects.toBeInstanceOf(
      RobotsDeniedError
    );
  });

  it('Crawl-delay가 있으면 간격 = max(1000, delay*1000), 상한 30초', async () => {
    const clock = fakeClock();
    const { fetchImpl } = routedFetch({
      'https://a.test/robots.txt': 'User-agent: *\nCrawl-delay: 3\n',
      'https://a.test/1': 'ok',
      'https://a.test/2': 'ok',
      'https://b.test/robots.txt': 'User-agent: *\nCrawl-delay: 999\n',
      'https://b.test/1': 'ok',
      'https://b.test/2': 'ok',
    });
    const http = createHttpClient({
      fetchImpl,
      now: clock.now,
      sleep: clock.sleep,
    });
    await http.get('https://a.test/1');
    const t1 = clock.now();
    await http.get('https://a.test/2');
    expect(clock.now() - t1).toBeGreaterThanOrEqual(3000);
    await http.get('https://b.test/1');
    const t2 = clock.now();
    await http.get('https://b.test/2');
    expect(clock.now() - t2).toBe(30_000);
  });

  it('5xx는 최대 2회 재시도 후 실패 (총 3회)', async () => {
    let n = 0;
    const { http } = setup({
      'https://a.test/robots.txt': '',
      'https://a.test/x': () => {
        n++;
        return textRes('err', 500);
      },
    });
    await expect(http.get('https://a.test/x')).rejects.toBeInstanceOf(
      HttpError
    );
    expect(n).toBe(3);
  });

  it('429 + Retry-After를 존중(상한 60초)하고 이후 성공', async () => {
    let n = 0;
    const { http, clock } = setup({
      'https://a.test/robots.txt': '',
      'https://a.test/x': () => {
        n++;
        if (n === 1) return textRes('', 429, { 'retry-after': '7' });
        if (n === 2) return textRes('', 429, { 'retry-after': '9999' });
        return textRes('ok');
      },
    });
    expect((await http.get('https://a.test/x')).text).toBe('ok');
    expect(clock.sleeps).toContain(7000);
    expect(clock.sleeps).toContain(60_000);
  });

  it('네트워크 오류도 재시도 후 실패', async () => {
    const clock = fakeClock();
    let n = 0;
    const fetchImpl = (async (input: string) => {
      if (input.endsWith('/robots.txt')) return textRes('');
      n++;
      throw new TypeError('fetch failed');
    }) as unknown as typeof fetch;
    const http = createHttpClient({
      fetchImpl,
      now: clock.now,
      sleep: clock.sleep,
    });
    await expect(http.get('https://a.test/x')).rejects.toThrow(/network error/);
    expect(n).toBe(3);
  });

  it('404는 재시도하지 않는다', async () => {
    let n = 0;
    const { http } = setup({
      'https://a.test/robots.txt': '',
      'https://a.test/x': () => {
        n++;
        return textRes('', 404);
      },
    });
    await expect(http.get('https://a.test/x')).rejects.toMatchObject({
      status: 404,
    });
    expect(n).toBe(1);
  });

  it('타임아웃(AbortSignal)이 동작한다', async () => {
    const clock = fakeClock();
    let n = 0;
    const fetchImpl = ((input: string, init: RequestInit) => {
      if (input.endsWith('/robots.txt')) return Promise.resolve(textRes(''));
      n++;
      return new Promise((_, reject) => {
        init.signal!.addEventListener('abort', () =>
          reject(init.signal!.reason)
        );
      });
    }) as unknown as typeof fetch;
    const http = createHttpClient({
      fetchImpl,
      now: clock.now,
      sleep: clock.sleep,
      timeoutMs: 20,
    });
    await expect(http.get('https://a.test/x')).rejects.toThrow(/network error/);
    expect(n).toBe(3);
  });

  it('리다이렉트로 호스트가 바뀌면 새 호스트 robots를 검사한다', async () => {
    const { http, calls } = setup({
      'https://a.test/robots.txt': '',
      'https://a.test/x': () =>
        textRes('', 302, { location: 'https://b.test/secret' }),
      'https://b.test/robots.txt': ROBOTS_OK,
      'https://b.test/secret': 'no',
    });
    await expect(http.get('https://a.test/x')).rejects.toBeInstanceOf(
      RobotsDeniedError
    );
    expect(calls.map((c) => c.url)).toContain('https://b.test/robots.txt');
    expect(calls.map((c) => c.url)).not.toContain('https://b.test/secret');
  });

  it('허용된 리다이렉트는 따라가고 최종 URL을 반환, 5회 초과는 실패', async () => {
    const ok = setup({
      'https://a.test/robots.txt': '',
      'https://a.test/x': () => textRes('', 301, { location: '/y' }),
      'https://a.test/y': 'done',
    });
    const res = await ok.http.get('https://a.test/x');
    expect(res).toMatchObject({ text: 'done', url: 'https://a.test/y' });

    const loop = setup({
      'https://a.test/robots.txt': '',
      'https://a.test/x': () => textRes('', 302, { location: '/x' }),
    });
    await expect(loop.http.get('https://a.test/x')).rejects.toThrow(
      /too many redirects/
    );
    expect(loop.calls.filter((c) => c.url.endsWith('/x')).length).toBe(6);
  });

  it('fetch 기본값은 globalThis.fetch(lazy)', async () => {
    const spy = vi
      .spyOn(globalThis, 'fetch')
      .mockImplementation(async () => textRes(''));
    const clock = fakeClock();
    const http = createHttpClient({ now: clock.now, sleep: clock.sleep });
    await http.get('https://a.test/x');
    expect(spy).toHaveBeenCalled();
    spy.mockRestore();
  });
});
