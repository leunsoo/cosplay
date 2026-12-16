DELETE FROM event_schedules; DELETE FROM events; DELETE FROM banners; DELETE FROM notices;
ALTER TABLE events ALTER COLUMN id RESTART WITH 1;
ALTER TABLE notices ALTER COLUMN id RESTART WITH 1;
INSERT INTO events (title, description, thumbnail_url, start_date, end_date, location, location_detail, price, category, recommended, created_at, updated_at) VALUES
('예정 행사', NULL, 'https://img/1', '2026-12-26', '2026-12-27', 'COEX', NULL, 5000, '코믹', TRUE, NOW(), NOW()),
('진행 행사', '설명', 'https://img/2', '2026-12-12', '2026-12-20', 'DDP', '아트홀', 8000, '애니메이션', FALSE, NOW(), NOW()),
('종료 행사', NULL, 'https://img/3', '2026-11-14', '2026-11-15', '킨텍스', NULL, 6000, '코스프레', FALSE, NOW(), NOW());
INSERT INTO event_schedules (event_id, content, date, time) VALUES
(1, '퍼레이드', '2026-12-26', '14:00:00'),
(1, '입장', '2026-12-26', '10:00:00');
INSERT INTO notices (title, content, important, view_count, created_at, updated_at) VALUES
('일반 공지', '본문', FALSE, 0, '2026-12-10 10:00:00', NOW()),
('중요 공지', '본문', TRUE, 3, '2026-12-01 10:00:00', NOW());
