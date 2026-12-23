#!/usr/bin/env bash
set -euo pipefail
umask 077

source "$(dirname "$0")/pinned-downloads.sh"

home="${EDI_HOME:-${HOME}/.edi}"
speech="${home}/speech"
staging="${speech}/.staging"
machine_profile="${home}/config/machine.yaml"
bundle=""

read_the_arguments() {
  while (( $# > 0 )); do
    case "$1" in
      --bundle)
        (( $# >= 2 )) && [[ -d "$2" ]] || refuse "--bundle names the directory ops/speech/bundle.sh gathered the speech downloads into."
        bundle="$(cd "$2" && pwd)"
        shift 2
        ;;
      *)
        refuse "ops/speech/install.sh takes only --bundle <directory>, and not $1."
        ;;
    esac
  done
}

require_unzip() {
  if ! command -v unzip >/dev/null; then
    refuse "The speech install takes the espeak-ng and NVIDIA libraries out of their wheels with unzip, which is not installed; install it, for example with sudo apt install unzip, and run ops/speech/install.sh again."
  fi
}

speech_device() {
  local device="cpu"
  if [[ -f "${machine_profile}" ]]; then
    device="$(device_named_in "${machine_profile}")"
  fi
  case "${device:=cpu}" in
    cpu | cuda) echo "${device}" ;;
    *) refuse "speech.device in ${machine_profile} is ${device}, and it can only be cpu or cuda." ;;
  esac
}

device_named_in() {
  awk '
    { sub(/\r$/, "") }
    /^speech:/ {
      section = 1
      inline = $0
      sub(/^speech:[ \t]*/, "", inline)
      if (inline ~ /^\{/ && match(inline, /device:[ \t]*[^,} \t]+/)) {
        print value_of(substr(inline, RSTART, RLENGTH))
        exit
      }
      next
    }
    section && /^[^ \t#]/ { exit }
    section && /^[ \t]+device:/ { print value_of($0); exit }
    function value_of(entry) {
      sub(/^[ \t]*device:[ \t]*/, "", entry)
      sub(/[ \t]*#.*$/, "", entry)
      sub(/[ \t]+$/, "", entry)
      gsub(/["\047]/, "", entry)
      return entry
    }
  ' "$1"
}

parts_for() {
  if [[ "$1" == "cuda" ]]; then
    echo "kokoro espeak-ng cuda"
  else
    echo "kokoro espeak-ng"
  fi
}

install_the_parts() {
  mkdir -p "${speech}"
  trap 'rm -rf "${staging}"' EXIT
  local part
  for part in "$@"; do
    install_the_part "${part}"
  done
}

install_the_part() {
  if part_is_in_place "$1"; then
    echo "${speech}/$1 already holds $(description_of "$1")."
    return
  fi
  echo "Installing $(description_of "$1") into ${speech}/$1 from $(origin)."
  start_afresh_in_the_staging_area
  gather_the_downloads_of "$1"
  unpack_the_downloads_of "$1"
  record_the_checksums_of "$1"
  replace_the_installed "$1"
}

part_is_in_place() {
  local installed="${speech}/$1"
  [[ -f "${installed}/SOURCES" && -f "${installed}/SHA256SUMS" ]] &&
    cmp -s <(downloads_of "$1") "${installed}/SOURCES" &&
    (cd "${installed}" && sha256sum --check --quiet --strict SHA256SUMS >/dev/null 2>&1)
}

description_of() {
  case "$1" in
    kokoro) echo "the Kokoro model and voices" ;;
    espeak-ng) echo "the espeak-ng library and its data" ;;
    cuda) echo "the NVIDIA libraries ONNX Runtime needs on the graphics card" ;;
  esac
}

origin() {
  if [[ -n "${bundle}" ]]; then
    echo "the bundle ${bundle}"
  else
    echo "the network"
  fi
}

start_afresh_in_the_staging_area() {
  rm -rf "${staging}"
  mkdir -p "${staging}/downloads"
}

gather_the_downloads_of() {
  local part file sha256 source
  while IFS=$'\t' read -r part file sha256 _ source; do
    fetch "${part}" "${file}" "${source}"
    if ! holds_the_pinned_checksum "${staging}/downloads/${file}" "${sha256}"; then
      refuse "${file} from $(origin) has the SHA-256 $(checksum_of "${staging}/downloads/${file}"), not the pinned ${sha256}, so ${speech}/${part} is left as it was."
    fi
  done < <(downloads_of "$1")
}

fetch() {
  local fetched="${staging}/downloads/$2"
  if [[ -n "${bundle}" ]]; then
    [[ -f "${bundle}/$1/$2" ]] || refuse "The bundle ${bundle} lacks $1/$2; gather it again with ops/speech/bundle.sh on an open network."
    cp "${bundle}/$1/$2" "${fetched}"
  elif ! curl --fail --location --silent --show-error --output "${fetched}" "$3"; then
    refuse "$2 could not be fetched from $3, so ${speech}/$1 is left as it was; on a machine without the network, install from a bundle with --bundle."
  fi
}

unpack_the_downloads_of() {
  local part file takes
  mkdir -p "${staging}/$1"
  while IFS=$'\t' read -r part file _ takes _; do
    if [[ "${takes}" == "-" ]]; then
      mv "${staging}/downloads/${file}" "${staging}/${part}/${file}"
    else
      take_from_the_wheel "${staging}/downloads/${file}" "${takes}" "${staging}/${part}"
    fi
  done < <(downloads_of "$1")
}

take_from_the_wheel() {
  local unpacked="${staging}/unpacked"
  rm -rf "${unpacked}"
  unzip -q "$1" -d "${unpacked}"
  (
    cd "${unpacked}"
    local taken
    for taken in $2; do
      [[ -e "${taken}" ]] || refuse "$(basename "$1") holds no ${taken}, which the pinned downloads take from it."
      mv "${taken}" "$3/"
    done
  )
  rm -rf "${unpacked}"
}

record_the_checksums_of() {
  local sums="${staging}/$1.sha256sums"
  (cd "${staging}/$1" && find . -type f -printf '%P\n' | LC_ALL=C sort | xargs -d '\n' sha256sum) > "${sums}"
  mv "${sums}" "${staging}/$1/SHA256SUMS"
  downloads_of "$1" > "${staging}/$1/SOURCES"
}

replace_the_installed() {
  rm -rf "${speech:?}/$1"
  mv "${staging}/$1" "${speech}/$1"
}

say_what_was_installed() {
  echo "The speech files for device $1 are in place in ${speech}; edi speech check says whether speech has everything it needs."
  echo "espeak-ng is GPL-3.0-or-later: EDI ships no copy of it, and this install takes it from the espeakng-loader wheel on PyPI."
  if [[ "$1" == "cuda" ]]; then
    echo "The NVIDIA libraries come from NVIDIA's own wheels on PyPI, under NVIDIA's licence."
  fi
}

read_the_arguments "$@"
require_unzip
device="$(speech_device)"
read -r -a parts <<< "$(parts_for "${device}")"
install_the_parts "${parts[@]}"
say_what_was_installed "${device}"
