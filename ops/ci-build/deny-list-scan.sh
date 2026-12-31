#!/usr/bin/env bash
set -euo pipefail
umask 077

checkout="$(cd "$(dirname "$0")/../.." && pwd)"
tarball="${1:?ops/ci-build/deny-list-scan.sh takes the tarball of the build to scan}"
scan="$(mktemp -d)"
trap 'rm -rf "${scan}"' EXIT

unpack_the_build() {
  mkdir "${scan}/build"
  tar --extract --gzip --file "${tarball}" --directory "${scan}/build"
}

scan_the_build() {
  (cd "${checkout}" && ./mvnw -Phand-out-guard -DskipTests -Dskip.npm -Dskip.installnodenpm -pl edi-core -am verify \
    -Dhand-out.build="${scan}/build" -Dhand-out.home="${scan}/home")
}

"${checkout}/ops/ci-build/write-deny-list.sh" "${scan}/home"
unpack_the_build
scan_the_build
