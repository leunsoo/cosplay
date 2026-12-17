import { beforeEach, describe, expect, test, vi } from 'vitest';

vi.mock('@/shared/auth/reissue-token', () => ({ reissueToken: vi.fn() }));

import { useAuthStore } from '@/shared/auth';
import { reissueToken } from '@/shared/auth/reissue-token';
import { resolveStompConnectHeaders } from '../connect-headers';

function makeToken(expSecondsFromNow: number) {
  const payload = {
    uuid: 'user-1',
    role: 'ROLE_MEMBER',
    iat: Math.floor(Date.now() / 1000),
    exp: Math.floor(Date.now() / 1000) + expSecondsFromNow,
  };
  const b64 = (o: object) =>
    Buffer.from(JSON.stringify(o)).toString('base64url');
  return `${b64({ alg: 'HS256' })}.${b64(payload)}.signature`;
}

describe('resolveStompConnectHeaders', () => {
  beforeEach(() => {
    vi.mocked(reissueToken).mockReset();
    useAuthStore.getState().setUnauthenticated();
  });

  test('비로그인이면 헤더 없이 연결한다', async () => {
    expect(await resolveStompConnectHeaders()).toEqual({});
  });

  test('유효한 토큰이 있으면 Bearer 헤더를 싣는다', async () => {
    const token = makeToken(600);
    useAuthStore.getState().setAuthenticated(token);
    expect(await resolveStompConnectHeaders()).toEqual({
      Authorization: `Bearer ${token}`,
    });
    expect(reissueToken).not.toHaveBeenCalled();
  });

  test('만료된 토큰이면 재발급한 토큰을 싣는다', async () => {
    const fresh = makeToken(600);
    useAuthStore.getState().setAuthenticated(makeToken(-60));
    vi.mocked(reissueToken).mockResolvedValue({
      status: 'SUCCESS',
      message: '성공',
      data: { accessToken: fresh },
    });
    expect(await resolveStompConnectHeaders()).toEqual({
      Authorization: `Bearer ${fresh}`,
    });
    expect(useAuthStore.getState().accessToken).toBe(fresh);
  });

  test('재발급에 실패하면 헤더 없이 연결한다', async () => {
    useAuthStore.getState().setAuthenticated(makeToken(-60));
    vi.mocked(reissueToken).mockRejectedValue(new Error('401'));
    expect(await resolveStompConnectHeaders()).toEqual({});
  });
});
