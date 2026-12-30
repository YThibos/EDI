#!/usr/bin/env bash
set -euo pipefail

checkout="$(cd "$(dirname "$0")/.." && pwd)"
home="${EDI_HOME:-${HOME}/.edi}"
bin="${EDI_BIN:-${HOME}/.local/bin}"
skills="${home}/.claude/skills"
installed_build_record="${home}/state/installed-build"
toolchain="${checkout}/mise.toml"
worker_user="edi-worker"
worker_group="edi-work"
workers_unit="edi-workers.service"
workers_unit_source="${checkout}/ops/${workers_unit}"
systemd_units="${EDI_SYSTEMD_UNITS:-/etc/systemd/system}"
work_directory="${EDI_WORK_DIRECTORY:-/var/lib/edi-work}"
root_runner="${EDI_AS_ROOT:-sudo}"
commit="$(git -C "${checkout}" rev-parse HEAD)"
staging="$(mktemp -d)"
trap 'rm -rf "${staging}"' EXIT
build="${staging}/build"
installed_from="built here from ${commit}"
fetched_build=""
root_step_descriptions=()
root_step_commands=()
owner_joins_the_worker_group=no

obtain_the_build() {
  if fetch_the_build_ci_made && the_fetched_build_starts_here; then
    installed_from="${fetched_build}"
    echo "Installing ${installed_from}."
    return
  fi
  rm -rf "${build}"
  echo "Building and testing it here instead."
  build_here
}

fetch_the_build_ci_made() {
  mkdir -p "${build}"
  if ! fetched_build="$("${checkout}/ops/ci-build/fetch.sh" "${commit}" "${build}")"; then
    echo "${fetched_build}"
    return 1
  fi
}

the_fetched_build_starts_here() {
  if ! the_command_starts || ! the_core_starts || ! the_speech_program_starts; then
    echo "No build from CI is installed: the build CI made for ${commit:0:7} does not start on this machine."
    return 1
  fi
}

the_command_starts() {
  "${build}/edi" --version >/dev/null 2>&1
}

the_core_starts() {
  EDI_HOME="$(mktemp -d "${staging}/home.XXXXXX")" "${build}/edi-core" check-start >/dev/null 2>&1
}

the_speech_program_starts() {
  [[ "$("${build}/edi-speech" 2>&1 || true)" == "usage: edi-speech "* ]]
}

build_here() {
  require_the_pinned_toolchain
  (cd "${checkout}" && mise exec -- ./mvnw -B -ntp -Pnative,hand-out verify)
  "${checkout}/ops/ci-build/pack.sh" "${build}"
}

require_the_pinned_toolchain() {
  require_mise
  install_the_missing_pinned_tools
}

require_mise() {
  if ! command -v mise >/dev/null; then
    refuse "EDI builds with the toolchain ${toolchain} pins, and mise, which runs it, is not on the PATH; install mise and try again."
  fi
}

install_the_missing_pinned_tools() {
  local missing
  missing="$(missing_pinned_tools)"
  if [[ -z "${missing}" ]]; then
    return
  fi
  echo "Installing the pinned tools this machine lacks: $(listed "${missing}")"
  local tools
  mapfile -t tools <<< "${missing}"
  if ! (cd "${checkout}" && mise install "${tools[@]}"); then
    refuse_the_failed_install "${missing}"
  fi
}

missing_pinned_tools() {
  (cd "${checkout}" && mise ls --local --missing --no-header) | awk '!named[$1]++ { print $1 }'
}

listed() {
  paste -sd, - <<< "$1" | sed 's/,/, /g'
}

refuse_the_failed_install() {
  local still_missing
  still_missing="$(missing_pinned_tools || true)"
  refuse "EDI could not install the pinned tools ${toolchain} names: $(listed "${still_missing:-$1}"); mise's output above says why, and the installed EDI is unchanged."
}

refuse() {
  echo "$1" >&2
  exit 1
}

require_a_core_that_can_start() {
  if ! EDI_HOME="${home}" "${build}/edi-core" check-start; then
    refuse "The new core would not start on ${home}, for the reason above; the installed EDI is unchanged."
  fi
}

