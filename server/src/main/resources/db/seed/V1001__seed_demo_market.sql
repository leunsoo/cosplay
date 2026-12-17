-- 로컬 데모용 판매자와 상품 (local 프로필에서만 적용)
INSERT INTO users (uuid, provider, provider_id, role, nickname, name, gender, introduction, created_at, updated_at)
VALUES ('00000000-0000-4000-8000-000000000001', 'DEV', 'demo-seller', 'MEMBER', '코스마켓', '데모판매자', 'WOMAN',
        '코스프레 의상을 사고팝니다.', NOW(6), NOW(6));

INSERT INTO products (seller_id, title, price, description, main_image_url, price_negotiable, shipping_type,
                      standard_shipping, direct_trade_enabled, direct_trade_location, direct_trade_place, status,
                      view_count, favorite_count, created_at, updated_at)
SELECT u.id, p.title, p.price, p.description, p.img, p.nego, p.ship, p.fee, p.direct, p.loc, p.place, p.status, 0, 0,
       p.created, p.created
FROM users u
JOIN (
    SELECT '에렌 예거 조사병단 의상 세트' AS title, 35000 AS price, '<p>2회 착용, 세탁 완료</p>' AS description,
           'https://picsum.photos/seed/prod-eren/400/400' AS img, TRUE AS nego, 'SEPARATE' AS ship, 3000 AS fee,
           TRUE AS direct, '서울 동대문구' AS loc, '용두역' AS place, 'SELLING' AS status,
           TIMESTAMP('2026-12-01 10:00:00') AS created
    UNION ALL SELECT '제로투 드레스 풀세트', 58000, '<p>가발 포함</p>', 'https://picsum.photos/seed/prod-zerotwo/400/400',
           FALSE, 'INCLUDED', NULL, FALSE, NULL, NULL, 'SELLING', TIMESTAMP('2026-12-03 10:00:00')
    UNION ALL SELECT '나루토 코스프레 세트', 42000, '<p>M 사이즈</p>', 'https://picsum.photos/seed/prod-naruto/400/400',
           TRUE, 'SEPARATE', 4000, TRUE, '서울 성동구', '왕십리역', 'RESERVED', TIMESTAMP('2026-12-05 10:00:00')
    UNION ALL SELECT '탄지로 하오리', 38000, '<p>새상품</p>', 'https://picsum.photos/seed/prod-tanjiro/400/400',
           FALSE, 'INCLUDED', NULL, TRUE, '서울 동대문구', '청량리역', 'SOLD', TIMESTAMP('2026-12-07 10:00:00')
) p
WHERE u.uuid = '00000000-0000-4000-8000-000000000001';
