#!/usr/bin/env bash
set -euo pipefail
umask 022

checkout="$(cd "$(dirname "$0")/../.." && pwd)"
build="${1:?ops/ci-build/pack.sh takes the directory to gather the build into}"
onnxruntime_libraries=(libonnxruntime.so libonnxruntime4j_jni.so libonnxruntime_providers_shared.so libonnxruntime_providers_cuda.so)

start_an_empty_build() {
  if [[ -e "${build}" ]]; then
    refuse "${build} already exists; ops/ci-build/pack.sh gathers the build into a directory of its own."
  fi
  mkdir -p "${build}/lib" "${build}/licences"
}

refuse() {
  echo "$1" >&2
  exit 1
}

gather_the_executables() {
  install -m 755 "${checkout}/edi-cli/target/edi" "${build}/edi"
  install -m 755 "${checkout}/edi-core/target/edi-core" "${build}/edi-core"
  install -m 755 "${checkout}/edi-speech/target/edi-speech" "${build}/edi-speech"
}

gather_the_speech_libraries() {
  local library
  install -m 644 "${checkout}/edi-speech/target/lib/libworld.so" "${build}/lib/libworld.so"
  for library in "${onnxruntime_libraries[@]}"; do
    install -m 644 "${checkout}/edi-speech/target/lib/${library}" "${build}/lib/${library}"
  done
}

gather_the_licences() {
  install -m 644 "${checkout}/LICENSE" "${build}/LICENSE"
  install -m 644 "${checkout}/edi-cli/target/generated-sources/license/THIRD-PARTY.txt" "${build}/licences/edi-third-party.txt"
  install -m 644 "${checkout}/edi-core/target/generated-sources/license/THIRD-PARTY.txt" "${build}/licences/edi-core-third-party.txt"
  install -m 644 "${checkout}/edi-speech/target/generated-sources/license/THIRD-PARTY.txt" "${build}/licences/edi-speech-third-party.txt"
  install -m 644 "${checkout}/edi-console/dist/edi-console/3rdpartylicenses.txt" "${build}/licences/console-third-party.txt"
  install -m 644 "${checkout}/ops/ci-build/onnxruntime-LICENSE.txt" "${build}/licences/onnxruntime-LICENSE.txt"
  install -m 644 "${checkout}/edi-speech/target/licences/onnxruntime/ThirdPartyNotices.txt" "${build}/licences/onnxruntime-ThirdPartyNotices.txt"
  install -m 644 "${checkout}/edi-speech/src/main/native/world/LICENSE.txt" "${build}/licences/world-LICENSE.txt"
}

start_an_empty_build
gather_the_executables
gather_the_speech_libraries
gather_the_licences
