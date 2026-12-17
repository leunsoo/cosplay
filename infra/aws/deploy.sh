#!/usr/bin/env bash
# 인스턴스에서 실행: 지정한 이미지 태그로 배포하고, health 확인에 실패하면 직전 태그로 되돌린다.
# 사용법: deploy.sh <이미지태그|previous>
#   previous : 직전에 성공한 태그로 되돌리기(수동 롤백)
# 환경변수(모두 선택):
#   LLOWA_DIR        작업 폴더(기본 /opt/llowa). 안에 config, .env, docker-compose.prod.yml, compose.aws.yml 필요
#   HEALTH_TIMEOUT   health 대기 최대 초(기본 180), HEALTH_INTERVAL 확인 간격 초(기본 5)
#   SKIP_ECR_LOGIN=1, SKIP_PULL=1, SKIP_SSM=1   로컬 리허설용(ECR 로그인/이미지 pull/Parameter Store 건너뜀)
set -euo pipefail

LLOWA_DIR="${LLOWA_DIR:-/opt/llowa}"
STATE_DIR="$LLOWA_DIR/state"
HEALTH_TIMEOUT="${HEALTH_TIMEOUT:-180}"
HEALTH_INTERVAL="${HEALTH_INTERVAL:-5}"

log() { printf '[deploy %s] %s\n' "$(date -u +%H:%M:%S)" "$*"; }
die() { log "오류: $*"; exit 1; }

[ $# -eq 1 ] || die "사용법: deploy.sh <이미지태그|previous>"
cd "$LLOWA_DIR"
# shellcheck disable=SC1091
[ -f "$LLOWA_DIR/config" ] && . "$LLOWA_DIR/config"
: "${ECR_REPO_URI:?config에 ECR_REPO_URI 필요}"
: "${AWS_REGION:=ap-northeast-2}"
: "${SSM_PATH:=/llowa/prod}"
export AWS_REGION AWS_DEFAULT_REGION="$AWS_REGION"

mkdir -p "$STATE_DIR"
touch "$STATE_DIR/current_tag" "$STATE_DIR/previous_tag"
CURRENT="$(tr -d '[:space:]' < "$STATE_DIR/current_tag")"
PREVIOUS="$(tr -d '[:space:]' < "$STATE_DIR/previous_tag")"

TAG="$1"
if [ "$TAG" = "previous" ]; then
  [ -n "$PREVIOUS" ] || die "직전 태그 기록이 없습니다"
  TAG="$PREVIOUS"
fi
[[ "$TAG" =~ ^[A-Za-z0-9_][A-Za-z0-9_.-]{0,127}$ ]] || die "허용되지 않는 태그 형식: $TAG"

compose() {
  docker compose --project-name llowa \
    --env-file "$LLOWA_DIR/.env" --env-file "$LLOWA_DIR/oauth.env" --env-file "$LLOWA_DIR/release.env" \
    -f "$LLOWA_DIR/docker-compose.prod.yml" -f "$LLOWA_DIR/compose.aws.yml" "$@"
}

# Parameter Store(SecureString) -> oauth.env. 허용 목록 이름만 읽는다.
write_oauth_env() {
  local tmp name value key params=""
  # 먼저 변수에 받는다: 실패하면 set -e 로 여기서 중단되어 기존 oauth.env 는 그대로 남는다
  if [ "${SKIP_SSM:-0}" != "1" ]; then
    params="$(aws ssm get-parameters-by-path --path "$SSM_PATH" --with-decryption \
      --query 'Parameters[].[Name,Value]' --output text)" || die "Parameter Store 조회 실패. oauth.env 는 바꾸지 않았습니다"
  fi
  tmp="$(mktemp "$LLOWA_DIR/oauth.env.XXXXXX")"
  chmod 600 "$tmp"
  while IFS=$'\t' read -r name value; do
    [ -n "$name" ] || continue
    key="${name##*/}"
    case "$key" in
      GOOGLE_CLIENT_ID | GOOGLE_CLIENT_SECRET | KAKAO_CLIENT_ID | KAKAO_CLIENT_SECRET) ;;
      *) continue ;;
    esac
    case "$value" in
      *\'* | "") log "건너뜀: $key (빈 값이거나 작은따옴표 포함)"; continue ;;
    esac
    printf "%s='%s'\n" "$key" "$value" >> "$tmp"
  done <<< "$params"
  mv "$tmp" "$LLOWA_DIR/oauth.env"
  log "oauth.env 갱신 ($(wc -l < "$LLOWA_DIR/oauth.env")개 항목)"
}

# 이미지 교체 후 컨테이너 기동. 성공 0
apply_image() {
  printf 'SERVER_IMAGE=%s\n' "$1" > "$LLOWA_DIR/release.env"
  compose up -d --no-build --remove-orphans
}

wait_healthy() {
  local deadline=$((SECONDS + HEALTH_TIMEOUT)) body
  while [ "$SECONDS" -lt "$deadline" ]; do
    body="$(compose exec -T server curl -fsS http://localhost:8080/actuator/health 2> /dev/null || true)"
    case "$body" in *'"status":"UP"'*) return 0 ;; esac
    sleep "$HEALTH_INTERVAL"
  done
  return 1
}

try_release() { # $1=태그. 기동 + health 통과 시 0
  log "배포 시도: $ECR_REPO_URI:$1"
  apply_image "$ECR_REPO_URI:$1" || { log "compose up 실패"; return 1; }
  wait_healthy || { log "health 확인 실패(${HEALTH_TIMEOUT}초)"; return 1; }
}

prune_images() {
  local keep=" $ECR_REPO_URI:$1 $ECR_REPO_URI:$2 " img
  docker image ls "$ECR_REPO_URI" --format '{{.Repository}}:{{.Tag}}' | while read -r img; do
    case "$keep" in *" $img "*) ;; *) docker rmi "$img" > /dev/null 2>&1 || true ;; esac
  done
  docker image prune -f > /dev/null 2>&1 || true
}

if [ "${SKIP_ECR_LOGIN:-0}" != "1" ]; then
  aws ecr get-login-password --region "$AWS_REGION" |
    docker login --username AWS --password-stdin "${ECR_REPO_URI%%/*}" > /dev/null
  log "ECR 로그인 완료"
fi
write_oauth_env
if [ "${SKIP_PULL:-0}" != "1" ]; then
  docker pull "$ECR_REPO_URI:$TAG"
fi

if try_release "$TAG"; then
  if [ "$CURRENT" != "$TAG" ]; then
    printf '%s\n' "$CURRENT" > "$STATE_DIR/previous_tag"
    PREVIOUS="$CURRENT"
  fi
  printf '%s\n' "$TAG" > "$STATE_DIR/current_tag"
  prune_images "$TAG" "$PREVIOUS"
  log "배포 성공: current=$TAG previous=${PREVIOUS:-없음}"
  exit 0
fi

# 실패: 지금 돌던 태그(같은 태그 재배포면 직전 태그)로 되돌린다
FALLBACK="$CURRENT"
[ "$FALLBACK" = "$TAG" ] && FALLBACK="$PREVIOUS"
if [ -z "$FALLBACK" ]; then
  die "배포 실패, 되돌릴 이전 태그가 없습니다. 컨테이너 로그: docker compose -p llowa logs server"
fi
log "롤백: $FALLBACK"
if try_release "$FALLBACK"; then
  printf '%s\n' "$FALLBACK" > "$STATE_DIR/current_tag"
  die "$TAG 배포 실패. $FALLBACK 로 롤백했습니다"
fi
die "$TAG 배포 실패, $FALLBACK 롤백도 실패. 수동 확인 필요"
