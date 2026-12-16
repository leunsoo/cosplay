# 0007 · 백엔드 7단계: 배포 준비 (Docker)

- 상태: Approved
- 작성일: 2026-12-16
- 관련 이슈/요청: LLOWA 풀스택 확장. 실제 클라우드 배포는 사용자 확인 후(유료 여부·계정 생성)

## 요구사항

- 서버 운영 이미지: 멀티 스테이지 빌드, JRE 실행, 비root, amd64·arm64 베이스
- 운영 compose: MySQL(외부 포트 없음, 볼륨) + 서버 + Caddy(도메인으로 HTTPS 자동 발급), 필수 환경변수 누락 시 기동 거부
- 환경변수 예시 파일(비밀값 없음), README 배포 절차
- CI: 이미지 빌드와 compose 설정 검사

## Acceptance Criteria

- [x] 로컬 Docker에서 운영 구성 기동: MySQL 8.4에 V1~V6 마이그레이션, 서버 기동, Caddy HTTPS `GET /api/v1/banners` 200, `/ws/chat/info` 200
- [x] 운영 프로필에서 dev-login 404, 컨테이너 uid 10001(비root), MySQL 포트 미노출
- [x] 필수 환경변수 누락 시 `docker compose config`가 실패
- [x] `.env`는 git에서 제외, 예시 파일에 비밀값 없음
- [x] CI에 `docker` 잡 추가(이미지 빌드 + compose 검사)
- [x] 기존 테스트·계약 테스트 영향 없음(서버 코드 변경 없음)

## Out of Scope

- 실제 클라우드 리소스 생성·배포, 프론트(Vercel) 환경변수 변경

---

## 실행 로그

- 2026-12-16 마스터 AI: 이 개발 환경은 TLS 프록시 때문에 컨테이너 안 Gradle 다운로드가 막혀, 빌드 스테이지는 CI 잡으로 검증하고 실행 스테이지는 호스트에서 만든 jar로 같은 이미지를 구성해 운영 compose 전체를 기동·확인함

- QA 권고 반영: healthcheck가 root 비밀번호를 compose 치환 대신 컨테이너 환경변수로 읽음(`docker inspect`에 미노출 확인), `.dockerignore`에 `.env`, 컨테이너 메모리 한도(2GB VM 기준 서버 900m·MySQL 600m, 힙은 한도의 70%), 로그 로테이션(10MB×3), Caddy `/config` 볼륨·443/udp, 업로드 빈 본문(폼 형식 포함) 400 거절 + 테스트. 재기동 확인: banners 200, MySQL healthy

## QA 판정

- 2026-12-16 qa-reviewer: **APPROVE** (AC 6/6, 서명 URL 업로드·재시작 후 데이터 유지·자동 재기동·KST 직접 확인). 빌드 스테이지는 CI `docker` 잡으로 확인
