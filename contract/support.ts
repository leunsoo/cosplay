import { z } from 'zod';

export const BASE_URL =
  process.env.CONTRACT_API_BASE_URL ?? 'http://localhost:8080';

// 프론트 response.ts의 ApiResponse와 같은 봉투
export const envelope = <T extends z.ZodTypeAny>(data: T) =>
  z.object({ status: z.literal('SUCCESS'), message: z.string(), data });

export const ErrorEnvelope = z.object({
  status: z.literal('ERROR'),
  message: z.string(),
  error: z.object({ code: z.string() }),
});

/** 브라우저처럼 Set-Cookie를 받아 두었다가 다음 요청에 붙여 주는 최소한의 클라이언트. */
export class CookieClient {
  private cookies = new Map<string, string>();
  accessToken = '';

  async request(method: string, path: string, body?: unknown) {
    const headers: Record<string, string> = {};
    if (body !== undefined) headers['Content-Type'] = 'application/json';
    if (this.accessToken) headers.Authorization = `Bearer ${this.accessToken}`;
    if (this.cookies.size > 0) {
      headers.Cookie = [...this.cookies]
        .map(([k, v]) => `${k}=${v}`)
        .join('; ');
    }
    const res = await fetch(`${BASE_URL}${path}`, {
      method,
      headers,
      body: body === undefined ? undefined : JSON.stringify(body),
    });
    for (const raw of res.headers.getSetCookie()) {
      const [pair, ...attrs] = raw.split(';').map((s) => s.trim());
      const [name, value] = [
        pair.slice(0, pair.indexOf('=')),
        pair.slice(pair.indexOf('=') + 1),
      ];
      const expired = attrs.some((a) => a.toLowerCase() === 'max-age=0');
      if (expired || value === '') this.cookies.delete(name);
      else this.cookies.set(name, value);
    }
    const text = await res.text();
    return {
      status: res.status,
      body: text ? JSON.parse(text) : null,
      setCookie: res.headers.getSetCookie(),
    };
  }

  cookie(name: string) {
    return this.cookies.get(name);
  }
}
