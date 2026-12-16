# 0009 · AWS 배포 인프라(CloudFormation)와 자동 배포

- 상태: Approved
- 작성일: 2026-12-16
- 관련 요청: 사용자 "Docker 후 AWS 작업 예정, 모든 세팅 끝내놓도록". AWS 무료 플랜(크레딧) 선택, 도메인 구입 선택(프론트=도메인 루트(Vercel), API=api.도메인).
- 선행: #12 Docker 구성, #14 actuator health

## 배경 / 목적

AWS 계정 생성과 스택 실행, 도메인 구입·DNS 등록만 사용자가 하고, 나머지는 전부 코드로 준비한다. 설계는 독립 검토를 거쳤다(아래 확정 사항).

## 확정 설계 (독립 검토 반영)

- 리전 ap-northeast-2. EC2 t3.small(무료 플랜 대상), Amazon Linux 2023 최신 AMI(SSM 파라미터 `/aws/service/ami-amazon-linux-latest/al2023-ami-kernel-default-x86_64`), gp3 20GB 암호화, IMDSv2 필수.
- Elastic IP. 보안 그룹: 80/tcp, 443/tcp, 443/udp만. SSH 없음, 접속은 SSM Session Manager(인스턴스 역할에 `AmazonSSMManagedInstanceCore`).
- ECR 리포지토리(태그 IMMUTABLE, 수명주기: 최근 5개만 유지). 인스턴스 역할은 ECR pull 권한.
- GitHub OIDC: 공급자는 조건부 생성(파라미터 `CreateGitHubOidcProvider` true/false, 기존 ARN 입력 가능). 배포 역할의 신뢰 정책 sub는 `repo:<GitHubRepo>:environment:production`. 권한은 최소: 해당 ECR 리포 push, `ecr:GetAuthorizationToken`, 해당 인스턴스에 대한 `ssm:SendCommand`(문서 `AWS-RunShellScript`), `ssm:GetCommandInvocation`, `ssm:ListCommandInvocations`.
- DB: EC2 안의 MySQL 컨테이너(RDS 아님, 비용). 백업: DLM 일일 EBS 스냅샷 7일 보관 + 매일 mysqldump를 S3 버킷에 업로드(버킷 암호화·퍼블릭 차단·14일 수명주기, `DeletionPolicy: Retain`). 인스턴스 역할에 그 버킷 PutObject만.
- 비밀값: OAuth 키는 SSM Parameter Store SecureString(`/llowa/prod/...`, 사용자가 직접 입력). DB 비밀번호와 JWT 시크릿, 스토리지 서명 키는 user-data에서 openssl로 생성해 `/opt/llowa/.env`(chmod 600)에 저장, 재생성하지 않음(이미 있으면 유지).
- 운영: CloudWatch `StatusCheckFailed_System` 알람 → EC2 자동 복구 + SNS 이메일. `StatusCheckFailed_Instance` 알람 → SNS. AWS Budgets 월 $10/$20/$30 실제 + 예측 알림(이메일 파라미터).
- user-data: swap 2GB, docker 설치·활성화, docker compose 플러그인 설치(AL2023 저장소에 없음, GitHub 릴리스 바이너리 버전 고정), `/opt/llowa`에 compose 파일·env 준비, 백업 cron(systemd timer 권장).
- 쿠키: 같은 사이트(도메인 루트 + api.도메인)이므로 `AUTH_COOKIE_SAME_SITE=Lax`. FRONTEND_BASE_URL/CORS는 `https://<도메인>`(+ `https://www.<도메인>`).
- Caddy가 `api.<도메인>` 인증서 자동 발급.

## 요구사항

