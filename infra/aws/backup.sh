#!/usr/bin/env bash
# 인스턴스에서 실행: MySQL 전체를 mysqldump -> gzip -> S3 업로드. systemd timer(llowa-backup.timer)가 매일 호출한다.
# 환경변수(선택): LLOWA_DIR(기본 /opt/llowa), SKIP_UPLOAD=1(로컬 리허설: S3 업로드 대신 파일 경로만 출력)
set -euo pipefail

LLOWA_DIR="${LLOWA_DIR:-/opt/llowa}"
cd "$LLOWA_DIR"
# shellcheck disable=SC1091
[ -f "$LLOWA_DIR/config" ] && . "$LLOWA_DIR/config"
: "${AWS_REGION:=ap-northeast-2}"
export AWS_DEFAULT_REGION="$AWS_REGION"

compose() {
  docker compose --project-name llowa \
    --env-file "$LLOWA_DIR/.env" --env-file "$LLOWA_DIR/oauth.env" --env-file "$LLOWA_DIR/release.env" \
    -f "$LLOWA_DIR/docker-compose.prod.yml" -f "$LLOWA_DIR/compose.aws.yml" "$@"
}

stamp="$(date -u +%Y%m%dT%H%M%SZ)"
out="$(mktemp "${TMPDIR:-/tmp}/llowa-backup.XXXXXX.sql.gz")"
trap 'rm -f "$out"' EXIT

# 비밀번호는 컨테이너 안의 환경변수에서 읽는다(호스트 프로세스 목록에 노출되지 않음)
compose exec -T mysql sh -c \
  'mysqldump -uroot -p"$MYSQL_ROOT_PASSWORD" --single-transaction --routines --triggers --no-tablespaces --databases llowa' |
  gzip -9 > "$out"
gzip -t "$out"
[ "$(stat -c %s "$out")" -gt 200 ] || { echo "백업 파일이 비정상적으로 작습니다" >&2; exit 1; }

if [ "${SKIP_UPLOAD:-0}" = "1" ]; then
  keep="${TMPDIR:-/tmp}/llowa-$stamp.sql.gz"
  cp "$out" "$keep"
  echo "백업 완료(업로드 생략): $keep"
  exit 0
fi
: "${BACKUP_BUCKET:?config에 BACKUP_BUCKET 필요}"
aws s3 cp "$out" "s3://$BACKUP_BUCKET/backups/llowa-$stamp.sql.gz" --only-show-errors
echo "백업 완료: s3://$BACKUP_BUCKET/backups/llowa-$stamp.sql.gz"
