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

const AccessToken = z.object({ accessToken: z.string().min(1) });

/** 개발용 로그인 → 회원가입까지 마친 브라우저 세션을 만든다. */
export async function loginAsMember(nicknamePrefix = '계약') {
  const browser = new CookieClient();
  const id = `${Date.now().toString(36)}${Math.random().toString(36).slice(2, 6)}`;
  const login = await browser.request('POST', '/api/v1/auth/dev-login', {
    providerId: `contract-${id}`,
  });
  browser.accessToken = envelope(AccessToken).parse(
    login.body
  ).data.accessToken;
  const registered = await browser.request('POST', '/api/v1/auth/register', {
    nickname: `${nicknamePrefix}${id}`.slice(0, 20),
    name: '계약테스트',
    gender: 'MAN',
    phone: '010-0000-0000',
    birthDate: '2000-01-01',
    email: 'contract@example.com',
  });
  browser.accessToken = envelope(AccessToken).parse(
    registered.body
  ).data.accessToken;
  const payload = JSON.parse(
    Buffer.from(browser.accessToken.split('.')[1], 'base64url').toString()
  );
  return { browser, uuid: payload.uuid as string };
}
