import {
  BACKOFF_BASE_MS,
  MAX_CRAWL_DELAY_MS,
  MAX_REDIRECTS,
  MAX_RETRIES,
  MAX_RETRY_AFTER_MS,
  MIN_INTERVAL_MS,
  REQUEST_TIMEOUT_MS,
  ROBOTS_TOKEN,
  USER_AGENT,
} from '../config.ts';
import {
  ALLOW_ALL,
  DENY_ALL,
  isAllowed,
  parseRobots,
  type RobotsPolicy,
} from './robots.ts';

export interface HttpResponse {
  status: number;
  /** 리다이렉트를 따라간 최종 URL */
  url: string;
  text: string;
}

export interface HttpClient {
  get(url: string): Promise<HttpResponse>;
  /** application/x-www-form-urlencoded POST (사이트 자체 화면이 쓰는 공개 조회 엔드포인트용) */
  postForm(url: string, form: Record<string, string>): Promise<HttpResponse>;
}

interface RequestOptions {
  method: 'GET' | 'POST';
  body?: string;
}

export class HttpError extends Error {
  status: number | undefined;
  constructor(message: string, status?: number) {
    super(message);
    this.name = 'HttpError';
    this.status = status;
  }
}

export class RobotsDeniedError extends Error {
  constructor(message: string) {
    super(message);
    this.name = 'RobotsDeniedError';
  }
}

export interface HttpClientDeps {
  fetchImpl?: typeof fetch;
  /** 현재 시각(ms). 호스트 간격 계산용 */
  now?: () => number;
  sleep?: (ms: number) => Promise<void>;
  timeoutMs?: number;
  maxRetries?: number;
  backoffBaseMs?: number;
}

interface RawResponse {
  status: number;
  location: string | null;
  retryAfter: string | null;
  text: string;
}

function parseRetryAfterMs(value: string | null): number | undefined {
  if (!value) return undefined;
  const sec = Number(value.trim());
  if (!Number.isFinite(sec) || sec < 0) return undefined;
  return Math.min(sec * 1000, MAX_RETRY_AFTER_MS);
}

function describeError(e: unknown): string {
  return e instanceof Error ? e.message : String(e);
}

