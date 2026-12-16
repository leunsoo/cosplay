# 0006 · 백엔드 6단계: 찜·최근 본 상품·최근 검색어·Q&A

- 상태: Approved
- 작성일: 2026-12-16
- 관련 이슈/요청: LLOWA 풀스택 확장, 0005(채팅) 이후 단계

## 배경 / 목적

프론트의 찜(`favorite-product|event|meetup`), 마켓 사이드바의 최근 본 상품(`recently-viewed`)·최근 검색어(`search-keywords`), 1:1 문의 게시판(`qna`)을 프론트 수정 없이 실제 서버로 동작시킨다.

## 요구사항 (Functional Requirements)

- 찜: `/api/v1/users/{uuid}/favorites|favorite-events|favorite-meetups` 목록·추가, `/{id}` 취소, `/{id}/status` 상태. `{uuid}`는 로그인한 본인만
- 최근 본 상품: `POST /api/v1/recently-viewed {uuid, productId}`(data: null), `GET|DELETE ?uuid=` — 최신순 20개
- 최근 검색어: 로그인 상태로 `GET /api/v1/products/search` 첫 페이지를 부르면 기록, `GET /api/v1/search-keywords?uuid=`, `DELETE /{id}?uuid=`, `DELETE ?uuid=` — 최신순 10개
- Q&A: `GET /api/v1/qna-posts`, `GET /{id}`(공개), `POST`, `PUT {id,title,content}`, `DELETE /{id}`(작성자만). 작성·수정·삭제 응답은 글 ID 문자열
- 탈퇴 시 찜·최근 본 상품·검색어 삭제, 상품 찜 수 복구. 문의글은 남고 작성자는 "탈퇴한 회원"
- 지원하지 않는 HTTP 메서드는 405(0005 QA 권고)

## Acceptance Criteria

- [x] `cd server && ./gradlew test` 전부 통과 (95개, 신규 FavoriteHistoryQnaApiTest 10개)
- [x] `./server/scripts/verify.sh` 통과(계약 25개), 계약 테스트가 프론트 Zod 스키마와 화면 매퍼(product-list, market-sidebar, favorite-event, favorite-meetup)로 검증
- [x] 찜 추가·취소는 멱등, 상품 찜 수는 실제로 바뀐 경우에만 증감. 같은 회원 동시 8건에도 1, 서로 다른 회원 12명 동시 찜·취소(MySQL)도 전부 200·찜 수 정확
- [x] 남의 찜·기록 조회·변경 403, 남의 검색어 삭제 404, 비로그인 401, 없는 대상 404
- [x] 최근 본 상품: 다시 보면 맨 앞, 20개 초과분 삭제, 중복 없음. 응답 `"data": null`
- [x] 검색어: 같은 검색어는 한 번만(공백 정리), 10개 유지, 비로그인·2페이지 이후는 기록 안 함, 기록 실패가 검색을 막지 않음
- [x] Q&A: 누구나 조회, 작성자만 수정·삭제, 답변 여부(isAnswer)·답변 시각
- [x] 모임 삭제 시 모임 찜 삭제, 탈퇴 시 개인 기록 삭제·찜 수 복구
- [x] 프론트 `src/` 수정 없음

## Out of Scope

- 운영자 답변 작성 API(관리자 화면 없음. 로컬 데모는 V1003 시드)

---

## 실행 로그

- 2026-12-16 마스터 AI: 구현, 서버 테스트 95개, verify.sh(계약 테스트 24개) 통과 → qa-reviewer 검증 요청

- 2026-12-16 QA 반려 반영: 여러 회원 동시 찜 시 MySQL 데드락(INSERT의 FK 공유 잠금 → UPDATE 배타 잠금) → 찜 추가·취소 전에 상품 행을 `SELECT ... FOR UPDATE`로 먼저 잠가 잠금 순서 통일. MySQL 계약 테스트(12명 동시 찜·취소) 추가: 잠금을 빼면 실패, 넣으면 통과함을 확인. 서버 95개, verify.sh 25개 통과

## QA 판정

- 2026-12-16 qa-reviewer: REJECT (서로 다른 회원 동시 찜 시 MySQL 데드락으로 500) → 수정 후 재검증 요청
- 2026-12-16 qa-reviewer 2차: **APPROVE** (AC 9/9 PASS, MySQL에서 회원 40명 동시 찜·취소 반복 재현 시 500·데드락 0건). 참고 권고: 찜 상품이 겹치는 두 회원의 동시 탈퇴는 이론상 데드락 가능(저위험, 후속 과제)
