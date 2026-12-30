#!/usr/bin/env bash
set -euo pipefail
umask 077

checkout="$(cd "$(dirname "$0")/../.." && pwd)"
tarball="${1:?ops/ci-build/deny-list-scan.sh takes the tarball of the build to scan}"
scan="$(mktemp -d)"
trap 'rm -rf "${scan}"' EXIT

require_the_deny_list() {
  local entries="${PUBLISH_DENYLIST:-}"
  if [[ -z "${entries//[[:space:]]/}" ]]; then
    echo "The deny-list secret PUBLISH_DENYLIST is empty, so the build cannot be scanned against it; the scan fails, and the build is withdrawn." >&2
    exit 1
  fi
}

unpack_the_build() {
  mkdir "${scan}/build"
  tar --extract --gzip --file "${tarball}" --directory "${scan}/build"
}

write_the_deny_list() {
  mkdir -p "${scan}/home/config"
  printf '%s\n' "${PUBLISH_DENYLIST}" > "${scan}/home/config/publish-denylist"
}

scan_the_build() {
  (cd "${checkout}" && ./mvnw -Phand-out-guard -DskipTests -Dskip.npm -Dskip.installnodenpm -pl edi-core -am verify \
    -Dhand-out.build="${scan}/build" -Dhand-out.home="${scan}/home")
}

require_the_deny_list
unpack_the_build
write_the_deny_list
scan_the_build
