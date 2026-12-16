-- 로컬 데모용 1:1 문의 (local 프로필에서만 적용). 답변 작성 화면은 아직 없어 답변은 시드로만 넣는다.
INSERT INTO qna_posts (author_id, title, content, answer, answered_at, created_at, updated_at)
SELECT u.id, q.title, q.content, q.answer, q.answered_at, NOW(6), NOW(6)
FROM users u
JOIN (
    SELECT '행사 등록은 어떻게 하나요?' AS title, '직접 주최하는 행사를 올리고 싶어요.' AS content,
           '현재는 운영팀이 공식 행사를 등록하고 있습니다. 개인 모임은 모임 메뉴에서 만들 수 있어요.' AS answer,
           NOW(6) AS answered_at
    UNION ALL SELECT '거래 중 문제가 생겼어요', '판매자가 연락이 없습니다.', NULL, NULL
) q
WHERE u.uuid = '00000000-0000-4000-8000-000000000001';
