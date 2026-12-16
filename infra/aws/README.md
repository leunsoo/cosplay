# AWS 배포 가이드 (LLOWA)

이 폴더의 파일로 AWS에 API 서버를 올리는 방법입니다. **사용자가 직접 할 일**은 AWS 가입, 도메인 구입·DNS 등록, 스택 생성, 몇 가지 값 입력뿐이고 나머지는 코드가 처리합니다.

## 전체 구조

```
브라우저 ──> 도메인 루트(example.com) ........ Vercel (프론트)
        └─> api.example.com ................. AWS EC2 한 대 (Caddy -> API 서버 -> MySQL, 모두 Docker)

GitHub main 병합 ─> server-ci 통과 ─> server-deploy ─> 이미지를 ECR에 올림 ─> SSM으로 EC2에서 deploy.sh 실행
                                                     (health 확인 실패 시 직전 버전으로 자동 롤백)
```

| 파일                                        | 설명                                                                             |
| ------------------------------------------- | -------------------------------------------------------------------------------- |
| `llowa.yaml`                                | CloudFormation 템플릿(EC2, 고정 IP, ECR, 백업, 알람, 예산, GitHub 배포 역할)     |
| `deploy.sh`                                 | 인스턴스에서 실행. 이미지 교체, health 확인, 실패 시 롤백                        |
| `backup.sh`                                 | 인스턴스에서 매일 실행. MySQL 덤프를 S3에 업로드                                 |
| `compose.aws.yml`                           | `server/docker-compose.prod.yml` 위에 얹는 오버라이드(빌드 대신 ECR 이미지 사용) |
| `../../.github/workflows/server-deploy.yml` | 자동 배포 워크플로                                                               |

리전은 서울(`ap-northeast-2`)입니다. 콘솔 오른쪽 위에서 리전이 **아시아 태평양(서울)** 인지 항상 확인하세요.

---

## 1. AWS 계정 만들기

1. https://aws.amazon.com 에서 가입합니다(이메일, 카드 등록 필요).
2. 가입 직후 **루트 사용자에 MFA를 켭니다**: 콘솔 오른쪽 위 계정 이름 > 보안 자격 증명 > MFA 디바이스 할당(인증 앱 권장).
3. 무료 플랜(크레딧)을 선택했다면 크레딧 사용량을 보는 곳은 콘솔의 **Billing and Cost Management > Credits** 입니다. 크레딧을 더 받는 활동(Free Tier 체험 과제 등)이 있으면 해두면 좋습니다.
4. 루트 계정으로 계속 작업하는 것보다 관리자 권한 IAM 사용자(또는 IAM Identity Center)를 하나 만들어 쓰는 것이 안전합니다. 이 가이드의 모든 작업은 그 사용자로 해도 됩니다.

## 2. 도메인 구입

1. 도메인 등록 대행 업체에서 원하는 도메인을 구입합니다(국내 가비아 같은 곳이든 해외 업체든 상관없습니다. 이 가이드는 어디서 샀는지와 무관합니다).
2. 구입한 업체의 **DNS 관리(네임서버/레코드 설정)** 화면을 열 수 있어야 합니다. 5단계에서 레코드를 넣습니다.
3. 아래에서 도메인은 `example.com`으로 예시합니다. 자신의 도메인으로 바꿔 읽으세요.

## 3. 스택 생성 (인프라 한 번에 만들기)

1. 콘솔에서 **CloudFormation > 스택 생성 > 새 리소스 사용(표준)** 을 엽니다.
2. **템플릿 파일 업로드**로 이 저장소의 `infra/aws/llowa.yaml`을 올리고 다음으로 넘어갑니다.
3. 스택 이름은 `llowa-prod`처럼 정하고 파라미터를 입력합니다.

