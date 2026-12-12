#!/usr/bin/env bash
# Records one BDD run in the event log: "BDD_RUN PASS|FAIL [key=value...] [results=<file>]".
# The one writer of BDD_RUN lines, for the wrapper (bdd-run.sh) and for a stack's native hook alike.
#   record-run.sh PASS|FAIL [messages=<ndjson> [from=<dir>]...] [within=<dir>] [key=value...]
# messages: Cucumber's message stream for the run (the "message" plugin). Reduced to one status per scenario
# (gherkin/features.mjs results), kept as .claude/bdd-runs/<stamp>-<n>.json, and the stream deleted, so the
# next run can never be judged by this one's. within: the build's folder, so a classpath uri finds its
# feature file; from=, right after a messages=, is that one stream's own within. Other key=value pairs (module=, total=, reason=...) go into the line as they are.
set -o pipefail
. "$(dirname "$0")/lib.sh"

status=${1:-}
case "$status" in PASS|FAIL) ;; *) echo "usage: record-run.sh PASS|FAIL [messages=<file> [from=<dir>]...] [within=<dir>] [k=v...]" >&2; exit 2 ;; esac
shift

messages=()
froms=()
within=""
fields=()
for arg in "$@"; do
  case "$arg" in
    messages=*) messages+=("${arg#messages=}"); froms+=("") ;;
    from=*) [ ${#froms[@]} -eq 0 ] || froms[${#froms[@]}-1]=${arg#from=} ;;
    within=*) within=${arg#within=} ;;
    *) fields+=("$arg") ;;
  esac
done

root=$(bdd_root)
out=""
present=()
present_from=()
i=0
for m in ${messages[@]+"${messages[@]}"}; do
  if [ -s "$m" ]; then present+=("$m"); present_from+=("${froms[$i]:-$within}"); fi
  i=$((i + 1))
done
if [ ${#present[@]} -gt 0 ] && bdd_gherkin_ready; then
  runs=$root/.claude/bdd-runs
  mkdir -p "$runs"
  stamp=$(date -u +%Y%m%dT%H%M%SZ)
  # Claimed atomically (noclobber), as the modules of a parallel build record in the same second. The next
  # name is tried only while the name was taken: a folder that cannot be written records the run without
  # results, and never loops.
  n=1
  while [ "$n" -le 1000 ]; do
    if (set -C; : > "$runs/$stamp-$n.json") 2>/dev/null; then out=$runs/$stamp-$n.json; break; fi
    [ -e "$runs/$stamp-$n.json" ] || break
    n=$((n + 1))
  done
fi
# Each stream is read within its own folder, so two projects' features/a.feature stay apart; the
# scenarios of all of them make one results file.
results_of() { # <stream> <within or empty>
  local rel_within=""
  [ -n "$2" ] && rel_within=$(bdd_rel "$(cd "$2" 2>/dev/null && pwd || echo "$2")")
  (cd "$root" && node --no-warnings "$(bdd_gherkin)/features.mjs" results ${rel_within:+--within "$rel_within"} -- "$1")
}
# One part per stream, then one file; a scenario in two streams (two target frameworks) keeps its worst.
all_results() { # <out>
  local i=0 parts=() ok=0
  while [ "$i" -lt ${#present[@]} ]; do
    parts+=("$1.part$i")
    results_of "${present[$i]}" "${present_from[$i]}" > "$1.part$i" || ok=1
    i=$((i + 1))
  done
  [ "$ok" -eq 0 ] && (cd "$root" && node --no-warnings "$(bdd_gherkin)/features.mjs" merge -- "${parts[@]}") > "$1"
  ok=$?
  rm -f "${parts[@]}"
  return $ok
}
if [ -n "$out" ]; then
  if all_results "$out"; then
    fields+=("results=.claude/bdd-runs/$stamp-$n.json")
  else
    rm -f "$out"
  fi
fi
# Read or not, the streams go, so the next run can never be judged by this one's.
[ ${#present[@]} -eq 0 ] || ! bdd_gherkin_ready || rm -f "${present[@]}"

bdd_append "BDD_RUN $status${fields[@]+ ${fields[*]}}"
