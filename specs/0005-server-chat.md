# 0005 · 백엔드 5단계: 채팅 (STOMP)

- 상태: Approved
- 작성일: 2026-12-16
- 관련 이슈/요청: LLOWA 풀스택 확장, 0004(모임) 이후 단계

## 배경 / 목적

프론트의 거래 1:1 채팅(`src/shared/api/endpoints/chat`, `src/shared/stomp`)과 행사·모임 그룹 채팅(`event-chat`, `meetup-chat`, `use-group-chat.ts`)을 실제 서버로 동작시킨다.

## 요구사항 (Functional Requirements)

- WebSocket: SockJS `/ws/chat`, 앱 prefix `/app`, 브로커 `/topic`·`/queue`, 사용자 prefix `/user`
- 거래 채팅 REST `/api/v1/chat`: 방 생성(같은 상품·구매자는 같은 방), `rooms`(내 목록, 마지막 메시지·안 읽은 수), `rooms/resolve`, `rooms/{id}`, `rooms/{id}/leave`, `messages/room/{id}?before`, `PATCH messages/read`, `messages/image-upload-url`
- 거래 채팅 STOMP: `/app/chat.rooms.{roomId}.send` → `/topic/chat.rooms.{roomId}`(방) + 두 참여자의 `/topic/chat.lists.{uuid}`(목록 갱신)
- 그룹 채팅: `/api/v1/{events|meetups}/{id}/chat/room|messages|active-count`, STOMP `/app/{events|meetups}.{id}.chat.send` → `/topic/{events|meetups}.{id}.chat`, 접속자 수 `/topic/...chat.active`
- 인증: STOMP CONNECT의 `Authorization: Bearer` (없으면 익명 = 그룹 채팅 읽기만). 프론트는 연결 직전 스토어 토큰(만료 시 재발급)을 넣는다

## Acceptance Criteria

- [x] `cd server && ./gradlew test` 전부 통과 (85개, ChatFlowTest 12개)
- [x] `./server/scripts/verify.sh` 통과, 채팅 계약 테스트가 실제 STOMP 연결로 프론트 Zod 스키마(수신 payload·REST DTO)와 매퍼를 검증
- [x] 같은 방을 동시에 만들어도(더블 클릭) 모든 요청이 같은 방을 받음(MySQL 계약 테스트 포함)
- [x] 본인 상품에는 채팅 불가, 구매자 uuid 위조 불가, 참여자가 아니면 방 조회·구독 불가
- [x] 남의 채팅 목록 토픽 구독 불가, `/topic/**`으로 직접 SEND해 메시지 위조 불가
- [x] 잘못된 토큰으로 CONNECT하면 ERROR 프레임으로 즉시 거절(시간 초과가 아님)
- [x] 이미지 메시지는 http(s) URL만, 메시지 1000자 제한
- [x] 모임 그룹 채팅은 멤버만, 종료된 모임은 전송 불가. 행사 채팅은 회원 누구나, 익명은 읽기만
- [x] 접속자 수가 구독·해제에 따라 실시간 반영, 한 세션의 중복 구독은 한 명
- [x] 모임 삭제 시 그룹 채팅방도 삭제
- [x] 프론트 변경은 `src/shared/stomp`(CONNECT 헤더에 토큰)만, 단위 테스트 포함

## Out of Scope

- 여러 서버 간 메시지 전달(외부 브로커), 푸시 알림, 그룹 채팅 이미지

---

## 실행 로그

- 2026-12-16 마스터 AI: 구현, 서버 테스트 81개, verify.sh(계약 테스트 18개) 통과. 계약 테스트가 "잘못된 토큰 CONNECT가 응답 없이 멈춤"과 그룹 채팅 메시지 `type` 누락을 발견해 수정 → qa-reviewer 검증 요청

- 2026-12-16 QA 반려 반영: 1:1 방 동시 생성 시 400 → 바깥 트랜잭션 제거 후 충돌 시 새 트랜잭션에서 재시도(기존 방 반환), lint 1건, 계약 테스트에 화면 매퍼(product-chat, meetup-detail, event-detail) 검증 추가. 권고 반영: 접속자 수를 구독 단위 원본에서 세션 수로 계산(중복 구독·빈 키 문제 해결), 종료 모임 전송·모임 삭제 시 방 삭제·1000자 경계 테스트 추가. 서버 85개, verify.sh(계약 19개) 통과

## QA 판정

- 2026-12-16 qa-reviewer: REJECT (동시 방 생성 실패, lint 1건, 매퍼 검증 누락) → 수정 후 재검증 요청
- 2026-12-16 qa-reviewer 2차: **APPROVE** (AC 11/11 PASS, MySQL에서 동시 생성 최대 50건 직접 재현해 모두 같은 방). 참고 권고: 지원하지 않는 HTTP 메서드는 405로 응답(공통 처리, 6단계에서 반영)