1. `infra/aws/llowa.yaml`: 위 리소스 전부. 파라미터: `DomainName`(예: example.com), `ApiSubdomain`(기본 api), `AlertEmail`, `GitHubRepo`(기본 leunsoo/cosplay), `CreateGitHubOidcProvider`, `ExistingOidcProviderArn`, `InstanceType`(기본 t3.small, AllowedValues는 무료 플랜 대상만). Outputs: EIP, ECR URI, 배포 역할 ARN, 인스턴스 ID, 백업 버킷, 다음 단계 안내.
2. `infra/aws/` 스크립트: 인스턴스에서 실행되는 `deploy.sh`(인자: 이미지 태그. ECR 로그인 → pull → `SERVER_IMAGE` 교체 → `docker compose up -d` → `/actuator/health` 대기 → 실패 시 직전 태그로 롤백, 현재·직전 태그를 파일로 기록), `backup.sh`(mysqldump → gzip → S3). user-data는 이 스크립트들을 템플릿 안에 포함하거나 저장소 raw URL이 아닌 템플릿 내장 방식으로 배치(외부 다운로드 최소화).
3. 운영 compose는 기존 `server/docker-compose.prod.yml`을 재사용하되 인스턴스에서는 이미지만 쓴다(build 없이). 필요하면 오버라이드 파일 `infra/aws/compose.aws.yml`. Parameter Store 값을 env로 넣는 방법을 deploy.sh에서 처리(`aws ssm get-parameters --with-decryption`).
4. `.github/workflows/server-deploy.yml`: `workflow_run`(server-ci 성공, main 브랜치) + `workflow_dispatch`(입력: 이미지 태그 → 롤백/재배포). environment `production`. OIDC로 역할 가정(`aws-actions/configure-aws-credentials` 버전 고정), docker build → ECR push(태그 = 커밋 SHA), `aws ssm send-command` → `aws ssm wait command-executed` → 출력 확인. 저장소 변수: `AWS_REGION`, `AWS_DEPLOY_ROLE_ARN`, `ECR_REPOSITORY`, `EC2_INSTANCE_ID`(시크릿 아님, Environment variables). 변수가 없으면 job을 건너뜀(포크/미설정에서 실패하지 않게).
5. `infra/aws/README.md`(또는 `docs/deploy-aws.md`): 사용자용 단계별 절차서(한국어). AWS 가입+루트 MFA, 무료 플랜 크레딧 활동, 도메인 구입(국내 등록 대행 예: 가비아 등, 특정 업체 강요 없이), 스택 생성(콘솔 업로드), SNS·Budgets 이메일 확인, Parameter Store에 OAuth 키 입력, DNS: `api` A 레코드 → EIP, 루트·www → Vercel, Vercel 커스텀 도메인과 env(`NEXT_PUBLIC_API_BASE_URL=https://api.<도메인>`, WS URL — 프론트 코드에서 실제 env 이름 확인), Google/Kakao OAuth 리디렉트 URI, GitHub Environment `production` + 변수, 첫 배포, 롤백 방법, 비용과 삭제 방법(스택 삭제 시 S3 버킷은 남음).

## Acceptance Criteria

- [x] `cfn-lint infra/aws/llowa.yaml` 오류 0 (pip로 설치)
      근거: `pip install cfn-lint`(1.63.0) 후 `cfn-lint infra/aws/llowa.yaml` 출력 없음, exit 0. 최초 실행의 E3031 2건(Description 문자 제한)은 수정함
- [x] `actionlint` 오류 0 (새 워크플로)
      근거: `pip install actionlint-py`(1.7.12) 후 `actionlint` 저장소 전체(server-ci, server-deploy) 출력 없음, exit 0
- [x] `shellcheck` 오류 0 (deploy.sh, backup.sh, user-data 스크립트 추출본)
      근거: shellcheck 0.12.0 `shellcheck infra/aws/deploy.sh infra/aws/backup.sh` 및 user-data 추출본(`/tmp/tools/extract_ud.py`로 YAML에서 추출, `${...}`는 더미 치환) 모두 경고 0. 추출본 `bash -n` 통과
- [x] deploy.sh 로컬 리허설: 로컬 docker로 ECR/SSM 부분만 스텁하고(환경변수로 건너뛰기) 정상 배포 → health OK, 일부러 깨진 태그 → 직전 태그 롤백 확인
      근거: 리허설(아래 실행 로그 참고). tagA 배포 성공(health UP) -> tagB 성공(previous=tagA) -> 깨진 이미지(`sleep infinity`) 배포 시 compose up 실패 후 tagB로 롤백, exit 1, 서버 컨테이너 healthy 유지 -> busybox 이미지도 동일하게 롤백 -> `deploy.sh previous`로 tagA 복귀
- [x] 절차서가 템플릿 파라미터·출력 이름과 일치
      근거: infra/aws/README.md 3단계 표의 파라미터 8개(DomainName, ApiSubdomain, AlertEmail, GitHubRepo, CreateGitHubOidcProvider, ExistingOidcProviderArn, InstanceType, LatestAmiId)와 출력(ElasticIp, EcrRepositoryName, DeployRoleArn, InstanceId, BackupBucketName)이 llowa.yaml의 Parameters/Outputs와 동일. 프론트 env 이름은 `grep NEXT_PUBLIC_ src/`로 확인(API_BASE_URL, WS_URL, DEMO_MODE, KAKAO_MAP_APP_KEY)
- [x] 비밀값 커밋 0
      근거: 커밋 안 함(작업 트리 변경만). `grep -rnE "AKIA|secret_access" infra .github/workflows/server-deploy.yml` 결과 없음. DB/JWT/서명 키는 user-data에서 인스턴스 안에서 생성, OAuth 키는 Parameter Store 직접 입력, 워크플로는 OIDC(정적 키 없음)

## Out of Scope

- 실제 AWS 계정 리소스 생성(사용자), RDS, 다중 인스턴스, CloudFront.

## 리스크

- 무료 플랜 크레딧 소진 시 과금 → Budgets 알림과 삭제 절차로 대응.

---

## 실행 로그

