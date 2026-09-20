# cosplay (LLOWA) — CLAUDE.md

## 프로젝트 개요

- Next.js 16(App Router) + React 19 + TypeScript, Tailwind CSS v4
- 상태 관리: Zustand(클라이언트), TanStack Query(서버 상태), React Hook Form + Zod(폼)
- 아키텍처: FSD(Feature-Sliced Design) — `src/shared` → `src/entities` → `src/features` → `src/widgets` → `src/_app`/`src/_pages`
- 테스트: Vitest + Testing Library, Storybook(+ a11y addon), Playwright, MSW(API 모킹)
- 패키지 매니저: npm

이미 `.claude/skills/`에 다음 스킬이 연결되어 있습니다. FSD/Next.js/React 세부 규칙은 아래 서브에이전트들이 필요할 때 이 스킬을 직접 열어서 참고합니다 (중복 설명하지 않음):
`feature-sliced-design`, `next-best-practices`, `next-cache-components`, `vercel-composition-patterns`, `vercel-react-best-practices`

## 자주 쓰는 명령어

| 목적                             | 명령어                                        |
| -------------------------------- | --------------------------------------------- |
| 테스트 (1회 실행, 에이전트/CI용) | `npm run test:run`                            |
| 린트                             | `npm run lint` (자동수정: `npm run lint:fix`) |
| 빌드                             | `npm run build`                               |
| 포맷 확인                        | `npm run format:check`                        |

`npm run test`, `npm run storybook`은 watch/서버 모드라 에이전트 자동 검증에는 쓰지 않습니다.

## 멀티 에이전트 개발 워크플로우

이 프로젝트에는 "기획 → 개발 → QA → 문서화"를 서브에이전트로 자동화하는 워크플로우가 설정되어 있습니다.
자세한 설명은 `docs/multi-agent-devflow.md`를 참고하세요. 메인 세션(마스터 AI)은 아래 4개
서브에이전트를 순서대로(또는 필요시 병렬로) 호출해 파이프라인을 조율합니다.

| 에이전트      | 역할                       | 산출물                | 도구                                  | 모델   |
| ------------- | -------------------------- | --------------------- | ------------------------------------- | ------ |
| `planner`     | 요구사항을 명세서로 구체화 | `specs/NNNN-*.md`     | Read, Grep, Glob, WebSearch, WebFetch | sonnet |
| `developer`   | 명세서대로 구현            | 코드 변경 + 근거 로그 | Read, Write, Edit, Bash, Grep, Glob   | sonnet |
| `qa-reviewer` | 독립적 검증 (읽기 전용)    | 승인/반려 판정 + 근거 | Read, Grep, Glob, Bash(읽기 전용)     | opus   |
| `doc-writer`  | 작업 내용 문서화           | `docs/wiki/*.md`      | Read, Write, Grep, Glob               | haiku  |

```
사용자 요청
   │
   ▼
[planner]  ── specs/NNNN-*.md 작성 (요구사항 + Acceptance Criteria 체크리스트)
   │
   ▼
[developer] ── 체크리스트 항목을 하나씩 구현, 항목마다 "근거"(테스트 결과/커맨드 출력) 기록
   │
   ▼
[qa-reviewer] ── 명세서 기준으로 코드를 직접 읽고 npm run test:run 등을 돌려서 검증
   │
   ├─ REJECT (구체적 근거와 함께) ──▶ developer가 수정 ──▶ 다시 qa-reviewer
   │        (같은 이슈가 2회 연속 반려되면 자동 반복을 멈추고 사용자에게 보고)
   │
   ▼ APPROVE
[doc-writer] ── docs/wiki/에 작업 요약 기록
   │
   ▼
마스터 AI가 사용자에게 최종 요약 보고
```

`/dev-pipeline` 슬래시 커맨드가 이 흐름 전체를 자동 실행합니다.

## 핵심 설계 원칙

1. **근거 기반 검증** — "됐습니다"라는 주장만으로 완료 인정 안 함. 실행 명령 + 실제 출력, 또는 파일:줄번호를 근거로 남긴다.
2. **읽기 전용 검증자** — `qa-reviewer`에는 Write/Edit 도구 자체가 없다.
3. **자동 반복 + 에스컬레이션** — 같은 이슈 2회 연속 반려 또는 전체 3회 초과 시 루프 중단, 사용자 보고.
4. **비용 최적화** — haiku(단순 요약) / sonnet(일반 개발) / opus(핵심 검증)로 모델 분리.
5. **병렬 처리는 신중하게** — 독립적인 하위 작업일 때만, 비용 2배 트레이드오프를 감안해서 사용.
6. **핵심 설정 파일 보호** — `README.md`, `package.json` 등은 명세서에 명시적으로 포함되지 않는 한 함부로 수정하지 않는다.

## 마스터 AI(메인 세션)가 지켜야 할 것

- 직접 코드를 작성하기보다 `developer`에게 위임을 우선한다 (사소한 한두 줄 수정까지 매번 부를 필요는 없음).
- `qa-reviewer`의 APPROVE 없이 "완료"로 보고하지 않는다.
- 같은 이슈로 반복 반려되면 즉시 사용자에게 알리고 지시를 구한다.
- 각 단계 결과(명세서 경로, 근거, QA 판정, 위키 링크)를 투명하게 공유한다.
