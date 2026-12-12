#!/usr/bin/env bash
# PreToolUse (every tool). Keeps the TDD gate out of Claude's reach: Claude
# may not switch refactor mode on (only the author does, with the prompt
# `refactor-mode on "why"`, see refactor-prompt.sh), and may not change what
# checks it: the gate scripts and config, the git hooks and where git finds
# them, the Claude Code settings that register these hooks, or the event log
# the checks read, or the stack's own quality settings (protectedFiles in the
# config: its linter, coverage and architecture rules). Nor may Claude skip the hooks with --no-verify, name the
# gate in any other tool call (agents, scheduling, messaging, MCP), so Claude
# cannot send the author's switch or a change to the gate by another route. A
# plan, a todo or a question may name the gate, but not the mode.
# Claude may still run the pre-commit check and the test wrapper, and read
# every one of these files. While the config cannot be read, the files it
# protects are unknown, so only reading, asking, todos and plans are allowed
# until the author fixes it. Exit 2 blocks the tool call.
set -o pipefail
. "$(dirname "$0")/lib.sh"

block() {
  echo "Blocked: $1" >&2
  echo "The TDD gate and refactor mode are the author's. Ask them to make this change." >&2
  exit 2
}
unreadable="the gate's check failed, so this call is not let through"
# Whether [text] matches [pattern], whatever the case: git config keys and the default macOS file system
# ignore case, so .Claude/Settings.json is .claude/settings.json and core.hookspath is core.hooksPath. A grep
# error blocks the call, never lets it through.
matches() { # <pattern> <text>
  grep -Eiq -- "$1" <<<"$2"
  case $? in 0) return 0 ;; 1) return 1 ;; *) block "$unreadable" ;; esac
}

# Input that is not exactly one JSON object cannot be checked: a later read of it would see nothing, or two
# calls run together.
input=$(cat)
jq -se 'length == 1 and (.[0] | type) == "object"' >/dev/null 2>&1 <<<"$input" \
  || block "the hook input is not one JSON object, so the call cannot be checked."
tool=$(jq -r '.tool_name // empty' <<<"$input")

# Paths and words that reach the gate. Extended regular expressions, matched whatever the case. Git takes
# any unambiguous start of a long option, so --no-veri is --no-verify.
protected='bdd-refactor|refactor-mode|tdd-events\.log|\.claude/bdd-runs|\.claude/settings|\.claude/bdd-gates|bdd-gates\.json|\.githooks|hooksPath|(^|/)\.git/|--no-veri'
# A shell command can reach the same files without their full path: from inside the folder (cd .claude, then
# bdd-gates or settings.json), by a glob in a hidden folder's name (.cl*de/...), or through a variable that
# holds the folder (d=.claude). These forms are blocked in Bash too. It stays a best effort: a shell has
# more ways to spell a path than a pattern can list.
q="[\"']"
in_shell='(^|[^A-Za-z0-9_.-])(bdd-gates|githooks|tdd-events|bdd-runs)([^A-Za-z0-9_-]|$)'
in_shell+='|(cd|pushd)[[:space:]][^;&|]*(claude|githooks)'
in_shell+='|\.(claude|githooks)[^[:space:];&|]*[][*?]'
in_shell+="|(^|[[:space:]/=]|$q)\\.[^[:space:]/;&|]*[][*?][^[:space:]/;&|]*/"
in_shell+="|=$q?[^[:space:];&|]*\\.(claude|githooks)"

# The stack's quality settings, by file name, wherever they sit in the repo (bdd_protected_names, lib.sh). A
# config the gates cannot read protects nothing it names, so every call that can change files is blocked
# until the author fixes it; so is one whose names make a pattern grep cannot use.
config=${BDD_GATES_CONFIG:-${BDD_GATES_ROOT:-${CLAUDE_PROJECT_DIR:-.}}/.claude/bdd-gates.json}
bad_config=""
bad_why=""
if files=$(bdd_protected_names "$config"); then
  # The pattern as bdd_protected_names built it and checked grep can use it.
  [ -z "$files" ] || protected="$protected|$files"
else
  bad_config=$config
  bad_why=${files:-the config check failed}
fi

case "$tool" in Read | Grep | Glob | LS | AskUserQuestion | TodoWrite | ExitPlanMode | TaskCreate | TaskUpdate | TaskList | TaskGet) ;; *)
  [ -z "$bad_config" ] || block "$bad_config cannot be read: $bad_why. So the files it protects are unknown."
  ;;
esac

