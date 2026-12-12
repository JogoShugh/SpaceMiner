#!/usr/bin/env bash
# Shared helpers for the bdd-gates scripts. Sourced, never executed directly.
# Written for bash 3.2 (stock macOS): no mapfile, no associative arrays.
#
# Config: <repo>/.claude/bdd-gates.json (override with BDD_GATES_CONFIG).
# Paths in the config are shell case patterns matched against repo-relative
# paths; `*` also crosses `/`, so `src/main/kotlin/*.kt` covers every subfolder.

bdd_root() {
  if [ -n "${BDD_GATES_ROOT:-}" ]; then echo "$BDD_GATES_ROOT"
  elif [ -n "${CLAUDE_PROJECT_DIR:-}" ]; then echo "$CLAUDE_PROJECT_DIR"
  else git rev-parse --show-toplevel 2>/dev/null || pwd
  fi
}
bdd_config() { echo "${BDD_GATES_CONFIG:-$(bdd_root)/.claude/bdd-gates.json}"; }
bdd_log() { echo "$(bdd_root)/.claude/tdd-events.log"; }
bdd_has_config() { [ -f "$(bdd_config)" ]; }

bdd_value() { jq -r --arg k "$1" '.[$k] // empty' "$(bdd_config)"; }
bdd_list() { jq -r --arg k "$1" '.[$k] // [] | .[]' "$(bdd_config)"; }

# Loads the pattern lists once so matching does not re-run jq per path.
bdd_load() {
  PROD_PATTERNS=(); PROD_EXCLUDES=(); FEATURE_PATTERNS=(); TEST_PATTERNS=(); LINT_PATTERNS=()
  local p
  while IFS= read -r p; do [ -n "$p" ] && PROD_PATTERNS+=("$p"); done < <(bdd_list prodPatterns)
  while IFS= read -r p; do [ -n "$p" ] && PROD_EXCLUDES+=("$p"); done < <(bdd_list prodExcludePatterns)
  while IFS= read -r p; do [ -n "$p" ] && FEATURE_PATTERNS+=("$p"); done < <(bdd_list featurePatterns)
  while IFS= read -r p; do [ -n "$p" ] && TEST_PATTERNS+=("$p"); done < <(bdd_list testPatterns)
  while IFS= read -r p; do [ -n "$p" ] && LINT_PATTERNS+=("$p"); done < <(bdd_list lintPatterns)
}

_bdd_any() {
  local path=$1 pat
  shift
  for pat in "$@"; do
    # Unquoted on purpose: $pat is a glob pattern.
    [[ $path == $pat ]] && return 0
  done
  return 1
}

bdd_is_prod() {
  _bdd_any "$1" ${PROD_PATTERNS[@]+"${PROD_PATTERNS[@]}"} \
    && ! _bdd_any "$1" ${PROD_EXCLUDES[@]+"${PROD_EXCLUDES[@]}"}
}
bdd_is_feature() { _bdd_any "$1" ${FEATURE_PATTERNS[@]+"${FEATURE_PATTERNS[@]}"}; }
bdd_is_lintable() { _bdd_any "$1" ${LINT_PATTERNS[@]+"${LINT_PATTERNS[@]}"}; }

