#!/usr/bin/env bash
set -euo pipefail

checkout="$(cd "$(dirname "$0")/../.." && pwd)"
commit="${1:?ops/ci-build/fetch.sh takes the commit whose build to fetch}"
build="${2:?ops/ci-build/fetch.sh takes the empty directory to unpack the build into}"
short="${commit:0:7}"
workflow=".github/workflows/ci.yml"
branch="main"
artifact="edi-linux-x64"
tarball="${artifact}.tar.gz"
download="$(mktemp -d)"
trap 'rm -rf "${download}"' EXIT
exec 3>&1

refuse() {
  echo "No build from CI is installed: $1." >&3
  exit 1
}

github() {
  env -u GITHUB_TOKEN -u GH_TOKEN gh "$@"
}

repository_of_the_clone() {
  local origin
  origin="$(git -C "${checkout}" remote get-url origin 2>/dev/null)" || refuse "the clone has no origin to find CI's build on"
  origin="${origin%/}"
  origin="${origin%.git}"
  case "${origin}" in
    https://github.com/*/*) echo "${origin#https://github.com/}" ;;
    git@github.com:*/*) echo "${origin#git@github.com:}" ;;
    ssh://git@github.com/*/*) echo "${origin#ssh://git@github.com/}" ;;
    *) refuse "the clone's origin is not a repository on GitHub" ;;
  esac
}

require_the_tools() {
  local tool
  for tool in gh unzip sha256sum tar; do
    command -v "${tool}" >/dev/null || refuse "${tool}, which fetching CI's build needs, is not installed"
  done
}

require_a_signed_in_gh() {
  if ! github auth status --hostname github.com >/dev/null 2>&1; then
    refuse "gh is not signed in to GitHub, and GITHUB_TOKEN and GH_TOKEN are left out of its calls; gh auth login signs it in"
  fi
}

the_green_run_of_the_commit() {
  local latest run status conclusion
  latest="$(github api "repos/${repository}/actions/runs?head_sha=${commit}&event=push&branch=${branch}&per_page=100" \
    --jq "[.workflow_runs[] | select(.path == \"${workflow}\" and (.repository.full_name | ascii_downcase) == \"${repository,,}\"
      and (.head_repository.full_name | ascii_downcase) == \"${repository,,}\")] | max_by(.run_number) // empty | \"\(.id) \(.status) \(.conclusion)\"" \
      2>/dev/null)" \
    || refuse "CI's runs on ${short} could not be read"
  read -r run status conclusion <<< "${latest}"
  if [[ -z "${run}" ]]; then
    refuse "CI has no run of a push to ${branch} on ${short}, as a newer push replaces a run still waiting to start"
  fi
  if [[ "${status}" != "completed" ]]; then
    refuse "CI's run on ${short} has not finished"
  fi
  if [[ "${conclusion}" != "success" ]]; then
    refuse "CI's run on ${short} did not succeed: ${conclusion}"
  fi
  echo "${run}"
}

require_every_check_green() {
  local unfinished
  unfinished="$(github api "repos/${repository}/commits/${commit}/check-runs?per_page=100" --paginate \
    --jq '.check_runs[] | select(.conclusion != "success" and .conclusion != "skipped" and .conclusion != "neutral") | .name' 2>/dev/null)" \
    || refuse "the checks of ${short} could not be read"
  if [[ -n "${unfinished}" ]]; then
    refuse "not every check of ${short} is green: $(paste -sd, - <<< "${unfinished}" | sed 's/,/, /g')"
  fi
}

the_artifact_of_the_run() {
  local found id digest expired its_run its_commit
  found="$(github api "repos/${repository}/actions/runs/${run}/artifacts?name=${artifact}" \
    --jq '.artifacts[] | "\(.id) \(.digest) \(.expired) \(.workflow_run.id) \(.workflow_run.head_sha)"' 2>/dev/null)" \
    || refuse "the build of CI's run on ${short} could not be found"
  if [[ -z "${found}" ]]; then
    refuse "CI's run on ${short} keeps no build, as it was never handed out or was withdrawn"
  fi
  if (( $(wc -l <<< "${found}") > 1 )); then
    refuse "CI's run on ${short} holds more than one build named ${artifact}"
  fi
  read -r id digest expired its_run its_commit <<< "${found}"
  if [[ "${expired}" != "false" ]]; then
    refuse "CI's build of ${short} expired, as a build is kept 30 days"
  fi
  if [[ "${its_run}" != "${run}" || "${its_commit}" != "${commit}" ]]; then
    refuse "GitHub's record of the build names another run or commit than CI's run on ${short}"
  fi
  echo "${id} ${digest}"
}

download_the_artifact() {
  github api "repos/${repository}/actions/artifacts/${artifact_id}/zip" > "${download}/${artifact}.zip" 2>/dev/null \
    || refuse "CI's build of ${short} could not be downloaded"
}

require_the_digest_github_recorded() {
  local downloaded
  downloaded="sha256:$(sha256sum "${download}/${artifact}.zip" | cut -d' ' -f1)"
  if [[ "${downloaded}" != "${artifact_digest}" ]]; then
    refuse "CI's build of ${short} differs from the one its run uploaded"
  fi
}

unpack_the_build() {
  unzip -q -o "${download}/${artifact}.zip" "${tarball}" -d "${download}" 2>/dev/null || refuse "CI's build of ${short} holds no ${tarball}"
  tar -xzf "${download}/${tarball}" -C "${build}" 2>/dev/null || refuse "CI's build of ${short} could not be unpacked"
}

repository="$(repository_of_the_clone)"
require_the_tools
require_a_signed_in_gh
run="$(the_green_run_of_the_commit)"
require_every_check_green
artifact_found="$(the_artifact_of_the_run)"
read -r artifact_id artifact_digest <<< "${artifact_found}"
download_the_artifact
require_the_digest_github_recorded
unpack_the_build
echo "the build CI made and tested for ${short} in https://github.com/${repository}/actions/runs/${run}"
