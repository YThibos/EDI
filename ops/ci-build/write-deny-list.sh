#!/usr/bin/env bash
set -euo pipefail
umask 077

home="${1:?ops/ci-build/write-deny-list.sh takes the EDI home to write the deny-list into}"

require_a_term() {
  if ! grep --quiet --invert-match --extended-regexp '^[[:space:]]*(#|$)' <<< "${PUBLISH_DENYLIST:-}"; then
    echo "The deny-list secret PUBLISH_DENYLIST is missing or holds no term, so nothing can be checked against it; the check fails." >&2
    exit 1
  fi
}

write_the_deny_list() {
  mkdir -p "${home}/config"
  printf '%s\n' "${PUBLISH_DENYLIST}" > "${home}/config/publish-denylist"
}

require_a_term
write_the_deny_list