export function createHttpClient(deps: HttpClientDeps = {}): HttpClient {
  const fetchImpl = deps.fetchImpl ?? ((...args) => globalThis.fetch(...args));
  const now = deps.now ?? (() => Date.now());
  const sleep =
    deps.sleep ?? ((ms: number) => new Promise<void>((r) => setTimeout(r, ms)));
  const timeoutMs = deps.timeoutMs ?? REQUEST_TIMEOUT_MS;
  const maxRetries = deps.maxRetries ?? MAX_RETRIES;
  const backoffBaseMs = deps.backoffBaseMs ?? BACKOFF_BASE_MS;

  const lastRequestAt = new Map<string, number>();
  const robotsCache = new Map<string, RobotsPolicy>();

  function intervalFor(origin: string): number {
    const delaySec = robotsCache.get(origin)?.crawlDelaySec;
    const wanted =
      delaySec === undefined
        ? MIN_INTERVAL_MS
        : Math.max(MIN_INTERVAL_MS, delaySec * 1000);
    return Math.min(wanted, MAX_CRAWL_DELAY_MS);
  }

  /** 호스트별 최소 간격 보장. 다른 호스트는 서로 지연시키지 않는다. */
  async function throttle(origin: string): Promise<void> {
    const last = lastRequestAt.get(origin);
    if (last !== undefined) {
      const wait = last + intervalFor(origin) - now();
      if (wait > 0) await sleep(wait);
    }
    lastRequestAt.set(origin, now());
  }

  /** 단일 URL 요청(리다이렉트는 따라가지 않음) + 재시도. */
  async function requestWithRetry(
    url: string,
    opts: RequestOptions = { method: 'GET' }
  ): Promise<RawResponse> {
    const origin = new URL(url).origin;
    for (let attempt = 0; ; attempt++) {
      await throttle(origin);
      let raw: RawResponse | undefined;
      let failure: string | undefined;
      let status: number | undefined;
      try {
        const headers: Record<string, string> = {
          'user-agent': USER_AGENT,
          accept:
            'text/html,application/xml,application/json,text/plain,*/*;q=0.8',
        };
        if (opts.body !== undefined) {
          headers['content-type'] =
            'application/x-www-form-urlencoded; charset=UTF-8';
        }
        const res = await fetchImpl(url, {
          method: opts.method,
          body: opts.body,
          headers,
          redirect: 'manual',
          signal: AbortSignal.timeout(timeoutMs),
        });
        raw = {
          status: res.status,
          location: res.headers.get('location'),
          retryAfter: res.headers.get('retry-after'),
          text: await res.text(),
        };
        if (raw.status >= 500 || raw.status === 429) {
          status = raw.status;
          failure = `HTTP ${raw.status}`;
        }
      } catch (e) {
        failure = `network error: ${describeError(e)}`;
      }

      if (!failure && raw) return raw;
      if (attempt >= maxRetries) {
        throw new HttpError(`${failure} for ${url}`, status);
      }
      const delay =
        parseRetryAfterMs(raw?.retryAfter ?? null) ??
        backoffBaseMs * 2 ** attempt;
      await sleep(delay);
    }
  }

  /** RFC 9309: 4xx = 전체 허용, 5xx·네트워크 오류 = 전체 거부, 리다이렉트 5회 초과 = 전체 허용 */
  async function loadPolicy(origin: string): Promise<RobotsPolicy> {
    let url = `${origin}/robots.txt`;
    try {
      for (let hops = 0; hops <= MAX_REDIRECTS; hops++) {
        const res = await requestWithRetry(url);
        if (res.status >= 300 && res.status < 400 && res.location) {
          url = new URL(res.location, url).href;
          continue;
        }
        if (res.status >= 200 && res.status < 300) {
          return parseRobots(res.text, ROBOTS_TOKEN);
        }
        return res.status >= 400 && res.status < 500 ? ALLOW_ALL : DENY_ALL;
      }
      return ALLOW_ALL;
    } catch {
      return DENY_ALL;
    }
  }

  async function getPolicy(origin: string): Promise<RobotsPolicy> {
    let policy = robotsCache.get(origin);
    if (!policy) {
      policy = await loadPolicy(origin);
      robotsCache.set(origin, policy);
    }
    return policy;
  }

  async function request(
    startUrl: string,
    first: RequestOptions
  ): Promise<HttpResponse> {
    let current = startUrl;
    let opts = first;
    for (let hops = 0; hops <= MAX_REDIRECTS; hops++) {
      const u = new URL(current);
      if (u.protocol !== 'https:' && u.protocol !== 'http:') {
        throw new HttpError(`unsupported protocol: ${u.protocol}`);
      }
      // 리다이렉트로 호스트가 바뀌면 새 호스트 기준으로 robots를 다시 확인한다.
      const policy = await getPolicy(u.origin);
      if (policy.denyAll) {
        throw new RobotsDeniedError(
          `robots.txt unavailable for ${u.origin}; requests refused`
        );
      }
      if (!isAllowed(policy, u.pathname + u.search)) {
        throw new RobotsDeniedError(`robots.txt disallows ${current}`);
      }
      const res = await requestWithRetry(current, opts);
      if (res.status >= 300 && res.status < 400 && res.location) {
        current = new URL(res.location, current).href;
        // 브라우저와 같이 리다이렉트 뒤에는 GET으로 바꾼다.
        opts = { method: 'GET' };
        continue;
      }
      if (res.status >= 200 && res.status < 300) {
        return { status: res.status, url: current, text: res.text };
      }
      throw new HttpError(`HTTP ${res.status} for ${current}`, res.status);
    }
    throw new HttpError(`too many redirects from ${startUrl}`);
  }

  return {
    get: (url) => request(url, { method: 'GET' }),
    postForm: (url, form) =>
      request(url, {
        method: 'POST',
        body: new URLSearchParams(form).toString(),
      }),
  };
}