# Absolute path -> repo-relative path. Relative paths pass through unchanged.
bdd_rel() {
  local root
  root=$(bdd_root)
  case "$1" in
    "$root"/*) echo "${1#"$root"/}" ;;
    *) echo "$1" ;;
  esac
}

# True when any feature file is staged, unstaged, or untracked right now.
bdd_features_dirty() {
  local line p
  while IFS= read -r line; do
    p=${line:3}
    p=${p##* -> }
    p=${p#\"}
    p=${p%\"}
    bdd_is_feature "$p" && return 0
  done < <(cd "$(bdd_root)" && git -c core.quotePath=false status --porcelain -uall 2>/dev/null)
  return 1
}

# The Gherkin tools (gherkin/features.mjs, Node), installed beside these scripts.
bdd_gherkin() { echo "$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)/gherkin"; }
bdd_gherkin_ready() {
  command -v node >/dev/null 2>&1 && [ -d "$(bdd_gherkin)/node_modules/@cucumber/gherkin" ]
}
bdd_gherkin_missing() {
  echo "bdd-gates needs Node 18+ and its Gherkin tools: re-run the skill's scripts/install.sh," \
    "or: npm ci --prefix .claude/bdd-gates/gherkin" >&2
}

# Feature files that differ from HEAD: "worktree" (staged, unstaged, untracked or deleted) or "staged".
bdd_changed_features() {
  local p line
  if [ "$1" = staged ]; then
    while IFS= read -r p; do
      bdd_is_feature "$p" && echo "$p"
    done < <(cd "$(bdd_root)" && git -c core.quotePath=false diff --cached --name-only --no-renames 2>/dev/null)
  else
    while IFS= read -r line; do
      p=${line:3}
      p=${p##* -> }
      p=${p#\"}
      p=${p%\"}
      bdd_is_feature "$p" && echo "$p"
    done < <(cd "$(bdd_root)" && git -c core.quotePath=false status --porcelain -uall --no-renames 2>/dev/null)
  fi
}

# What changed in the scenarios against HEAD ("worktree" or "staged"), as features.mjs prints it (JSON).
bdd_feature_changes() {
  local paths=() p
  while IFS= read -r p; do [ -n "$p" ] && paths+=("$p"); done < <(bdd_changed_features "$1")
  (cd "$(bdd_root)" && node --no-warnings "$(bdd_gherkin)/features.mjs" changes --source "$1" -- \
    ${paths[@]+"${paths[@]}"})
}

# The number of scenarios (Cucumber pickles) added, or with their steps changed, in features.mjs's JSON.
bdd_scenarios_touched() { jq '(.added | length) + (.changed | length)' <<<"$1"; }

# Lints feature files with gplint and bdd-gates' rules; prints the findings, false when any fails.
bdd_lint_features() {
  [ $# -gt 0 ] || return 0
  (cd "$(bdd_root)" && node --no-warnings "$(bdd_gherkin)/features.mjs" lint -- "$@")
}

bdd_now() { date -u +%Y-%m-%dT%H:%M:%SZ; }

# Appends one fact to the event log: "<utc-timestamp> <EVENT> <detail...>".
bdd_append() {
  local log
  log=$(bdd_log)
  mkdir -p "$(dirname "$log")"
  echo "$(bdd_now) $*" >> "$log"
}

# Reads the file path from a hook's JSON payload on stdin.
bdd_hook_file_path() { jq -r '.tool_input.file_path // empty'; }

# Refactor mode (scripts/refactor-mode): the author lets one commit change
# production code with no feature change, on the terms .githooks/pre-commit
# checks. Its file is inside the git directory, never in the working tree.
bdd_refactor_file() { echo "$(cd "$(bdd_root)" && git rev-parse --absolute-git-dir)/bdd-refactor"; }
bdd_refactor_present() { [ -f "$(bdd_refactor_file)" ]; }
bdd_refactor_field() { sed -n "s/^$1=//p" "$(bdd_refactor_file)"; }

# True when refactor mode is on for the current HEAD, the commit it was switched on for.
bdd_refactor_on() {
  bdd_refactor_present && [ "$(bdd_refactor_field head)" = "$(cd "$(bdd_root)" && git rev-parse HEAD)" ]
}

# True for a test file or a test fixture (testPatterns), or a feature file,
# which a refactor must leave as it is.
bdd_is_test() {
  _bdd_any "$1" ${TEST_PATTERNS[@]+"${TEST_PATTERNS[@]}"} && return 0
  bdd_is_feature "$1"
}

# The repo root as the folder part of a path, as given and with links resolved, every trailing / taken off:
# an alternation (root/|real/) for an extended regular expression. A spelling that is / is just /.
bdd_root_dirs() {
  _bdd_roots
  printf '%s/|%s/' "$(_bdd_ere "$_bdd_root")" "$(_bdd_ere "$_bdd_real")"
}
_bdd_roots() { # sets _bdd_root and _bdd_real, trimmed
  _bdd_root=$(_bdd_trim "$(bdd_root)")
  _bdd_real=$(_bdd_trim "$(cd "${_bdd_root:-/}" 2>/dev/null && pwd -P || printf '%s' "$_bdd_root")")
}
# The folder part a hook accepts before .claude/bdd-gates/bdd-run.sh or .githooks/pre-commit: none, ./, or the
# root. gate-bash.sh exempts the wrapper by it. protect-gate.sh takes the root's path at the start of a line or
# after &&, || or ;, but a bare (or ./) one only as the whole command, on one line, from the root, so a script of that name in
# another folder is not taken for the gate's.
bdd_call_prefix() { printf '(\\./|%s)?' "$(bdd_root_dirs)"; }
# The working folder is the repo root (either spelling), so a bare .claude/bdd-gates/... names the gate's own.
bdd_in_root() { # <dir>
  local d root
  d=$(_bdd_trim "$1")
  root=$(_bdd_trim "$(bdd_root)")
  [ "$d" = "$root" ] || [ "$(cd "${d:-/}" 2>/dev/null && pwd -P)" = "$(cd "${root:-/}" 2>/dev/null && pwd -P)" ]
}
_bdd_trim() { # <path>: every trailing / taken off; / becomes empty
  local p=$1
  while [ "${p%/}" != "$p" ]; do p=${p%/}; done
  printf '%s' "$p"
}
_bdd_ere() { printf '%s' "$1" | sed 's/[][\\.*^$+?(){}|]/\\&/g'; }

# Runs a Node program on a file once. The program writes its verdict on stdout between two markers, which
# hold a control character no name or reason can hold; anything else Node or a preload writes is not
# taken. stderr goes to a file of its own (or nowhere, when no temporary file can be made). With a
# verdict and status 0, _bdd_verdict holds it. Otherwise it fails and _bdd_why says why: the status and
# the most telling line Node wrote on stderr (FATAL ERROR, an Error: line or a node: message first, then
# any node: line, else the last), with control characters turned into spaces as in names, cut to 200
# bytes on a character boundary.
_bdd_mark=$'\001bdd-verdict\001'
_bdd_node() { # <program> <file>
  local out st errf line rest
  errf=$(mktemp 2>/dev/null) || errf=""
  out=$(node -e "$1" -- "$2" 2>"${errf:-/dev/null}")
  st=$?
  _bdd_verdict=""
  case "$out" in
    *"$_bdd_mark"*"$_bdd_mark"*)
      rest=${out#*"$_bdd_mark"}
      _bdd_verdict=${rest%%"$_bdd_mark"*}
      if [ "$st" = 0 ]; then
        [ -z "$errf" ] || rm -f "$errf"
        return 0
      fi
      ;;
  esac
  line=""
  if [ -n "$errf" ]; then
    line=$(LC_ALL=C grep -m1 -E '^(FATAL ERROR|[A-Za-z]*Error:|node: )' "$errf") \
      || line=$(LC_ALL=C grep -m1 'node:' "$errf") || line=$(LC_ALL=C grep . "$errf" | tail -1)
    rm -f "$errf"
  fi
  line=$(printf '%s' "$line" | LC_ALL=C tr '\000-\037\177' ' ' \
    | LC_ALL=C sed -e $'s/\xc2[\x80-\x9f]/ /g' -e $'s/\xe2\x80[\xa8\xa9]/ /g')
  if [ "$(printf '%s' "$line" | LC_ALL=C wc -c)" -gt 200 ]; then
    # Cut: a character the cut split is dropped, and only that.
    line=$(printf '%s' "$line" | LC_ALL=C cut -c1-200 | LC_ALL=C sed -e $'s/[\xc0-\xff][\x80-\xbf]*$//')
  fi
  if [ "$st" = 0 ]; then
    _bdd_why="Node gave no answer (it ended with status 0 and no verdict${line:+: $line})"
  else
    _bdd_why="it stopped with status $st${line:+: $line}"
  fi
  return 1
}

# The stack's protectedFiles in a config, as the extended regular expression protect-gate.sh matches them
# by, printed on stdout: (^|boundary)(names)(boundary|$), so a name is not taken inside a longer one. Each
# name is matched as it is written: every regular expression character in it is put in a bracket of its own
# ([.] [(] []]), as POSIX defines, and ^ and \ are escaped. A missing config names none.
#
# A config the gates cannot read fails, with why on stdout instead: a path that is there but is no regular
# file, or that cannot be looked up (too long); a file that cannot be opened for reading, or that changed
# while being read; one too big to read; a file that is not valid UTF-8 (a name would then protect nothing);
# a file that is not exactly one JSON object; a protectedFiles that is not a list of names (non-empty
# strings with no control characters, only a missing key meaning none); names that make a pattern grep
# cannot use; or Node missing from the PATH, or failing on it, with Node's own first line of error. Only
# the errors the config causes are put down to it.
#
# Node reads the file once, decodes it strictly and parses it whole (jq decodes raw input in 4096-byte
# chunks, so a character across a chunk boundary would break). protect-gate.sh and install.sh both use it.
bdd_protected_names() { # <config>
  local config=$1 out code prog
  # Node decides even whether the config is there, so without it nothing passes as missing.
  command -v node >/dev/null 2>&1 || { echo "Node is not on the PATH, and the gates need it to read the config"; return 1; }
  if [ ! -f "$config" ]; then
    if [ -e "$config" ] || [ -L "$config" ]; then
      echo "it is there but is no regular file (a dangling link, a folder)"
      return 1
    fi
    # Missing names none. A path the system cannot look up (too long) looks missing to test, so Node tells
    # the two apart by the error code it gets.
    # shellcheck disable=SC2016
    if ! _bdd_node '
      let code = "found";
      try { require("fs").lstatSync(process.argv[1]); } catch (e) { code = e.code || "unknown"; }
      const mark = String.fromCharCode(1) + "bdd-verdict" + String.fromCharCode(1);
      process.stdout.write(mark + code + mark);
    ' "$config"; then
      echo "Node could not look it up ($_bdd_why)"
      return 1
    fi
    code=$_bdd_verdict
    case "$code" in
      ENOENT | ENOTDIR) return 0 ;;
      found) echo "it changed while being read (it is there now)"; return 1 ;;
      *) echo "its path cannot be looked up (${code:-no code})"; return 1 ;;
    esac
  fi
  [ -r "$config" ] || { echo "it cannot be opened for reading (its permissions)"; return 1; }
  # The result is returned and written once, and Node ends on its own: an exit right after a write to a pipe
  # can drop the rest of a long pattern. Only the errors the config causes are put down to it; any other is
  # Node failing.
  # shellcheck disable=SC2016
  prog='
    const verdict = () => {
      let bytes;
      let text;
      try { bytes = require("fs").readFileSync(process.argv[1]); } catch (e) {
        if (["EACCES", "EPERM"].includes(e.code)) return "bad:it cannot be opened for reading (its permissions)";
        if (["ENOENT", "EISDIR", "ELOOP", "ENOTDIR"].includes(e.code)) return "bad:it changed while being read (now missing or no regular file)";
        if (e.code === "ERR_FS_FILE_TOO_LARGE") return "bad:it is too big to read";
        throw e;
      }
      try { text = new TextDecoder("utf-8", { fatal: true }).decode(bytes); } catch (e) {
        if (e.code === "ERR_ENCODING_INVALID_ENCODED_DATA") return "bad:it is not valid UTF-8";
        if (e.code === "ERR_STRING_TOO_LONG") return "bad:it is too big to read";
        throw e;
      }
      let doc;
      try { doc = JSON.parse(text); } catch (e) {
        if (e instanceof SyntaxError) return "bad:it is not exactly one JSON object";
        throw e;
      }
      if (doc === null || typeof doc !== "object" || Array.isArray(doc)) return "bad:it is not exactly one JSON object";
      const names = Object.hasOwn(doc, "protectedFiles") ? doc.protectedFiles : [];
      // A control character (C0, DEL, C1, line and paragraph separators) or a lone surrogate.
      const odd = (n) => {
        for (let i = 0; i < n.length; i++) {
          const c = n.charCodeAt(i);
          if (c < 32 || (c >= 127 && c <= 159) || c === 8232 || c === 8233) return true;
          if (c >= 55296 && c <= 56319) {
            const d = n.charCodeAt(i + 1);
            if (!(d >= 56320 && d <= 57343)) return true;
            i++;
          } else if (c >= 56320 && c <= 57343) return true;
        }
        return false;
      };
      if (!Array.isArray(names) || names.some((n) => typeof n !== "string" || n === "" || odd(n))) {
        return "bad:protectedFiles is not a list of names (non-empty strings with no control characters)";
      }
      const one = (c) => (c === "]" ? "[]]" : c === "^" ? "\\^" : c === "\\" ? "[\\\\]" : `[${c}]`);
      return "ok:" + names.map((n) => n.replace(/[.[\](){}*+?^$|\\]/g, one)).join("|");
    };
    // Any other error is Node failing: its first line, control characters out (as in names), 200 at most.
    const control = (c) => c < 32 || (c >= 127 && c <= 159) || c === 8232 || c === 8233;
    let result;
    try { result = verdict(); } catch (e) {
      const line = String((e && e.message) || e).split("\n")[0];
      result = "fail:" + [...line].map((ch) => (control(ch.charCodeAt(0)) ? " " : ch)).slice(0, 200).join("");
    }
    const mark = String.fromCharCode(1) + "bdd-verdict" + String.fromCharCode(1);
    process.stdout.write(mark + result + mark);
  '
  # A Node that stops before its verdict (a bad option, a crash) says why from the same run.
  _bdd_node "$prog" "$config" || { echo "Node could not read it ($_bdd_why)"; return 1; }
  out=$_bdd_verdict
  case "$out" in
    bad:*) echo "${out#bad:}"; return 1 ;;
    fail:*) echo "Node could not read it: ${out#fail:}"; return 1 ;;
    ok:*) out=${out#ok:} ;;
    *) echo "Node could not read it"; return 1 ;;
  esac
  [ -n "$out" ] || return 0
  out="(^|[^A-Za-z0-9._-])($out)([^A-Za-z0-9._-]|$)"
  grep -Eq -- "$out" <<<"" 2>/dev/null
  [ $? -le 1 ] || { echo "its names make a pattern grep cannot use"; return 1; }
  printf '%s' "$out"
}