case "$tool" in
  Bash)
    command=$(jq -r '.tool_input.command // empty' <<<"$input")
    # Running the pre-commit check or the test wrapper is allowed: by the repo
    # root's path as a command of its own (at the start, or after &&, || or ;),
    # or bare (or ./) as the whole command, from the repo root. A bare path in a
    # longer command could follow a change of folder, however it is spelled, and
    # then name some other script of that name, so it is checked as text.
    # Each step fails closed: a pattern the tools cannot use blocks the call.
    gate='(\.githooks/pre-commit|\.claude/bdd-gates/bdd-run\.sh)'
    rooted='(^|&&|\|\||;)[[:space:]]*('"$(bdd_root_dirs)"')'"$gate"'([[:space:]]|;|&|\||$)'
    rest=$(sed -E "s#${rooted//#/\\#}#\\1 \\4#g" <<<"$command") || block "$unreadable"
    cwd=$(jq -r '.cwd // empty' <<<"$input")
    alone='^[[:space:]]*(\./)?'"$gate"'([[:space:]]+[^;&|`$()<>]*)?$'
    # One line ($(jq) has taken trailing newlines off). With no cwd in the payload the folder is unknown, so
    # only the rooted form counts.
    if [[ $command != *$'\n'* ]] && [ -n "$cwd" ] && bdd_in_root "$cwd"; then
      grep -Eq -- "$alone" <<<"$command"
      case $? in
        0) rest="" ;;
        1) ;;
        *) block "$unreadable" ;;
      esac
    fi
    grep -Eiq -- "$protected|$in_shell" <<<"$rest"
    case $? in
      0)
        # A gate script run as a command (first word, or after bash/sh/zsh), and nothing else protected named:
        # it means to run it, so say how. A write to it, or another cause, gets the plain block.
        named="$gate([[:space:]]|;|&|\\||\"|'|$)"
        run="(^|&&|\\|\\||;|\\|)[[:space:]]*((bash|sh|zsh)[[:space:]]+)?[^[:space:];&|<>]*$named"
        others=$(sed -E "s#${named//#/\\#}# #g" <<<"$rest") || block "$unreadable"
        if grep -Eq -- "$run" <<<"$rest" && ! grep -Eiq -- "$protected|$in_shell" <<<"$others"; then
          root=$(_bdd_trim "$(bdd_root)")
          alone_hint=""
          [ -n "$cwd" ] && bdd_in_root "$cwd" \
            && alone_hint=" Or bare, as the whole command on one line from the repo root, with plain args (no ; & | \` $ ( ) < >)."
          block "this command runs a gate script in a form protect-gate does not let through. To run the check or the wrapper, call it by its path ($root/.githooks/pre-commit, $root/.claude/bdd-gates/bdd-run.sh) as a command of its own: at the start or after &&, || or ;, followed by a space, ;, &, | or the end.${alone_hint}"
        fi
        block "this command reaches the TDD gate or refactor mode."
        ;;
      1) ;;
      *) block "$unreadable" ;;
    esac
    # git commit -n is --no-verify. Matched as written: -N is another option.
    grep -Eq -- 'git[^;&|]*[[:space:]]commit([[:space:]][^;&|]*)?[[:space:]]-[a-zA-Z]*n' <<<"$command"
    case $? in 0) block "git commit -n skips the hooks." ;; 1) ;; *) block "$unreadable" ;; esac
    ;;
  Edit | Write | MultiEdit | NotebookEdit)
    path=$(jq -r '.tool_input.file_path // .tool_input.notebook_path // empty' <<<"$input")
    if matches "$protected" "$path"; then
      block "$path is part of the TDD gate or refactor mode."
    fi
    ;;
  Read | Grep | Glob | LS)
    # Reading the gate is allowed.
    ;;
  mcp__*)
    # An MCP tool may write files or run commands: its whole input may not
    # name the gate or the mode.
    if matches "$protected" "$(jq -c '.tool_input // {}' <<<"$input")"; then
      block "this call names the TDD gate or refactor mode."
    fi
    ;;
  ExitPlanMode | TodoWrite | AskUserQuestion | TaskCreate | TaskUpdate | TaskList | TaskGet)
    # A plan, a todo or a question stays in this session: it may name the gate
    # (a step that runs the pre-commit check), but not the mode.
    if matches 'bdd-refactor|refactor-mode' "$(jq -c '.tool_input // {}' <<<"$input")"; then
      block "this call names refactor mode."
    fi
    ;;
  *)
    # Any other tool (agents, remote and scheduled ones included, messaging,
    # scheduling): its whole input may not name the gate or the mode. A remote
    # or scheduled agent runs where these hooks may not.
    if matches "$protected" "$(jq -c '.tool_input // {}' <<<"$input")"; then
      block "this call names the TDD gate or refactor mode."
    fi
    ;;
esac
exit 0
