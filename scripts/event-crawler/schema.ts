import { z } from 'zod';

const isoDate = z
  .string()
  .regex(/^\d{4}-\d{2}-\d{2}$/, 'YYYY-MM-DD')
  .refine((s) => {
    const d = new Date(`${s}T00:00:00Z`);
    return !Number.isNaN(d.getTime()) && d.toISOString().slice(0, 10) === s;
  }, 'invalid calendar date');

const httpUrl = z
  .url()
  .refine((u) => /^https?:\/\//i.test(u), 'http(s) URL only');

/**
 * 소개글(description) 계열 필드는 의도적으로 스키마에 없다.
 * z.object는 알 수 없는 키를 버리므로 파싱 결과에 섞이지 않는다.
 */
const baseShape = {
  source: z.enum(['comicw', 'comicw-official', 'subfes', 'tourapi']),
  sourceEventId: z.string().min(1),
  sourceUrl: httpUrl,
  title: z.string().trim().min(1),
  startDate: isoDate,
  endDate: isoDate,
  category: z.string(),
  region: z.string(),
  venue: z.string(),
  isCosplayRelated: z.boolean(),
  isOverseas: z.boolean(),
  collectedAt: z.iso.datetime(),
  address: z.string().optional(),
  lat: z.number().optional(),
  lng: z.number().optional(),
  imageUrl: httpUrl.optional(),
  officialUrl: httpUrl.optional(),
  organizerName: z.string().optional(),
  keywords: z.array(z.string()).optional(),
  status: z.literal('postponed').optional(),
  sourceUrls: z.array(httpUrl).optional(),
};

const dateOrder = (e: { startDate: string; endDate: string }) =>
  e.startDate <= e.endDate;

export const CrawledEventSchema = z
  .object(baseShape)
  .refine(dateOrder, { message: 'startDate must be <= endDate' });

export const MergedEventSchema = z
  .object({
    ...baseShape,
    sourceUrls: z.array(httpUrl).min(1),
    mergeKey: z.string().min(1),
  })
  .refine(dateOrder, { message: 'startDate must be <= endDate' });

export type CrawledEvent = z.infer<typeof CrawledEventSchema>;
export type MergedEvent = z.infer<typeof MergedEventSchema>;
