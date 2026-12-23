#!/usr/bin/env bash
set -euo pipefail

source "$(dirname "$0")/pinned-downloads.sh"

(( $# == 1 )) || refuse "ops/speech/bundle.sh takes the one directory to gather the speech downloads into."
bundle="$1"

gather_every_download() {
  local part file sha256 source
  while IFS=$'\t' read -r part file sha256 _ source; do
    gather "${part}" "${file}" "${sha256}" "${source}"
  done < <(every_download)
}

gather() {
  local gathered="${bundle}/$1/$2"
  if [[ -f "${gathered}" ]] && holds_the_pinned_checksum "${gathered}" "$3"; then
    echo "The bundle already holds $1/$2."
    return
  fi
  echo "Fetching $1/$2 from $4."
  mkdir -p "${bundle}/$1"
  if ! curl --fail --location --silent --show-error --output "${gathered}.partial" "$4"; then
    rm -f "${gathered}.partial"
    refuse "$2 could not be fetched from $4, so the bundle still lacks it."
  fi
  if ! holds_the_pinned_checksum "${gathered}.partial" "$3"; then
    rm -f "${gathered}.partial"
    refuse "$2 from $4 does not have the pinned SHA-256 $3, so the bundle still lacks it."
  fi
  mv "${gathered}.partial" "${gathered}"
}

say_how_to_install_from_it() {
  echo "The bundle ${bundle} holds every speech download; copy it to the machine and run ops/speech/install.sh --bundle <its directory> there."
  echo "A machine whose profile does not set speech.device to cuda needs no cuda directory from it."
}

gather_every_download
say_how_to_install_from_it
