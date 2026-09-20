# 멀티 에이전트 개발 워크플로우 가이드

Claude Code 서브에이전트로 구현한 "기획 → 개발 → QA → 문서화" 자동화 워크플로우입니다.
설치된 구성 요소는 다음과 같습니다.

```
.claude/
├── agents/
│   ├── planner.md       # 기획: 요구사항 → 명세서
│   ├── developer.md     # 개발: 명세서 → 구현 (+근거 기록)
│   ├── qa-reviewer.md   # 검증: 읽기 전용, 독립 검증 (+근거 기록)
│   └── doc-writer.md    # 문서화: 위키 갱신
└── commands/
    └── dev-pipeline.md  # /dev-pipeline 슬래시 커맨드
specs/                   # 명세서. 각 파일 하단에 "실행 로그", "QA 판정" 섹션 포함
docs/wiki/               # 완료된 작업의 위키 기록
CHANGELOG.md             # doc-writer가 QA 승인마다 [Unreleased]에 한 줄씩 추가
CLAUDE.md                # 전체 운영 원칙 (프로젝트 루트)
```

## 사용법

```
/dev-pipeline 로그인 페이지에 "비밀번호를 잊으셨나요" 링크와 재설정 플로우를 추가해줘
```

이렇게 호출하면 마스터 AI(메인 세션)가 planner → developer → qa-reviewer(반려 시 재작업 루프)
→ doc-writer 순서로 서브에이전트를 자동 호출하고, 각 단계 결과를 중간보고 하며 진행합니다.

서브에이전트를 개별적으로 부르고 싶다면 자연어로 요청해도 description 기반으로 자동 트리거됩니다.
(예: "이 기능 명세서부터 써줘" → planner, "명세서 0007대로 구현해줘" → developer)

### 에이전트 간 통신 로그는 어디에 남는가

`/dev-pipeline` 진행 중에는 각 단계마다 아래 같은 압축된 핸드오프 로그가 남습니다
(형식은 `.claude/commands/dev-pipeline.md`의 "진행 중 통신 로그 남기기" 참고).

```
[master → planner] 지시: "<요청 요약>"
[planner → master] 응답: specs/000X-*.md 작성 완료 (...)
[master] 검토 결과: 이상 없음 → developer에게 전달
...
```

이 로그는 **두 곳에 남습니다**:
1. **대화창(Claude Code 화면)** — 진행되는 동안 실시간으로 표시됩니다. 다만 세션을 닫거나
   대화가 길어지면 스크롤로 다시 찾기 번거로울 수 있습니다.
2. **`specs/NNNN-*.md` 파일 하단의 "## 실행 로그" 섹션** — 마스터 AI가 같은 내용을 그대로
   파일에도 append합니다. 세션이 끝난 뒤에도 해당 명세서 파일만 열면 그 작업의 전체 진행
   과정(무엇을 지시했고 무엇을 돌려받았는지)을 다시 확인할 수 있습니다.

단, 이건 **마스터 AI와 서브에이전트 사이에 오간 지시/응답 요약**이지, 서브에이전트 내부에서
실제로 몇 번 파일을 읽고 검색했는지 같은 세부 과정은 아닙니다(서브에이전트는 컨텍스트가
격리돼 있어 마스터도 그 세부 과정은 알 수 없습니다). 내부 과정까지 보고 싶다면 Claude Code
화면에서 해당 서브에이전트 호출 블록을 직접 펼쳐서 확인해야 합니다.

## 이 프로젝트에 맞게 채워진 부분

- 패키지 매니저 npm, 테스트/린트/빌드 명령이 `developer.md`/`qa-reviewer.md`에 실제 값으로
  들어가 있습니다 (`npm run test:run`, `npm run lint`, `npm run build`).
- FSD 레이어 구조(`src/shared` → `entities` → `features` → `widgets` → `_app`/`_pages`)와
  이미 설치된 스킬(`feature-sliced-design`, `vercel-react-best-practices` 등)을 참고하도록
  안내되어 있습니다.
- `CHANGELOG.md`를 새로 만들어뒀습니다. `doc-writer`는 QA 승인마다 `## [Unreleased]` 아래
  알맞은 카테고리(Added/Changed/Fixed)에 한 줄을 추가하며, 버전 번호 태깅은 하지 않습니다
  (릴리스 시점은 사람이 결정).
- **Storybook story는 기본적으로 만들지 않습니다.** `developer`는 컴포넌트가 `src/shared/ui`의
  재사용 가능한 디자인 시스템 컴포넌트이거나, 명세서에 여러 상태/반응형 확인이 명시적으로
  요구된 경우에만 story를 새로 만듭니다. `qa-reviewer`는 Write 도구가 없어 story를 새로 만들 수
  없고, 이미 있는 story만 검증에 활용합니다. 그 외의 모든 컴포넌트는 story 없이 코드 리뷰로만
  검증됩니다 — 컴포넌트마다 무조건 Storybook을 만들지 않도록 의도적으로 제한해뒀습니다.

## 사용 시 권장 순서

1. 새 git 브랜치에서 시작 (developer가 직접 파일을 쓰고 고칩니다)
2. 스코프의 기능 하나로 `/dev-pipeline` 시험
3. 생성된 `specs/000X-*.md`와 QA 판정 표(근거 포함 여부)를 직접 확인
4. `git diff`로 최종 검토 후 커밋
5. 신뢰가 쌓이면 스코프를 넓히고, 필요하면 각 에이전트의 `model:` 값(haiku/sonnet/opus)을 조정

## 한계

- 소프트웨어 기능 개발 전용으로 설계됨. "~~를 조사해줘" 같은 순수 리서치 요청에 `/dev-pipeline`을
  쓰면 각 단계가 억지로 개발 파이프라인 형식에 맞춰지면서 결과 품질이 떨어질 수 있습니다.
