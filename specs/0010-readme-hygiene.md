# 0010 · README·저장소 위생

- 상태: Done (qa-reviewer APPROVE, 2026-12-17)
- 작성일: 2026-12-17
- 관련 이슈/요청: 취업 서류 검토 결과 반영

## 배경 / 목적

채용 담당자·면접관이 GitHub 첫 화면에서 "누가 무엇을 했는지, 어떻게 돌리는지"를 사실대로 볼 수 있게 한다. 애플리케이션 코드는 변경하지 않는다.

## 요구사항 (Functional Requirements)

- README에 팀 구성/역할, 실행 방법, 핵심 구현, 알려진 한계를 사실 기반으로 기재
- 기술 스택 표의 테스트 행을 실제 사용과 일치시킴
- `.claude/settings.local.json` 추적 해제 및 .gitignore 정리

## Acceptance Criteria

- [x] 1. "팀 구성과 내 역할" 섹션 (팀 2026.02~04 FE1·BE3·풀스택1, 개인 2026.07~09, server/ 는 AI 재구축 중·미배포, Zod 스키마·검증 규칙 담당)
- [x] 2. "실행 방법" (npm install, 실제 env 이름만, 데모 모드, 주요 스크립트)
- [x] 3. "핵심 구현" 3개 이내, 각 1~2줄 + 상대 경로 링크
- [x] 4. "알려진 한계" 3항목 (코드로 확인)
- [x] 5. 테스트 행을 실제와 일치
- [x] 6. settings.local.json 추적 해제 + .gitignore 추가, "cluade" 오타 수정
- [x] 7. src/, server/, package.json 등 변경 0
- [x] 8. 과장·근거 없는 수치 금지, README 150줄 이내

## 기술적 접근 방식

문서/설정 변경만 수행. 근거는 코드 grep (process.env, WithValidation, find _.test._).

## Out of Scope

- 애플리케이션 코드, package.json 변경

## 가정 / 열린 질문

- "50여 개"는 `*WithValidation` 호출 53곳 기준

## 리스크

- 없음

---

## 실행 로그

- developer: 구현 완료, 커밋 대기

## QA 판정