- 2026-12-16 마스터 AI: 검토된 설계로 명세 작성, developer에게 위임.
- 2026-12-16 developer: 구현 완료. 생성 파일: `infra/aws/{llowa.yaml,deploy.sh,backup.sh,compose.aws.yml,README.md}`, `.github/workflows/server-deploy.yml`.
  - 검증기: cfn-lint 1.63.0 / actionlint 1.7.12 / shellcheck 0.12.0 모두 0건(위 체크리스트). 실제 AWS 호출 없음(자격 증명 없음).
  - docker compose 플러그인 고정: v5.7.1(로컬 docker compose v5.7.1과 동일). GitHub API가 세션에서 막혀 `gh api`로 최신 확인은 못 했고, 릴리스 자산 URL로 직접 내려받아 `.sha256` 파일과 `sha256sum` 결과가 일치(af426722...064cf)함을 확인한 뒤 user-data에 해시 검증과 함께 고정. "최신 stable"인지는 확인하지 못함.
  - 액션 버전: `git ls-remote --tags`로 최신 메이저 확인 -> actions/checkout@v4(기존 워크플로와 동일, 최신은 v7), aws-actions/configure-aws-credentials@v6, aws-actions/amazon-ecr-login@v2.
  - 리허설(`LLOWA_DIR=/tmp/rehearsal SKIP_ECR_LOGIN=1 SKIP_PULL=1 SKIP_SSM=1`, 워크플로가 만드는 tar.gz+base64 번들을 풀어서 사용, 호스트에서 `./gradlew bootJar -x test`로 만든 jar + `/tmp/rt/Dockerfile` 기반 런타임 이미지를 tagA/tagB로 태그, 깨진 이미지 2종):
    - `deploy.sh tagA`: 28초, `배포 성공: current=tagA previous=없음`, exit 0, mysql/server/caddy 컨테이너 healthy
    - `deploy.sh tagB`: `배포 성공: current=tagB previous=tagA`, exit 0
    - `deploy.sh broken`(런타임 이미지에 `sleep infinity`): `compose up 실패` -> `롤백: tagB` -> `broken 배포 실패. tagB 로 롤백했습니다`, exit 1, 이후 서버 `llowa-rehearsal/server:tagB Up (healthy)`, state는 current=tagB previous=tagA 유지
    - `deploy.sh busybox`(busybox 이미지): 같은 방식으로 tagB 롤백, exit 1
    - `deploy.sh previous`: tagA로 복귀, `current=tagA previous=tagB`
    - 잘못된 태그 `x;rm -rf /`: 형식 검증으로 즉시 거부
    - SSM 경로: `aws` 스텁(PATH)으로 Parameter Store 응답을 흉내 -> oauth.env 권한 600, 허용 목록 이름만 기록, 작은따옴표 포함 값 건너뜀, 컨테이너에서 `GOOGLE_CLIENT_SECRET`(특수문자 `$` 포함) 그대로 확인
    - `SKIP_UPLOAD=1 backup.sh`: mysqldump -> gzip -t 통과, 덤프에 `CREATE TABLE banners` 등 확인
    - 리허설 후 `docker compose down -v`, 리허설용 이미지·`/tmp` 작업 폴더 정리
  - 발견·반영: (1) 기본 compose는 `AUTH_COOKIE_SAME_SITE`, `STORAGE_SIGNING_SECRET`을 server 컨테이너에 넘기지 않아 `compose.aws.yml`에서 추가(리허설 `compose config`로 확인). (2) `aws ssm wait command-executed`는 약 100초 후 포기하므로 워크플로는 get-command-invocation을 직접 폴링(최대 20분). (3) compose up은 server healthcheck(start_period 40s + 10s x 12)를 기다리므로 깨진 이미지 롤백 판정까지 약 2.5분 걸림(SSM 타임아웃 900초 안).
  - 한계: CloudFormation 실제 배포, user-data 실제 부팅, OIDC 가정, SSM 실행은 AWS 계정이 필요해 검증하지 못함(cfn-lint 정적 검증까지).

## QA 판정

- 2026-12-16 qa-reviewer 1차: REJECT(예산 CostTypes, AMI 갱신 시 인스턴스 교체로 데이터 유실, SSM 조회 실패 미감지, 무료 플랜 설명 오류, README 단계 합쳐짐).
- 2026-12-16 수정: Budgets `IncludeCredit: false`, 별도 데이터 EBS(`DeletionPolicy/UpdateReplacePolicy: Snapshot`, Docker data-root·/opt/llowa 이전), deploy.sh 조회 결과를 변수로 받아 실패 시 중단·임시 파일 후 mv, README 무료 플랜·단계·main 브랜치 제한.
- 2026-12-16 qa-reviewer 2차: REJECT(교체 시 디스크가 기존 인스턴스에 붙어 있어 실패) → user-data 디스크 대기 60분, README에 '인스턴스 중지 → 디스크 분리 → 변경 세트 실행' 절차.
- 2026-12-16 qa-reviewer 3차: APPROVE. cfn-lint/shellcheck/actionlint 0건. 권장 보완(정리 경고·디스크 확인·실패 시 재시도 안내) README 반영.