install_the_executables() {
  mkdir -p "${bin}"
  install -m 755 "${build}/edi" "${bin}/edi"
  install -m 755 "${build}/edi-core" "${bin}/edi-core"
  install -m 755 "${build}/edi-speech" "${bin}/edi-speech"
  install_the_speech_libraries
  install -m 755 "${checkout}/ops/helloedi" "${bin}/helloedi"
}

install_the_speech_libraries() {
  local libraries="${bin}/lib"
  local library name
  mkdir -p "${libraries}"
  for library in "${build}"/lib/*.so; do
    name="$(basename "${library}")"
    install -m 644 "${library}" "${libraries}/.${name}.new"
    mv -f "${libraries}/.${name}.new" "${libraries}/${name}"
  done
}

keep_the_home_for_its_owner_alone() {
  mkdir -p "${home}"
  chmod 700 "${home}"
}

link_the_skills() {
  mkdir -p "${skills}"
  find "${skills}" -maxdepth 1 -type l -lname "${checkout}/*" -delete
  for skill in "${checkout}"/claude/skills/*/ "${checkout}"/personal/skills/*/; do
    [[ -d "${skill}" ]] || continue
    ln -sfn "${skill%/}" "${skills}/$(basename "${skill}")"
  done
}

set_up_the_worker_user() {
  owner="$(id -un)"
  system_tmux="$(tmux_the_workers_unit_starts)"
  plan_the_root_steps
  if (( ${#root_step_commands[@]} == 0 )); then
    say_what_is_in_place
    return
  fi
  name_the_root_steps
  if person_confirms; then
    run_the_root_steps
  else
    name_what_is_still_missing
  fi
}

tmux_the_workers_unit_starts() {
  sed -n 's/^ExecStart=\([^ ]*\).*/\1/p' "${workers_unit_source}"
}

say_what_is_in_place() {
  if systemd_is_running && system_tmux_can_run_the_service; then
    echo "The worker user ${worker_user}, its group ${worker_group}, ${work_directory} and the workers' service are in place."
  else
    echo "The worker user ${worker_user}, its group ${worker_group} and ${work_directory} are in place."
  fi
}

plan_the_root_steps() {
  if worker_group_is_missing; then
    add_root_step "create the group ${worker_group}" "groupadd --system ${worker_group}"
  fi
  if worker_user_is_missing; then
    add_root_step "create the user ${worker_user}, in the group ${worker_group}, with a home of its own" \
      "useradd --system --create-home --shell /bin/bash --gid ${worker_group} ${worker_user}"
  fi
  if owner_is_outside_the_worker_group; then
    add_root_step "put ${owner} in the group ${worker_group}" "usermod --append --groups ${worker_group} $(quoted "${owner}")"
    owner_joins_the_worker_group=yes
  fi
  if work_directory_is_missing; then
    add_root_step "create ${work_directory} for the isolated copies and the task directories, owned by ${owner} and shared with the group ${worker_group}" \
      "mkdir -p $(quoted "${work_directory}")"$'\n'"chown $(quoted "${owner}"):${worker_group} $(quoted "${work_directory}")"$'\n'"chmod 2770 $(quoted "${work_directory}")"
  fi
  plan_the_workers_service
}

plan_the_workers_service() {
  if ! systemd_is_running; then
    echo "systemd is not running here, so the workers' service ${workers_unit} is not installed."
    return
  fi
  if ! system_tmux_can_run_the_service; then
    echo "The workers' service ${workers_unit} needs tmux 3.2 or later installed system-wide as ${system_tmux}, for example from the tmux package, so it is not installed; install that tmux and run ops/install.sh again."
    return
  fi
  if workers_unit_differs; then
    add_root_step "install the workers' service unit ${systemd_units}/${workers_unit} and have systemd read it" \
      "install -m 644 $(quoted "${workers_unit_source}") $(quoted "${systemd_units}/${workers_unit}")"$'\n'"systemctl daemon-reload"
  fi
  if workers_unit_differs || workers_service_is_not_running; then
    add_root_step "enable the workers' service ${workers_unit} and start it" \
      "systemctl enable ${workers_unit}"$'\n'"systemctl restart ${workers_unit}"
  fi
}

