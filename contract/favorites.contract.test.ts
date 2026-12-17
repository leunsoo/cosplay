import { describe, expect, it } from 'vitest';
import { z } from 'zod';
import {
  AddFavoriteBodySchema,
  FavoriteActionResponseSchema,
} from '@/shared/api/endpoints/favorite-product/add-favorite';
import { FavoriteListDTOSchema } from '@/shared/api/endpoints/favorite-product/get-favorite-list';
import { FavoriteStatusDTOSchema } from '@/shared/api/endpoints/favorite-product/get-favorite-status';
import {
  AddFavoriteEventBodySchema,
  FavoriteEventActionResponseSchema,
} from '@/shared/api/endpoints/favorite-event/add-favorite-event';
import { FavoriteEventListDTOSchema } from '@/shared/api/endpoints/favorite-event/get-favorite-event-list';
import { FavoriteEventStatusDTOSchema } from '@/shared/api/endpoints/favorite-event/get-favorite-event-status';
import {
  AddFavoriteMeetupBodySchema,
  FavoriteMeetupActionResponseSchema,
} from '@/shared/api/endpoints/favorite-meetup/add-favorite-meetup';
import { FavoriteMeetupListDTOSchema } from '@/shared/api/endpoints/favorite-meetup/get-favorite-meetup-list';
import { FavoriteMeetupStatusDTOSchema } from '@/shared/api/endpoints/favorite-meetup/get-favorite-meetup-status';
import { AddRecentlyViewedBodySchema } from '@/shared/api/endpoints/recently-viewed/add-recently-viewed';
import { RecentlyViewedListDTOSchema } from '@/shared/api/endpoints/recently-viewed/get-recently-viewed-list';
import { DeleteAllRecentlyViewedDTOSchema } from '@/shared/api/endpoints/recently-viewed/delete-all-recently-viewed';
import { SearchKeywordsDTOSchema } from '@/shared/api/endpoints/search-keywords/get-search-keywords';
import { DeleteSearchKeywordDTOSchema } from '@/shared/api/endpoints/search-keywords/delete-search-keyword';
import { DeleteAllSearchKeywordsDTOSchema } from '@/shared/api/endpoints/search-keywords/delete-all-search-keywords';
import { QnaDetailSchema, QnaListSchema } from '@/shared/api/endpoints/qna/qna';
import type { CreateQnaBody, UpdateQnaBody } from '@/shared/api/endpoints/qna';
import { EventListDTOSchema } from '@/shared/api/endpoints/event/get-events-list';
import { ProductDetailResponseDTOSchema } from '@/shared/api/endpoints/product/get-product-detail';
// 화면이 실제로 쓰는 매퍼까지 통과시킨다
import { mapFavoriteProductToProduct } from '@/_pages/market/product-list/api/mapper';
import {
  mapFavoriteProductToSidePanelProduct,
  mapRecentlyViewedProductToSidePanelProduct,
} from '@/widgets/market-sidebar/model/mapper';
import { mapFavoriteEventToOfficialEvent } from '@/features/favorite-event/model/mapper';
import { mapFavoriteMeetupToPersonalEvent } from '@/features/favorite-meetup/model/mapper';
import { EventStatus } from '@/entities/event';
import { CookieClient, envelope, loginAsMember } from './support';

async function createProduct(
  seller: Awaited<ReturnType<typeof loginAsMember>>,
  title: string
) {
  const res = await seller.browser.request('POST', '/api/v1/products', {
    title,
    price: 3000,
    description: '',
    priceNegotiable: false,
    shippingType: 'included',
    standardShipping: 0,
    directTradeEnabled: 'impossible',
    directTradeLocation: '',
    directTradePlace: '',
    mainImageUrl: 'https://img.example/f.webp',
  });
  return res.body.data.id as number;
}

