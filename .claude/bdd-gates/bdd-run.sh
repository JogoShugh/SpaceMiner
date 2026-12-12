#!/usr/bin/env bash
# Runs the BDD suite and records "BDD_RUN PASS|FAIL" in the event log, pass or
# fail. For stacks with bddLogging "wrapper" (no native build hook that runs
# after a failed test task). Exits with the suite's own exit code.
#
# Extra args filter the run (one scenario, one project). They reach bddCommand as
# its "$@" (or "${@}"), written where they go: scripts/dotnet-builds.sh test "$@".
# The check is by text: "$@" must be a word of the command itself, not in a comment
# or a quoted inner script, or the args are dropped. They are never read as shell code. A bddCommand without that text (an older
# config) refuses args: guessing where they would go loses them or runs them as a
# command. A filtered run is not a BDD run: it leaves scenarios out, so it records
# nothing, and only a run of the whole suite counts.
set -o pipefail
. "$(dirname "$0")/lib.sh"

bdd_has_config || { echo "bdd-run: no $(bdd_config)" >&2; exit 1; }
cmd=$(bdd_value bddCommand)
[ -n "$cmd" ] || { echo "bdd-run: bddCommand not set in $(bdd_config)" >&2; exit 1; }

if [ $# -gt 0 ]; then
  case "$cmd" in
    *'"$@"'* | *'"${@}"'*) ;;
    *)
      echo "bdd-run: bddCommand in $(bdd_config) takes no args: write \"\$@\" as a word of the BDD runner's own command, after its args (not in a comment, nor after || or ;)" >&2
      exit 2
      ;;
  esac
  cd "$(bdd_root)" || exit 1
  bash -c "$cmd" bdd-run "$@"
  ec=$?
  echo "bdd-run: a filtered run (with args) is not recorded; run the wrapper with no args for a BDD_RUN" >&2
  exit $ec
fi

here=$(cd "$(dirname "$0")" && pwd)
cd "$(bdd_root)" || exit 1
# bddMessages: where the runner writes Cucumber's message stream, as one or more space-separated paths or
# patterns from the repo root, in which * matches across folders as in the other patterns (a suite per test
# project, each in its own output folder). Cleared first, so a run that never reaches the scenarios cannot
# be judged by an older stream.
pattern=$(bdd_value bddMessages)
real=$(pwd -P)
streams() { # every path the patterns name now; a pattern that matches nothing names nothing
  [ -n "$pattern" ] || return 0
  local p
  set -f
  for p in $pattern; do
    # An absolute pattern inside the repo is read from the repo root, as the other patterns are.
    case "$p" in "$PWD"/*) p=${p#"$PWD/"} ;; "$real"/*) p=${p#"$real/"} ;; esac
    case "$p" in
      *[*?[]*) find . \( -name .git -o -name node_modules \) -prune -o -type f -path "./$p" -print | sed 's#^\./##' ;;
      *) printf '%s\n' "$p" ;;
    esac
  done
  set +f
}
# The folder a stream belongs to, so a feature path in it is read within the test project: the one above the
# build output folder (bin, obj, build, out, target) nearest the stream, then the nearest not git-ignored.
owner() {
  local d rest
  d=$(dirname "$1")
  rest=$d
  while [ "$rest" != . ] && [ "$rest" != / ]; do
    case "${rest##*/}" in bin|obj|build|out|target) d=$(dirname "$rest"); break ;; esac
    rest=$(dirname "$rest")
  done
  while [ "$d" != . ] && [ "$d" != / ] && git check-ignore -q "$d" 2>/dev/null; do d=$(dirname "$d"); done
  printf '%s\n' "$d"
}
while IFS= read -r m; do rm -f "$m"; done < <(streams)
bash -c "$cmd" bdd-run "$@"
ec=$?

status=PASS
[ $ec -eq 0 ] || status=FAIL
args=()
while IFS= read -r m; do args+=("messages=$m" "from=$(owner "$m")"); done < <(streams)
"$here/record-run.sh" "$status" "exit=$ec" ${args[@]+"${args[@]}"}
exit $ec