worker_group_is_missing() {
  ! getent group "${worker_group}" >/dev/null
}

worker_user_is_missing() {
  ! getent passwd "${worker_user}" >/dev/null
}

owner_is_outside_the_worker_group() {
  [[ " $(id -nG "${owner}") " != *" ${worker_group} "* ]]
}

work_directory_is_missing() {
  [[ ! -d "${work_directory}" || ! -O "${work_directory}" || "$(stat -c %a "${work_directory}")" != "2770" ]]
}

systemd_is_running() {
  command -v systemctl >/dev/null && [[ "$(systemctl is-system-running 2>/dev/null || true)" != "offline" ]]
}

system_tmux_can_run_the_service() {
  [[ "$("${system_tmux}" -V 2>/dev/null)" =~ ([0-9]+)\.([0-9]+) ]] &&
    (( BASH_REMATCH[1] > 3 || (BASH_REMATCH[1] == 3 && BASH_REMATCH[2] >= 2) ))
}

workers_unit_differs() {
  ! cmp -s "${workers_unit_source}" "${systemd_units}/${workers_unit}"
}

workers_service_is_not_running() {
  ! systemctl is-enabled --quiet "${workers_unit}" 2>/dev/null || ! systemctl is-active --quiet "${workers_unit}" 2>/dev/null
}

add_root_step() {
  root_step_descriptions+=("$1")
  root_step_commands+=("$2")
}

quoted() {
  printf '%q' "$1"
}

name_the_root_steps() {
  echo "Setting up the worker user needs root, in one step run with ${root_runner}, which does in this order:"
  local number
  for number in "${!root_step_commands[@]}"; do
    echo "  $((number + 1)). ${root_step_descriptions[number]}"
    echo "     ${root_step_commands[number]//$'\n'/; }"
  done
}

person_confirms() {
  if [[ "${EDI_CONFIRM_ROOT_STEPS:-}" == "yes" ]]; then
    return 0
  fi
  if [[ ! -t 0 ]]; then
    return 1
  fi
  local answer
  read -r -p "Run these steps as root now? [y/N] " answer
  [[ "${answer}" == [yY]* ]]
}

run_the_root_steps() {
  if "${root_runner}" bash -c "$(root_script)"; then
    echo "The root steps are done."
    name_the_profile_entry
  else
    echo "The root steps failed, so some of them may not be done; run ops/install.sh again, which repeats only what is still missing." >&2
  fi
  if owner_joined_the_worker_group; then
    ask_for_a_new_login
  fi
}

root_script() {
  echo "set -euo pipefail"
  printf '%s\n' "${root_step_commands[@]}"
}

name_the_profile_entry() {
  echo "EDI keeps the isolated copies and task directories in ${work_directory}, and edi health reports the worker user, once ${home}/config/machine.yaml names them:"
  echo "  workers:"
  echo "    user: ${worker_user}"
  echo "    directory: ${work_directory}"
}

owner_joined_the_worker_group() {
  [[ "${owner_joins_the_worker_group}" == "yes" ]] && ! owner_is_outside_the_worker_group
}

ask_for_a_new_login() {
  echo "Log in again and then restart the core with edi down and edi up, so that ${owner} and the core hold the group ${worker_group}."
}

name_what_is_still_missing() {
  echo "The root steps were not run, so this is still to be done:"
  printf '  - %s\n' "${root_step_descriptions[@]}"
  echo "EDI keeps launching workers as ${owner}; run ops/install.sh in a terminal and confirm, or set EDI_CONFIRM_ROOT_STEPS=yes."
}

record_the_installed_build() {
  mkdir -p "$(dirname "${installed_build_record}")"
  echo "${commit}" > "${installed_build_record}"
}

obtain_the_build
set_up_the_worker_user
require_a_core_that_can_start
install_the_executables
keep_the_home_for_its_owner_alone
link_the_skills
record_the_installed_build
echo "EDI is installed: ${bin}/edi, ${bin}/edi-core, ${bin}/edi-speech with its libraries in ${bin}/lib and ${bin}/helloedi, ${installed_from}, with the skills linked into ${skills}."