| 파라미터                   | 입력할 값                                                             |
| -------------------------- | --------------------------------------------------------------------- |
| `DomainName`               | `example.com` (https://, www. 없이)                                   |
| `ApiSubdomain`             | 기본 `api` 그대로(API 주소 = `api.example.com`)                       |
| `AlertEmail`               | 알람과 예산 알림을 받을 이메일                                        |
| `GitHubRepo`               | 기본 `leunsoo/cosplay`. 포크나 다른 저장소면 `소유자/이름`            |
| `CreateGitHubOidcProvider` | 처음이면 `true`. 이 계정에 GitHub OIDC 공급자가 이미 있으면 `false`   |
| `ExistingOidcProviderArn`  | 위가 `false`일 때만, 기존 공급자 ARN 입력(IAM > ID 공급자에서 확인)   |
| `InstanceType`             | 기본 `t3.small`(메모리 2GB). 무료 플랜 대상 중에서만 고를 수 있습니다 |
| `LatestAmiId`              | 건드리지 않습니다                                                     |

4. 마지막 화면에서 **"IAM 리소스를 생성할 수 있음"** 확인란에 체크하고 생성합니다.
5. 상태가 `CREATE_COMPLETE`가 될 때까지 기다립니다(보통 5~10분). `ROLLBACK`이 나오면 **이벤트** 탭에서 첫 번째 `FAILED` 이유를 확인하세요.
6. 완료되면 **출력(Outputs)** 탭의 값을 메모해 둡니다: `ElasticIp`, `EcrRepositoryName`, `DeployRoleArn`, `InstanceId`, `BackupBucketName`.

### 이메일 확인 (꼭 하세요)

스택 생성 직후 `AlertEmail`로 AWS 메일이 옵니다.

- **SNS 구독 확인**(`AWS Notification - Subscription Confirmation`): 본문의 _Confirm subscription_ 링크를 눌러야 알람 메일이 옵니다. 누르지 않으면 서버가 죽어도 알림이 오지 않습니다.
- **Budgets 알림**: 월 비용이 $10 / $20 / $30을 넘거나 넘을 것으로 예측되면 메일이 옵니다(별도 확인 절차 없음).

## 4. OAuth 키를 Parameter Store에 입력

OAuth 키는 코드나 템플릿에 넣지 않고 AWS에 직접 입력합니다. 콘솔에서 **Systems Manager > Parameter Store > 파라미터 생성**으로 아래를 하나씩 만듭니다(서울 리전).

| 이름                               | 유형                      | 값                       |
| ---------------------------------- | ------------------------- | ------------------------ |
| `/llowa/prod/GOOGLE_CLIENT_ID`     | 보안 문자열(SecureString) | 구글 클라이언트 ID       |
| `/llowa/prod/GOOGLE_CLIENT_SECRET` | 보안 문자열               | 구글 클라이언트 시크릿   |
| `/llowa/prod/KAKAO_CLIENT_ID`      | 보안 문자열               | 카카오 REST API 키       |
| `/llowa/prod/KAKAO_CLIENT_SECRET`  | 보안 문자열               | 카카오 클라이언트 시크릿 |

- 쓰지 않는 로그인은 만들지 않으면 됩니다(해당 로그인만 꺼집니다).
- 값에 작은따옴표(`'`)가 들어 있으면 건너뛰어집니다. 보통 OAuth 키에는 없습니다.
- 값은 배포할 때마다 읽어 갑니다. 값을 바꿨다면 6단계의 배포를 한 번 더 실행하세요.

DB 비밀번호, JWT 시크릿, 업로드 서명 키는 **서버가 처음 켜질 때 자동으로 만들어** `/opt/llowa/.env`(권한 600)에 저장됩니다. 직접 입력할 필요가 없고, 다시 만들어지지 않습니다.

OAuth 개발자 콘솔에는 리디렉트 URI를 등록합니다.

- 구글: `https://api.example.com/login/oauth2/code/google-user`
- 카카오: `https://api.example.com/login/oauth2/code/kakao-user`

## 5. DNS 등록과 프론트(Vercel) 연결

도메인을 구입한 업체의 DNS 관리 화면에서 레코드를 추가합니다.

| 호스트    | 종류                 | 값                                               |
| --------- | -------------------- | ------------------------------------------------ |
| `api`     | A                    | 스택 출력의 `ElasticIp`                          |
| `@`(루트) | Vercel이 안내하는 값 | Vercel 도메인 설정 화면의 안내를 그대로 따릅니다 |
| `www`     | Vercel이 안내하는 값 | 위와 동일                                        |

Vercel 쪽 작업은 다음과 같습니다.

1. Vercel 프로젝트 > Settings > Domains 에서 `example.com`과 `www.example.com`을 추가합니다.
2. Settings > Environment Variables(Production)에 아래를 넣고 **다시 배포(Redeploy)** 합니다. 이름은 프론트 코드에서 쓰는 이름과 같습니다.

| 이름                            | 값                                                                                     |
| ------------------------------- | -------------------------------------------------------------------------------------- |
| `NEXT_PUBLIC_API_BASE_URL`      | `https://api.example.com`                                                              |
| `NEXT_PUBLIC_WS_URL`            | `https://api.example.com/ws/chat` (채팅. SockJS를 쓰므로 `wss://`가 아니라 `https://`) |
| `NEXT_PUBLIC_DEMO_MODE`         | 넣지 않거나 `false` (데모 모드가 켜지면 실제 서버를 쓰지 않습니다)                     |
| `NEXT_PUBLIC_KAKAO_MAP_APP_KEY` | 카카오 지도 키(이미 쓰고 있다면 그대로)                                                |

API 서버는 프론트 주소를 `https://example.com`(과 `https://www.example.com`)으로 허용하도록 자동 설정됩니다. 쿠키는 같은 사이트이므로 `SameSite=Lax`입니다.

DNS가 퍼지는 데 몇 분에서 몇 시간 걸릴 수 있습니다. `api` 레코드가 인식된 뒤에 서버가 HTTPS 인증서(Caddy 자동 발급)를 받습니다.

## 6. GitHub 설정과 첫 배포

1. GitHub 저장소 > Settings > **Environments** > New environment, 이름은 정확히 `production` 으로 만듭니다. 같은 화면의 **Deployment branches and tags**에서 `Selected branches and tags`를 고르고 `main`만 추가합니다(다른 브랜치 코드가 운영에 배포되지 않게). 배포 전에 사람이 승인하게 하려면 Required reviewers를 추가할 수 있습니다.
2. 같은 화면의 **Environment variables**(비밀이 아니라 변수)에 4개를 추가합니다.

| 변수                  | 값(스택 출력)       |
| --------------------- | ------------------- |
| `AWS_REGION`          | `ap-northeast-2`    |
| `AWS_DEPLOY_ROLE_ARN` | `DeployRoleArn`     |
| `ECR_REPOSITORY`      | `EcrRepositoryName` |
| `EC2_INSTANCE_ID`     | `InstanceId`        |

이 변수가 없으면 배포 워크플로는 실패하지 않고 건너뜁니다. AWS 비밀 키는 필요 없습니다(OIDC로 임시 권한을 받습니다).

3. 저장소 **Actions > server-deploy > Run workflow**를 누릅니다. 이미지 태그 칸은 **비워 둡니다**(현재 커밋을 빌드해 배포).
4. 성공하면 `https://api.example.com/actuator/health` 가 `{"status":"UP"}` 을 돌려줍니다.

이후에는 `main`에 서버 변경이 병합되어 `server-ci`가 통과하면 자동으로 배포됩니다.

### 서버 안을 보고 싶을 때 (SSH 없음)

콘솔 > EC2 > 인스턴스 선택 > **연결 > Session Manager**. 터미널에서 다음을 쓸 수 있습니다.

```bash
sudo tail -n 50 /var/log/llowa-bootstrap.log     # 최초 부팅 설정 로그
sudo docker compose -p llowa ps                   # 컨테이너 상태
sudo docker compose -p llowa logs --tail 100 server
cat /opt/llowa/state/current_tag /opt/llowa/state/previous_tag
```

세션이 안 열리면 인스턴스가 켜진 지 몇 분이 지났는지, `/var/log/llowa-bootstrap.log`에 `bootstrap done`이 있는지 확인하세요.

## 스택을 수정(업데이트)할 때 주의

알림 이메일 변경처럼 작은 수정이라도, 그 사이 Amazon Linux 새 이미지(AMI)가 나왔다면 EC2 인스턴스가 **교체**되도록 계획될 수 있습니다. 데이터(MySQL, 업로드 파일, 인증서, 비밀값)는 별도 데이터 디스크(`/data`)에 있지만, 이 디스크는 한 번에 한 인스턴스에만 붙을 수 있어서 **그냥 업데이트하면 실패하고 롤백**됩니다. 아래 순서를 지키세요.

1. 콘솔 > CloudFormation > 스택 > 업데이트에서 바로 실행하지 말고 **변경 세트(Change set) 생성**을 고릅니다.
2. 변경 목록에 `Instance`의 **Replacement = True**가 없으면 그대로 실행합니다.
3. `Instance`의 **Replacement = True**가 있으면 실행하지 말고 먼저:
   1. 아래 '백업과 복구'에서 최신 스냅샷과 S3 덤프가 있는지 확인합니다.
   2. 콘솔 > EC2 > 인스턴스에서 기존 인스턴스를 **중지**합니다.
   3. EC2 > 볼륨에서 이름이 `llowa-prod-data`인 디스크를 **분리(Detach)**합니다.
   4. 이제 변경 세트를 실행합니다. 새 인스턴스는 디스크가 붙을 때까지 최대 60분 기다린 뒤 기존 데이터와 비밀값을 그대로 씁니다.
   5. 끝나면 새 인스턴스에는 서버 이미지가 없으므로 GitHub에서 server-deploy를 한 번 실행하고(인스턴스 ID가 바뀌었으니 `EC2_INSTANCE_ID` 변수를 스택 출력값으로 먼저 고칩니다), `https://api.<도메인>/actuator/health`가 UP인지 확인합니다.
4. `DataVolume`이 교체 또는 삭제로 표시되면 절대 실행하지 마세요.

참고: 교체가 끝날 때 예전 디스크 연결(`DataVolumeAttachment`) 삭제 경고가 보일 수 있지만 스택 상태가 `UPDATE_COMPLETE`이면 무시해도 됩니다. EC2 > 볼륨에서 `llowa-prod-data`가 새 인스턴스에 `사용 중(in-use)`으로 붙어 있는지 확인하세요. 새 인스턴스가 60분 안에 디스크를 받지 못하면 초기 설정이 멈춘 상태로 남으니(재부팅해도 다시 실행되지 않음), 디스크를 분리한 뒤 이 절차를 처음부터 다시 하세요.

## 롤백 (이전 버전으로 되돌리기)

- **자동**: 새 버전이 health 확인(`/actuator/health`)을 통과하지 못하면 `deploy.sh`가 직전 버전으로 되돌리고, 워크플로는 실패로 표시됩니다.
- **수동 1 (GitHub)**: Actions > server-deploy > Run workflow > **이미지 태그**에 되돌릴 커밋 SHA 입력. 그 이미지가 ECR에 있어야 합니다(ECR은 최근 5개만 보관).
- **수동 2 (서버에서)**: Session Manager에서 `sudo /opt/llowa/deploy.sh previous`

## 백업과 복구

- EBS 스냅샷: 매일 03:00(KST) 자동, 7개 보관.
- DB 덤프: 매일 03:30(KST) `backup.sh`가 S3(`BackupBucketName`)의 `backups/`에 올리고, 14일 뒤 자동 삭제됩니다. 첫 배포 전에는 `backup.sh`가 없어 실행되지 않습니다.
- 덤프 복구 예(Session Manager에서): 파일을 받아 `zcat llowa-....sql.gz | sudo docker compose -p llowa exec -T mysql sh -c 'mysql -uroot -p"$MYSQL_ROOT_PASSWORD"'` (compose 명령은 `/opt/llowa`에서, `--env-file .env --env-file oauth.env --env-file release.env -f docker-compose.prod.yml -f compose.aws.yml` 옵션이 필요합니다. `deploy.sh`의 `compose()` 함수 참고).

## 알람

- 하드웨어 문제(`StatusCheckFailed_System`): EC2 자동 복구 + 이메일.
- OS 문제(`StatusCheckFailed_Instance`): 이메일만(서버에서 확인하거나 콘솔에서 재부팅).
- 비용: 월 $10 / $20 / $30 초과(실제)와 초과 예측 시 이메일.

## 비용과 삭제

- 대략(서울, 상시 가동): t3.small 약 $19~20/월, 공인 IPv4(고정 IP) 약 $3.7/월, EBS 20GB 약 $2, 스냅샷·S3는 소액. 합쳐 월 $25 안팎입니다. 정확한 금액은 AWS 요금 페이지와 Cost Explorer로 확인하세요. 6개월이면 약 $150로 추정합니다.
- **무료 플랜 주의**: 무료 플랜은 최대 $200 크레딧, 최대 6개월입니다. 크레딧을 다 쓰거나 6개월이 지나면, 그 전에 유료 플랜으로 업그레이드하지 않은 계정은 닫히고 서버와 데이터가 사라질 수 있습니다. 그 전에 계속 운영할지(업그레이드) 정리할지 정하세요. 최신 조건은 가입 화면과 Billing 콘솔의 안내로 확인하세요.
- 예산 알림은 크레딧을 빼기 전 금액 기준이라, 크레딧으로 결제되는 중에도 $10/$20/$30 사용 시점에 메일이 옵니다.
- **삭제**: CloudFormation에서 스택을 삭제하면 서버, 고정 IP, ECR(이미지 포함), 알람, 배포 역할이 지워집니다. 다음은 **남습니다**.
  - 백업 S3 버킷(`BackupBucketName`): 실수 방지로 `Retain`입니다. 필요 없으면 콘솔에서 비운 뒤 직접 삭제하세요.
  - DLM이 만든 EBS 스냅샷: EC2 > 스냅샷에서 직접 삭제하세요.
  - Parameter Store의 `/llowa/prod/*`: 직접 삭제하세요.
  - 스택이 만든 GitHub OIDC 공급자는 스택과 함께 지워집니다. 다른 곳에서도 쓰고 있다면 처음부터 `CreateGitHubOidcProvider=false`로 하세요.
- 도메인과 Vercel 요금은 별도입니다.

## 로컬에서 확인하는 방법 (개발자용)

```bash
pip install cfn-lint actionlint-py shellcheck-py
cfn-lint infra/aws/llowa.yaml
actionlint
shellcheck infra/aws/deploy.sh infra/aws/backup.sh
```

`deploy.sh`는 `SKIP_ECR_LOGIN=1 SKIP_PULL=1 SKIP_SSM=1 LLOWA_DIR=<폴더>`로 ECR/Parameter Store 없이 로컬 Docker에서 시험할 수 있습니다(폴더에 `config`, `.env`, `oauth.env`, `release.env`, compose 두 파일 필요).
