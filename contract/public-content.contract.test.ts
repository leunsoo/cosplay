import { describe, expect, it } from 'vitest';
import { z } from 'zod';
import { EventListDTOSchema } from '@/shared/api/endpoints/event/get-events-list';
import { EventDetailDTOSchema } from '@/shared/api/endpoints/event/get-event-detail';
import { BannersDTOSchema } from '@/shared/api/endpoints/banner/get-banner-list.type';
import {
  NoticeDetailSchema,
  NoticeListSchema,
} from '@/shared/api/endpoints/notice/notice';

const BASE_URL = process.env.CONTRACT_API_BASE_URL ?? 'http://localhost:8080';

// 프론트 response.ts의 ApiResponse와 같은 봉투
const envelope = <T extends z.ZodTypeAny>(data: T) =>
  z.object({ status: z.literal('SUCCESS'), message: z.string(), data });

const ErrorEnvelope = z.object({
  status: z.literal('ERROR'),
  message: z.string(),
  error: z.object({ code: z.string() }),
});

async function getJson(path: string) {
  const res = await fetch(`${BASE_URL}${path}`);
  return { status: res.status, body: await res.json() };
}

describe('공개 콘텐츠 API 계약 (프론트 Zod 스키마 기준)', () => {
  it.each(['ALL', 'UPCOMING', 'ONGOING', 'CLOSED'])(
    'GET /api/v1/events?status=%s',
    async (status) => {
      const { status: http, body } = await getJson(
        `/api/v1/events?status=${status}`
      );
      expect(http).toBe(200);
      const parsed = envelope(EventListDTOSchema).parse(body);
      if (status !== 'ALL') {
        parsed.data.forEach((e) => expect(e.status).toBe(status));
      }
    }
  );

  it('GET /api/v1/events/{id}', async () => {
    const list = envelope(EventListDTOSchema).parse(
      (await getJson('/api/v1/events')).body
    );
    expect(list.data.length).toBeGreaterThan(0);
    const { status, body } = await getJson(
      `/api/v1/events/${list.data[0].eventId}`
    );
    expect(status).toBe(200);
    envelope(EventDetailDTOSchema).parse(body);
  });

  it('GET /api/v1/banners', async () => {
    const { status, body } = await getJson('/api/v1/banners');
    expect(status).toBe(200);
    envelope(BannersDTOSchema).parse(body);
  });

  it('GET /api/v1/notices 와 상세', async () => {
    const list = envelope(NoticeListSchema).parse(
      (await getJson('/api/v1/notices')).body
    );
    expect(list.data.length).toBeGreaterThan(0);
    const { status, body } = await getJson(
      `/api/v1/notices/${list.data[0].id}`
    );
    expect(status).toBe(200);
    envelope(NoticeDetailSchema).parse(body);
  });

  it('없는 리소스는 404 + 에러 봉투', async () => {
    const { status, body } = await getJson('/api/v1/events/999999');
    expect(status).toBe(404);
    expect(ErrorEnvelope.parse(body).error.code).toBe('EVENT_NOT_FOUND');
  });
});
