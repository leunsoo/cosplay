import { useAuthStore, isTokenExpired, reissueToken } from '@/shared/auth';

/**
 * STOMP CONNECT 프레임에 실을 인증 헤더.
 * 서버는 이 토큰으로 보낸 사람을 판단한다(메시지 본문의 senderUuid는 믿지 않음).
 * - 토큰이 없으면 헤더 없이 연결한다(비로그인: 그룹 채팅 읽기만 가능).
 * - 토큰이 만료됐으면 먼저 재발급하고, 실패하면 헤더 없이 연결한다.
 */
export async function resolveStompConnectHeaders(): Promise<
  Record<string, string>
> {
  let token = useAuthStore.getState().accessToken;
  if (!token) return {};

  if (isTokenExpired(token)) {
    try {
      const response = await reissueToken();
      token = response.data.accessToken;
      useAuthStore.getState().setAuthenticated(token);
    } catch {
      return {};
    }
  }

  return { Authorization: `Bearer ${token}` };
}
