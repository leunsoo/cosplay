import { describe, expect, it } from 'vitest';
import {
  CreateProductBodySchema,
  CreateProductDTOSchema,
  type CreateProductBody,
} from '@/shared/api/endpoints/product/create-product';
import { ProductDetailResponseDTOSchema } from '@/shared/api/endpoints/product/get-product-detail';
import { ProductListDTOSchema } from '@/shared/api/endpoints/product/get-product-list';
import { ProductSearchDTOSchema } from '@/shared/api/endpoints/product/get-product-search';
import {
  UpdateProductBodySchema,
  UpdateProductDTOSchema,
} from '@/shared/api/endpoints/product/update-product';
import {
  UpdateProductStatusBodySchema,
  UpdateProductStatusDTOSchema,
} from '@/shared/api/endpoints/product/update-product-status';
import { DeleteProductDTOSchema } from '@/shared/api/endpoints/product/delete-product';
import {
  UploadProductImagesBodySchema,
  UploadProductImagesDTOSchema,
} from '@/shared/api/endpoints/product/upload-product-images';
import { SellerProfileResponseSchema } from '@/shared/api/endpoints/seller/get-seller-profile';
import { SellerProductsResponseSchema } from '@/shared/api/endpoints/seller/get-seller-products';
import {
  CookieClient,
  ErrorEnvelope,
  envelope,
  loginAsMember,
} from './support';

describe('마켓 API 계약 (상품 등록 → 목록·검색·상세 → 수정·상태변경·삭제, 판매자 상점)', () => {
  it('상품 전체 흐름', async () => {
    const { browser, uuid } = await loginAsMember('마켓');
    const keyword = `계약${Date.now().toString(36)}`;

    // 이미지 업로드 URL 발급 + PUT (build-product-body.ts 흐름)
    const urls = await browser.request(
      'POST',
      '/api/v1/products/upload-urls',
      UploadProductImagesBodySchema.parse({ imageType: 'main', imageCount: 1 })
    );
    const [main] = envelope(UploadProductImagesDTOSchema).parse(urls.body).data
      .uploadUrls;
    const put = await fetch(main.uploadUrl, {
      method: 'PUT',
      body: new Uint8Array([1, 2, 3]),
      headers: { 'Content-Type': 'image/webp' },
    });
    expect(put.ok).toBe(true);

    // 등록: 프론트 요청 스키마를 통과하는 바디로 보낸다
    const body: CreateProductBody = CreateProductBodySchema.parse({
      title: `${keyword} 세트`,
      price: 35000,
      description: '<p>설명</p><img src="https://img.example/a.webp">',
      priceNegotiable: true,
      shippingType: 'separate',
      standardShipping: 3000,
      directTradeEnabled: 'possible',
      directTradeLocation: '서울 동대문구',
      directTradePlace: '용두역',
      mainImageUrl: main.imageUrl,
    });
    const created = await browser.request(
      'POST',
      `/api/v1/products?uuid=${uuid}`,
      body
    );
    expect(created.status).toBe(200);
    const { id } = envelope(CreateProductDTOSchema).parse(created.body).data;

    // 비로그인 목록·검색·상세 (서버 컴포넌트의 serverFetch는 토큰 없이 호출한다)
    const anonymous = new CookieClient();
    const list = await anonymous.request('GET', '/api/v1/products?page=1');
    const listed = envelope(ProductListDTOSchema).parse(list.body).data;
    expect(listed.products.some((p) => p.id === id)).toBe(true);

    const search = await anonymous.request(
      'GET',
      `/api/v1/products/search?keyword=${encodeURIComponent(keyword)}&page=1`
    );
    const found = envelope(ProductSearchDTOSchema).parse(search.body).data;
    expect(found.products.map((p) => p.id)).toEqual([id]);
    expect(found.products[0].badges.map((b) => b.label)).toEqual([
      '거래제안가능',
      '직거래가능',
    ]);

    const detail = await anonymous.request('GET', `/api/v1/products/${id}`);
    const parsed = envelope(ProductDetailResponseDTOSchema).parse(
      detail.body
    ).data;
    expect(parsed.product.shippingType).toBe('SEPARATE'); // ProductInfo.tsx 가 비교하는 값
    expect(parsed.seller.uuid).toBe(uuid);

    // MySQL에서도 '%'가 와일드카드로 동작하지 않아야 한다(H2 테스트만으로는 부족)
    const wildcard = await anonymous.request(
      'GET',
      `/api/v1/products/search?keyword=${encodeURIComponent(`${keyword}%`)}&page=1`
    );
    expect(
      envelope(ProductSearchDTOSchema).parse(wildcard.body).data.products
    ).toEqual([]);

    // 수정·상태 변경
    const updated = await browser.request(
      'PUT',
      `/api/v1/products/${id}?uuid=${uuid}`,
      UpdateProductBodySchema.parse({ ...body, price: 30000 })
    );
    expect(
      envelope(UpdateProductDTOSchema).parse(updated.body).data.price
    ).toBe(30000);
    const reserved = await browser.request(
      'PATCH',
      `/api/v1/products/${id}/status?uuid=${uuid}`,
      UpdateProductStatusBodySchema.parse({ status: 'RESERVED' })
    );
    expect(
      envelope(UpdateProductStatusDTOSchema).parse(reserved.body).data.status
    ).toBe('RESERVED');

    // 판매자 상점
    const seller = await anonymous.request('GET', `/api/v1/sellers/${uuid}`);
    envelope(SellerProfileResponseSchema).parse(seller.body);
    const sellerProducts = await anonymous.request(
      'GET',
      `/api/v1/sellers/${uuid}/products?page=1&size=8`
    );
    expect(
      envelope(SellerProductsResponseSchema).parse(sellerProducts.body).data
        .products[0].id
    ).toBe(id);

    // 삭제 후 404
    const deleted = await browser.request(
      'DELETE',
      `/api/v1/products/${id}?uuid=${uuid}`
    );
    expect(
      envelope(DeleteProductDTOSchema).parse(deleted.body).data.status
    ).toBe('DELETED');
    const gone = await anonymous.request('GET', `/api/v1/products/${id}`);
    expect(gone.status).toBe(404);
    expect(ErrorEnvelope.parse(gone.body).error.code).toBe('PRODUCT_NOT_FOUND');
  });

  it('남의 상품은 수정할 수 없다(403)', async () => {
    const owner = await loginAsMember('주인');
    const other = await loginAsMember('남');
    const created = await owner.browser.request('POST', '/api/v1/products', {
      title: '내 상품',
      price: 1,
      description: '',
      priceNegotiable: false,
      shippingType: 'included',
      standardShipping: 0,
      directTradeEnabled: 'impossible',
      directTradeLocation: '',
      directTradePlace: '',
      mainImageUrl: 'https://img.example/a.webp',
    } satisfies CreateProductBody);
    const { id } = envelope(CreateProductDTOSchema).parse(created.body).data;
    const res = await other.browser.request(
      'DELETE',
      `/api/v1/products/${id}?uuid=${owner.uuid}`
    );
    expect(res.status).toBe(403);
  });
});
