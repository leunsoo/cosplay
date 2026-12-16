import { describe, expect, it } from 'vitest';
import { z } from 'zod';
import { getJwtInfoFromToken } from '@/shared/auth/jwt';
import { UserProfileDTOSchema } from '@/shared/api/endpoints/user/get-my-profile';
import { ProfileImageUploadUrlResponseSchema } from '@/shared/api/endpoints/user/get-profile-image-upload-url';
import { LogoutResponseSchema } from '@/shared/api/endpoints/user/logout';
import type { RegisterUserBody } from '@/shared/api/endpoints/user/register-user';
import type { UpdateMyProfileBody } from '@/shared/api/endpoints/user/update-my-profile';
import { CookieClient, ErrorEnvelope, envelope } from './support';

// reissue-token.ts / register-user.ts 가 기대하는 { accessToken } 응답
const AccessTokenSchema = z.object({ accessToken: z.string().min(1) });

// auth-store.ts 의 normalizeRole: 'ROLE_' 접두사를 떼고 소문자로 바꾼다
const roleOf = (token: string) =>
  getJwtInfoFromToken(token)
    .role.replace(/^ROLE_/, '')
    .toLowerCase();

const unique = () =>
  `${Date.now().toString(36)}${Math.random().toString(36).slice(2, 6)}`;

