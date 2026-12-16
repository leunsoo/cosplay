-- 프론트엔드 목 데이터(src/mocks)와 같은 내용의 로컬 개발용 시드
INSERT INTO events (title, description, thumbnail_url, start_date, end_date, location, location_detail, price, category, recommended, created_at, updated_at) VALUES
('코믹월드 2026 서울', '국내 최대 규모의 동인·코스프레 행사입니다.', 'https://picsum.photos/seed/event-comic/600/400', '2026-12-26', '2026-12-27', '서울 COEX 전시홀', 'B홀', 5000, '코믹', TRUE, NOW(6), NOW(6)),
('서울 애니 페스타 2026', '애니메이션 팬을 위한 축제', 'https://picsum.photos/seed/event-festa/600/400', '2026-12-12', '2026-12-20', '서울 DDP 아트홀', NULL, 8000, '애니메이션', FALSE, NOW(6), NOW(6)),
('코스일레니엄 서울 2026', '코스프레 전문 행사', 'https://picsum.photos/seed/event-cos/600/400', '2026-11-14', '2026-11-15', '킨텍스 제2전시장', NULL, 6000, '코스프레', FALSE, NOW(6), NOW(6));

INSERT INTO event_schedules (event_id, content, date, time) VALUES
(1, '입장 시작', '2026-12-26', '10:00:00'),
(1, '코스프레 퍼레이드', '2026-12-26', '14:00:00');

INSERT INTO banners (display_order, image_url, link_url, title, description, event_id, created_at, updated_at) VALUES
(1, 'https://picsum.photos/seed/banner-comic/1200/400', '/events/1', '코믹월드 2026 서울', '12월 26일, COEX에서 만나요', 1, NOW(6), NOW(6)),
(2, 'https://picsum.photos/seed/banner-festa/1200/400', '/events/2', '서울 애니 페스타 2026', '지금 진행 중', 2, NOW(6), NOW(6));

INSERT INTO notices (title, content, important, view_count, created_at, updated_at) VALUES
('[공지] LLOWA 서비스 이용 약관 개정 안내', '이용 약관이 개정되었습니다.', TRUE, 0, NOW(6), NOW(6)),
('[안내] 마켓 서비스 점검 안내', '점검 시간 동안 마켓 이용이 제한됩니다.', FALSE, 0, NOW(6), NOW(6));
