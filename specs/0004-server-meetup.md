# 0004 · 백엔드 4단계: 모임

- 상태: Approved
- 작성일: 2026-12-16
- 관련 이슈/요청: LLOWA 풀스택 확장, 0003(마켓) 이후 단계

## 배경 / 목적

프론트 모임 화면(`src/_pages/event/meetup-*`)이 호출하는 모임 API를 프론트 수정 없이 지원한다.

## 요구사항 (Functional Requirements)

- `GET /api/v1/meetups?status=ALL|ONGOING|CLOSED`, `GET /api/v1/meetups/{id}`, `GET /api/v1/meetups/{id}/members` (공개)
- `POST /api/v1/meetups` → 모임 ID(number), `PUT/DELETE /api/v1/meetups/{id}` (주최자만)
- `POST /api/v1/meetups/{id}/join`, `DELETE /api/v1/meetups/{id}/join` (회원)
- `POST /api/v1/meetups/presigned-url {filename}` → `{uploadUrl, imageUrl}`
- 상태: 모임 날짜가 지나면 CLOSED, 아니면 ONGOING (프론트 favorite-meetup mapper 기준과 동일)

## Acceptance Criteria

- [x] `cd server && ./gradlew test` 전부 통과
- [x] `./server/scripts/verify.sh` 통과, 모임 계약 테스트가 프론트 응답 스키마와 실제 등록 폼 매퍼(`mapFormDataToCreateMeetupBody`)로 검증
- [x] 주최자가 첫 참가자(currentMembers 1, 멤버 목록 첫 번째)
- [x] 정원 초과·종료 모임·중복 참가 거절(409), 주최자 탈퇴 거절, 동시 참가 시에도 정원 초과 없음
- [x] 주최자 외 수정·삭제 403, 정원을 현재 인원보다 줄이면 409, 지난 일시로 생성 불가
- [x] 폼에서 입력한 한국 시각이 응답에서 같은 시각으로 표시(UTC 왕복)
- [x] 삭제 시 참가자도 함께 삭제
- [x] 프론트 `src/` 수정 없음

## Out of Scope

- 모임 그룹 채팅(5단계), 모임 찜(6단계)

---

## 실행 로그

- 2026-12-16 마스터 AI: 구현, 서버 테스트 72개, verify.sh(계약 테스트 14개) 통과, local 데모 시드(V1002) 추가. 계약 테스트는 TZ=Asia/Seoul(vitest.contract.config.ts) → qa-reviewer 검증 요청

## QA 판정

- 2026-12-16 qa-reviewer: **APPROVE** (AC 8/8 PASS)
- 후속 반영: QA 권고 중 수정 시에도 지난 일시 거절, 종료된 모임의 수정·탈퇴 거절(MEETUP_CLOSED) 반영 + 테스트 추가(서버 73개, verify.sh 통과)
