import { describe, expect, it } from 'vitest';
import { z } from 'zod';
import type { CreateMeetupBody } from '@/shared/api/endpoints/meetup/create-meetup';
import { MeetupDetailDTOSchema } from '@/shared/api/endpoints/meetup/get-meetup-detail';
import { MeetupListDTOSchema } from '@/shared/api/endpoints/meetup/get-meetup-list';
import { MeetupMembersDTOSchema } from '@/shared/api/endpoints/meetup/get-meetup-members';
import { mapFormDataToCreateMeetupBody } from '@/_pages/event/meetup-regist/api/mapper';
import {
  CookieClient,
  ErrorEnvelope,
  envelope,
  loginAsMember,
} from './support';

// create-meetup.ts 는 ApiResponse<number>(모임 ID)를 기대한다
const MeetupIdSchema = z.number().int().positive();
// presigned-url 응답 (get-meetup-presigned-url.ts 의 스키마는 export되지 않아 같은 모양으로 둔다)
const PresignedUrlSchema = z.object({
  uploadUrl: z.string(),
  imageUrl: z.string(),
});
const VoidSchema = z.null().or(z.undefined());

describe('모임 API 계약 (등록 → 목록·상세·멤버 → 참가·탈퇴 → 수정·삭제)', () => {
  it('모임 전체 흐름', async () => {
    const host = await loginAsMember('주최');
    const guest = await loginAsMember('참가');
    const anonymous = new CookieClient();

    const thumb = await host.browser.request(
      'POST',
      '/api/v1/meetups/presigned-url',
      { filename: 'a.png' }
    );
    const { imageUrl } = envelope(PresignedUrlSchema).parse(thumb.body).data;

    // 실제 등록 폼의 매퍼로 요청 바디를 만든다 (scheduledAt = toISOString(), UTC)
    const nextYear = new Date().getFullYear() + 1;
    const body: CreateMeetupBody = mapFormDataToCreateMeetupBody(
      {
        title: '계약 촬영회',
        description: '같이 찍어요',
        eventDate: `${nextYear}-01-10`,
        eventTime: '14:00',
        maxMembers: '3',
        location: '서울숲',
        locationDetail: '정문',
      } as Parameters<typeof mapFormDataToCreateMeetupBody>[0],
      imageUrl
    );
    const created = await host.browser.request('POST', '/api/v1/meetups', body);
    expect(created.status).toBe(200);
    const meetupId = envelope(MeetupIdSchema).parse(created.body).data;

    const list = await anonymous.request(
      'GET',
      '/api/v1/meetups?status=ONGOING'
    );
    expect(
      envelope(MeetupListDTOSchema)
        .parse(list.body)
        .data.some((m) => m.meetupId === meetupId)
    ).toBe(true);
    envelope(MeetupListDTOSchema).parse(
      (await anonymous.request('GET', '/api/v1/meetups?status=ALL')).body
    );
    envelope(MeetupListDTOSchema).parse(
      (await anonymous.request('GET', '/api/v1/meetups?status=CLOSED')).body
    );

    const detail = envelope(MeetupDetailDTOSchema).parse(
      (await anonymous.request('GET', `/api/v1/meetups/${meetupId}`)).body
    ).data;
    expect(detail.host.uuid).toBe(host.uuid);
    expect(detail.currentMembers).toBe(1);
    // 폼 입력(한국 시각 14:00) → toISOString(UTC) → 서버(서울 시각 저장) → 응답이 같은 순간이어야 한다
    expect(new Date(detail.scheduledAt).toISOString()).toBe(body.scheduledAt);
    expect(detail.scheduledAt).toBe(`${nextYear}-01-10T14:00:00`);

    // 참가 → 멤버 목록에 보임 (use-meetup-join-toggle.ts 가 uuid로 참가 여부를 판단)
    const joined = await guest.browser.request(
      'POST',
      `/api/v1/meetups/${meetupId}/join`
    );
    expect(joined.status).toBe(200);
    expect(VoidSchema.safeParse(joined.body.data).success).toBe(true);
    const members = envelope(MeetupMembersDTOSchema).parse(
      (await anonymous.request('GET', `/api/v1/meetups/${meetupId}/members`))
        .body
    ).data;
    expect(members.map((m) => m.user.uuid)).toEqual([host.uuid, guest.uuid]);

    // 탈퇴
    expect(
      (
        await guest.browser.request(
          'DELETE',
          `/api/v1/meetups/${meetupId}/join`
        )
      ).status
    ).toBe(200);

    // 수정 (update-meetup.ts: thumbnailUrl·locationDetail 필수)
    const updated = await host.browser.request(
      'PUT',
      `/api/v1/meetups/${meetupId}`,
      {
        ...body,
        title: '수정된 촬영회',
        thumbnailUrl: imageUrl,
        locationDetail: '후문',
      }
    );
    expect(updated.status).toBe(200);

    // 삭제 후 404
    expect(
      (await host.browser.request('DELETE', `/api/v1/meetups/${meetupId}`))
        .status
    ).toBe(200);
    const gone = await anonymous.request('GET', `/api/v1/meetups/${meetupId}`);
    expect(gone.status).toBe(404);
    expect(ErrorEnvelope.parse(gone.body).error.code).toBe('MEETUP_NOT_FOUND');
  });
});
