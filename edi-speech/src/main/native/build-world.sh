#!/usr/bin/env bash
set -euo pipefail

sources="$1"
library="$2"

mkdir -p "$(dirname "${library}")"
g++ -O2 -fPIC -shared -I"${sources}/src" "${sources}"/src/*.cpp -o "${library}"