describe('찜·최근 본 상품·검색어·Q&A 계약 (프론트 Zod 스키마 + 화면 매퍼)', () => {
  it('상품 찜: 추가 → 상태 → 목록 → 상세 찜 수 → 취소', async () => {
    const seller = await loginAsMember('찜판매');
    const me = await loginAsMember('찜구매');
    const productId = await createProduct(seller, '찜 계약 상품');
    const base = `/api/v1/users/${me.uuid}/favorites`;

    const added = await me.browser.request(
      'POST',
      base,
      AddFavoriteBodySchema.parse({ productId: String(productId) })
    );
    expect(
      envelope(FavoriteActionResponseSchema).parse(added.body).data
    ).toEqual({ success: true, totalCount: 1 });

    const status = await me.browser.request(
      'GET',
      `${base}/${productId}/status`
    );
    expect(
      envelope(FavoriteStatusDTOSchema).parse(status.body).data.isFavorited
    ).toBe(true);

    const list = envelope(FavoriteListDTOSchema).parse(
      (await me.browser.request('GET', base)).body
    ).data;
    expect(list.totalCount).toBe(1);
    expect(mapFavoriteProductToProduct(list.products[0])).toMatchObject({
      id: productId,
      title: '찜 계약 상품',
      price: 3000,
    });
    expect(
      mapFavoriteProductToProduct(list.products[0]).createdAt.getTime()
    ).not.toBeNaN();
    expect(mapFavoriteProductToSidePanelProduct(list.products[0]).status).toBe(
      'SELLING'
    );

    const detail = await new CookieClient().request(
      'GET',
      `/api/v1/products/${productId}`
    );
    expect(
      envelope(ProductDetailResponseDTOSchema).parse(detail.body).data.product
        .favoriteCount
    ).toBe(1);

    const removed = await me.browser.request('DELETE', `${base}/${productId}`);
    expect(
      envelope(FavoriteActionResponseSchema).parse(removed.body).data.totalCount
    ).toBe(0);
  });

  it('여러 회원이 같은 상품을 동시에 찜해도 모두 성공하고 찜 수가 정확하다(MySQL 잠금 순서)', async () => {
    const seller = await loginAsMember('동시찜판매');
    const productId = await createProduct(seller, '동시 찜 상품');
    const members = await Promise.all(
      Array.from({ length: 12 }, (_, i) => loginAsMember(`동시찜${i}`))
    );
    const add = await Promise.all(
      members.map((m) =>
        m.browser.request(
          'POST',
          `/api/v1/users/${m.uuid}/favorites`,
          AddFavoriteBodySchema.parse({ productId: String(productId) })
        )
      )
    );
    expect(add.map((r) => r.status)).toEqual(Array(12).fill(200));
    const favoriteCount = async () =>
      envelope(ProductDetailResponseDTOSchema).parse(
        (
          await new CookieClient().request(
            'GET',
            `/api/v1/products/${productId}`
          )
        ).body
      ).data.product.favoriteCount;
    expect(await favoriteCount()).toBe(12);

    const remove = await Promise.all(
      members.map((m) =>
        m.browser.request(
          'DELETE',
          `/api/v1/users/${m.uuid}/favorites/${productId}`
        )
      )
    );
    expect(remove.map((r) => r.status)).toEqual(Array(12).fill(200));
    expect(await favoriteCount()).toBe(0);
  });

  it('행사·모임 찜: 목록이 화면 모델로 변환된다', async () => {
    const me = await loginAsMember('행사찜');
    const user = `/api/v1/users/${me.uuid}`;
    const events = envelope(EventListDTOSchema).parse(
      (await new CookieClient().request('GET', '/api/v1/events')).body
    ).data;
    const eventId = events[0].eventId;

    envelope(FavoriteEventActionResponseSchema).parse(
      (
        await me.browser.request(
          'POST',
          `${user}/favorite-events`,
          AddFavoriteEventBodySchema.parse({ eventId })
        )
      ).body
    );
    expect(
      envelope(FavoriteEventStatusDTOSchema).parse(
        (
          await me.browser.request(
            'GET',
            `${user}/favorite-events/${eventId}/status`
          )
        ).body
      ).data.isFavorited
    ).toBe(true);
    const favEvents = envelope(FavoriteEventListDTOSchema).parse(
      (await me.browser.request('GET', `${user}/favorite-events`)).body
    ).data;
    const official = mapFavoriteEventToOfficialEvent(favEvents.events[0]);
    expect(official.id).toBe(String(eventId));
    expect(Object.values(EventStatus)).toContain(official.status);

    const meetup = await me.browser.request('POST', '/api/v1/meetups', {
      title: '찜 계약 모임',
      description: '',
      scheduledAt: `${new Date().getFullYear() + 1}-02-01T05:00:00.000Z`,
      maxMembers: 4,
      location: '서울숲',
      locationDetail: '',
    });
    const meetupId = meetup.body.data as number;
    envelope(FavoriteMeetupActionResponseSchema).parse(
      (
        await me.browser.request(
          'POST',
          `${user}/favorite-meetups`,
          AddFavoriteMeetupBodySchema.parse({ meetupId })
        )
      ).body
    );
    expect(
      envelope(FavoriteMeetupStatusDTOSchema).parse(
        (
          await me.browser.request(
            'GET',
            `${user}/favorite-meetups/${meetupId}/status`
          )
        ).body
      ).data.isFavorited
    ).toBe(true);
    const favMeetups = envelope(FavoriteMeetupListDTOSchema).parse(
      (await me.browser.request('GET', `${user}/favorite-meetups`)).body
    ).data;
    // 한국 시각 14:00으로 만든 모임이 찜 목록에서도 14:00으로 보인다(TZ=Asia/Seoul)
    expect(
      mapFavoriteMeetupToPersonalEvent(favMeetups.meetups[0])
    ).toMatchObject({
      id: String(meetupId),
      status: EventStatus.ONGOING,
      currentMembers: 1,
      dateInfo: expect.objectContaining({ startTime: '14:00' }),
    });
  });

  it('최근 본 상품: 기록(data: null) → 목록 → 전체 삭제', async () => {
    const seller = await loginAsMember('최근판매');
    const me = await loginAsMember('최근구매');
    const first = await createProduct(seller, '처음 본 상품');
    const second = await createProduct(seller, '나중에 본 상품');

    for (const productId of [first, second]) {
      const res = await me.browser.request(
        'POST',
        '/api/v1/recently-viewed',
        AddRecentlyViewedBodySchema.parse({ uuid: me.uuid, productId })
      );
      expect(envelope(z.null()).parse(res.body).data).toBeNull();
    }
    const list = envelope(RecentlyViewedListDTOSchema).parse(
      (
        await me.browser.request(
          'GET',
          `/api/v1/recently-viewed?uuid=${me.uuid}`
        )
      ).body
    ).data;
    expect(
      list.products.map(mapRecentlyViewedProductToSidePanelProduct)
    ).toEqual([
      expect.objectContaining({ id: second, title: '나중에 본 상품' }),
      expect.objectContaining({ id: first, title: '처음 본 상품' }),
    ]);

    const cleared = await me.browser.request(
      'DELETE',
      `/api/v1/recently-viewed?uuid=${me.uuid}`
    );
    expect(
      envelope(DeleteAllRecentlyViewedDTOSchema).parse(cleared.body).data
        .deletedCount
    ).toBe(2);
  });

  it('최근 검색어: 로그인 검색이 기록되고 하나·전체 삭제된다', async () => {
    const me = await loginAsMember('검색');
    for (const keyword of ['원피스', '나루토', '원피스']) {
      await me.browser.request(
        'GET',
        `/api/v1/products/search?keyword=${encodeURIComponent(keyword)}`
      );
    }
    const keywords = envelope(SearchKeywordsDTOSchema).parse(
      (
        await me.browser.request(
          'GET',
          `/api/v1/search-keywords?uuid=${me.uuid}`
        )
      ).body
    ).data.keywords;
    expect(keywords.map((k) => k.keyword)).toEqual(['원피스', '나루토']);

    const one = await me.browser.request(
      'DELETE',
      `/api/v1/search-keywords/${keywords[0].id}?uuid=${me.uuid}`
    );
    expect(
      envelope(DeleteSearchKeywordDTOSchema).parse(one.body).data
        .deletedKeywordId
    ).toBe(keywords[0].id);
    const all = await me.browser.request(
      'DELETE',
      `/api/v1/search-keywords?uuid=${me.uuid}`
    );
    envelope(DeleteAllSearchKeywordsDTOSchema).parse(all.body);
  });

  it('Q&A: 작성(문자열 id) → 목록·상세 → 수정 → 삭제', async () => {
    const me = await loginAsMember('문의');
    const anonymous = new CookieClient();
    const body: CreateQnaBody = { title: '계약 문의', content: '본문입니다' };
    const created = await me.browser.request('POST', '/api/v1/qna-posts', body);
    const id = envelope(z.string().regex(/^\d+$/)).parse(created.body).data;

    const list = envelope(QnaListSchema).parse(
      (await anonymous.request('GET', '/api/v1/qna-posts')).body
    ).data;
    expect(list.find((q) => q.id === Number(id))).toMatchObject({
      title: '계약 문의',
      isAnswer: false,
    });
    const detail = envelope(QnaDetailSchema).parse(
      (await anonymous.request('GET', `/api/v1/qna-posts/${id}`)).body
    ).data;
    expect(detail).toMatchObject({ content: '본문입니다', answer: null });

    const update: UpdateQnaBody = {
      id: Number(id),
      title: '계약 문의(수정)',
      content: '수정',
    };
    expect(
      (await me.browser.request('PUT', '/api/v1/qna-posts', update)).body.data
    ).toBe(id);
    expect(
      (await me.browser.request('DELETE', `/api/v1/qna-posts/${id}`)).body.data
    ).toBe(id);
    expect(
      (await anonymous.request('GET', `/api/v1/qna-posts/${id}`)).status
    ).toBe(404);
  });
});
