# 0003 · 백엔드 3단계: 마켓(중고 거래 상품)

- 상태: Approved
- 작성일: 2026-12-16
- 관련 이슈/요청: LLOWA 풀스택 확장, 0002(회원·인증) 이후 단계

## 배경 / 목적

프론트 마켓 화면(`src/_pages/market/**`)이 호출하는 상품·판매자 API를 프론트 수정 없이 지원한다.

## 요구사항 (Functional Requirements)

- `GET /api/v1/products?page=` (12개씩, 최신순, 삭제 제외), `GET /api/v1/products/search?keyword=&page=` (10개씩, 제목 부분 일치)
- `GET /api/v1/products/{id}`: 상세 + 판매자 + 판매자의 다른 상품(최대 3개), 조회 시 조회수 +1
- `POST /api/v1/products`, `PUT /api/v1/products/{id}`, `PATCH /api/v1/products/{id}/status`, `DELETE /api/v1/products/{id}` (회원, 본인 상품만)
- `POST /api/v1/products/upload-urls {imageType, imageCount}` → `{uploadUrls: [{uploadUrl, imageUrl}]}`
- `GET /api/v1/sellers/{uuid}`, `GET /api/v1/sellers/{uuid}/products?page=&size=`
- 목록 배지: 거래제안가능(가격 제안), 배송비포함, 직거래가능

## Acceptance Criteria

- [x] `cd server && ./gradlew test` 전부 통과
- [x] `./server/scripts/verify.sh` 통과, 마켓 계약 테스트가 프론트 Zod 스키마(요청·응답) 전부로 검증
- [x] 상세 `shippingType`이 `SEPARATE`/`INCLUDED` (ProductInfo.tsx, ProductEditPage.tsx와 일치)
- [x] 다른 회원의 상품 수정·상태 변경·삭제 403 (`?uuid=` 위조 무시), 비회원 401, TEMP 403
- [x] 상품 설명 HTML에서 스크립트·이벤트 핸들러·javascript: 링크 제거
- [x] 검색어의 `%`, `_`는 와일드카드로 동작하지 않음
- [x] 삭제된 상품은 목록·검색·상세·판매자 상점에서 제외
- [x] 프론트 `src/` 수정 없음

## Out of Scope

- 찜 수(favoriteCount)는 6단계에서 갱신, 검색어 저장은 6단계, `economyShippingAvailable`은 입력 항목이 없어 항상 false

---

## 실행 로그

- 2026-12-16 마스터 AI: 구현, 서버 테스트 60개, verify.sh(계약 테스트 13개) 통과, local 데모 시드(V1001) 추가 → qa-reviewer 검증 요청

- 2026-12-16 qa-reviewer 1차: REJECT — 계약 테스트가 요청 스키마(UpdateProductBody·UpdateProductStatusBody·UploadProductImagesBody)를 쓰지 않음
- 2026-12-16 마스터 AI: 세 요청 바디를 프론트 스키마로 parse 후 전송, MySQL에서 `%` 검색 계약 테스트 추가. 권고 반영: mainImageUrl http(s)만 허용, TEMP 계정 상점 404. 서버 테스트 62개, verify.sh 통과 → 재검증 요청

## QA 판정

- 2026-12-16 qa-reviewer 2차: **APPROVE** (AC 8/8 PASS, 이전 반려 해소, 회귀 없음)