describe('회원·인증 API 계약 (로그인 → 회원가입 → 프로필 → 로그아웃/탈퇴)', () => {
  it('신규 소셜 로그인 → temp → 회원가입 → member → 재발급 → 로그아웃', async () => {
    const browser = new CookieClient();

    // 1) 소셜 로그인 성공 직후 상태(개발용 로그인으로 대체): 리프레시 쿠키만 받은 상태로 만든다
    const login = await browser.request('POST', '/api/v1/auth/dev-login', {
      providerId: `contract-${unique()}`,
    });
    expect(login.status).toBe(200);
    expect(login.setCookie.join(';')).toMatch(/refresh_token=.*HttpOnly/i);
    browser.accessToken = '';

    // 2) AuthProvider 부트스트랩: 쿠키만으로 /auth/reissue
    const boot = await browser.request('POST', '/api/v1/auth/reissue');
    expect(boot.status).toBe(200);
    browser.accessToken = envelope(AccessTokenSchema).parse(
      boot.body
    ).data.accessToken;
    expect(roleOf(browser.accessToken)).toBe('temp');
    const { userUuid } = getJwtInfoFromToken(browser.accessToken);

    // 3) 회원가입 중 프로필 이미지 업로드 URL (temp도 가능해야 함)
    const upload = await browser.request(
      'POST',
      '/api/v1/user/profile-image-upload-url',
      { filename: 'me.png' }
    );
    expect(upload.status).toBe(200);
    const { uploadUrl, imageUrl } = envelope(
      ProfileImageUploadUrlResponseSchema
    ).parse(upload.body).data;
    // s3.ts uploadToS3 와 같은 방식으로 PUT
    const put = await fetch(uploadUrl, {
      method: 'PUT',
      body: new Uint8Array([82, 73, 70, 70]),
      headers: { 'Content-Type': 'image/webp' },
    });
    expect(put.ok).toBe(true);
    const got = await fetch(imageUrl);
    expect(got.status).toBe(200);
    expect(new Uint8Array(await got.arrayBuffer())).toEqual(
      new Uint8Array([82, 73, 70, 70])
    );

    // 4) 회원가입 → member 토큰
    const nickname = `계약${unique()}`.slice(0, 20);
    const registerBody = {
      nickname,
      name: '계약테스트',
      gender: 'WOMAN',
      phone: '010-0000-0000',
      birthDate: '2000-01-01',
      email: 'contract@example.com',
      profileImageUri: imageUrl,
      introduction: '',
    } satisfies RegisterUserBody;
    const registered = await browser.request(
      'POST',
      '/api/v1/auth/register',
      registerBody
    );
    expect(registered.status).toBe(200);
    browser.accessToken = envelope(AccessTokenSchema).parse(
      registered.body
    ).data.accessToken;
    expect(roleOf(browser.accessToken)).toBe('member');

    // 5) 내 프로필 조회는 get-my-profile.ts 스키마를 통과해야 한다
    const profile = await browser.request('GET', `/api/v1/user/${userUuid}`);
    expect(profile.status).toBe(200);
    const me = envelope(UserProfileDTOSchema).parse(profile.body).data;
    expect(me.nickname).toBe(nickname);
    expect(me.profileImageUri).toBe(imageUrl);

    // 6) 프로필 수정
    const updateBody: UpdateMyProfileBody = {
      uuid: userUuid,
      nickname,
      profileImageUri: null,
      introduction: '수정된 소개',
      socialLink: 'https://instagram.com/llowa',
      removeProfileImage: true,
    };
    expect(
      (await browser.request('PATCH', '/api/v1/user', updateBody)).status
    ).toBe(200);
    const updated = envelope(UserProfileDTOSchema).parse(
      (await browser.request('GET', `/api/v1/user/${userUuid}`)).body
    ).data;
    expect(updated.introduction).toBe('수정된 소개');
    expect(updated.profileImageUri ?? null).toBeNull();

    // 7) 새로고침 후 재발급해도 member 유지
    browser.accessToken = '';
    const again = await browser.request('POST', '/api/v1/auth/reissue');
    browser.accessToken = envelope(AccessTokenSchema).parse(
      again.body
    ).data.accessToken;
    expect(roleOf(browser.accessToken)).toBe('member');

    // 8) 로그아웃: logout.ts 스키마(data 없음) 통과, 이후 재발급 401
    const out = await browser.request('DELETE', '/api/v1/auth/logout');
    expect(out.status).toBe(200);
    expect(LogoutResponseSchema.safeParse(out.body.data).success).toBe(true);
    expect(browser.cookie('refresh_token')).toBeUndefined();
    const afterLogout = await browser.request('POST', '/api/v1/auth/reissue');
    expect(afterLogout.status).toBe(401);
    expect(ErrorEnvelope.parse(afterLogout.body).error.code).toBe(
      'INVALID_REFRESH_TOKEN'
    );
  });

  it('토큰이 없거나 잘못되면 401 에러 봉투 (api-client의 재발급 트리거)', async () => {
    const browser = new CookieClient();
    browser.accessToken = 'broken.token.value';
    const res = await browser.request('GET', '/api/v1/user/someone');
    expect(res.status).toBe(401);
    expect(ErrorEnvelope.parse(res.body).error.code).toBe('UNAUTHORIZED');
  });

  it('탈퇴(delete-my-account.ts) 후에는 재발급이 안 된다', async () => {
    const browser = new CookieClient();
    const login = await browser.request('POST', '/api/v1/auth/dev-login', {
      providerId: `contract-${unique()}`,
    });
    browser.accessToken = envelope(AccessTokenSchema).parse(
      login.body
    ).data.accessToken;
    const registered = await browser.request('POST', '/api/v1/auth/register', {
      nickname: `탈퇴${unique()}`.slice(0, 20),
      name: '탈퇴',
      gender: 'MAN',
      phone: '010-1111-2222',
      birthDate: '1999-09-09',
      email: 'bye@example.com',
    } satisfies RegisterUserBody);
    browser.accessToken = envelope(AccessTokenSchema).parse(
      registered.body
    ).data.accessToken;
    const { userUuid } = getJwtInfoFromToken(browser.accessToken);

    const bye = await browser.request('POST', '/api/v1/auth/unregister', {
      uuid: userUuid,
    });
    expect(bye.status).toBe(200);
    browser.accessToken = '';
    expect((await browser.request('POST', '/api/v1/auth/reissue')).status).toBe(
      401
    );
  });
});
