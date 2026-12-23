#!/usr/bin/env bash
pinned_downloads="$(dirname "${BASH_SOURCE[0]}")/downloads.tsv"

every_download() {
  awk -F '\t' 'NR > 1' "${pinned_downloads}"
}

downloads_of() {
  awk -F '\t' -v part="$1" 'NR > 1 && $1 == part' "${pinned_downloads}"
}

holds_the_pinned_checksum() {
  [[ "$(checksum_of "$1")" == "$2" ]]
}

checksum_of() {
  sha256sum "$1" | cut -d ' ' -f 1
}

refuse() {
  echo "$1" >&2
  exit 1
}
