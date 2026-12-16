-- 로컬 데모용 모임 (local 프로필에서만 적용). 주최자도 참가자에 넣는다.
INSERT INTO meetups (host_id, title, description, scheduled_at, location, location_detail, max_members,
                     current_members, thumbnail_url, created_at, updated_at)
SELECT u.id, m.title, m.description, m.scheduled_at, m.location, m.detail, m.max_members, 1, m.thumb, NOW(6), NOW(6)
FROM users u
JOIN (
    SELECT '서울숲 귀멸의 칼날 합동 촬영' AS title, '탄지로·네즈코 코스어 모여요' AS description,
           TIMESTAMP(DATE_ADD(CURDATE(), INTERVAL 7 DAY), '14:00:00') AS scheduled_at, '서울숲' AS location,
           '정문 앞' AS detail, 6 AS max_members, 'https://picsum.photos/seed/meetup-1/400/300' AS thumb
    UNION ALL SELECT '코믹월드 같이 가요', '입장 전 만나서 같이 들어가요',
           TIMESTAMP(DATE_ADD(CURDATE(), INTERVAL 14 DAY), '10:00:00'), '세텍', '1번 출구', 4,
           'https://picsum.photos/seed/meetup-2/400/300'
    UNION ALL SELECT '지난 원피스 촬영회', '종료된 모임 예시',
           TIMESTAMP(DATE_SUB(CURDATE(), INTERVAL 10 DAY), '13:00:00'), '여의도 한강공원', NULL, 8,
           'https://picsum.photos/seed/meetup-3/400/300'
) m
WHERE u.uuid = '00000000-0000-4000-8000-000000000001';

INSERT INTO meetup_members (meetup_id, user_id, joined_at)
SELECT m.id, m.host_id, m.created_at FROM meetups m
WHERE m.host_id = (SELECT id FROM users WHERE uuid = '00000000-0000-4000-8000-000000000001');
