#!/usr/bin/env bash
# Rotate the local GitHub fine-grained PAT without letting an agent read the token.
# The user types/pastes the token at the hidden prompt; it is never echoed or passed
# as a command-line argument. Usage: ./scripts/rotate_github_token.sh [--repo owner/name]
set -euo pipefail

TOKEN_FILE="${MULTIFLIX_GITHUB_TOKEN_FILE:-$HOME/.multiflix-tv-release/github_token}"
SECRET_NAME="${GITHUB_SECRET_NAME:-}"
REPO=""

while [[ $# -gt 0 ]]; do
  case "$1" in
    --repo) REPO="${2:-}"; shift 2 ;;
    --secret) SECRET_NAME="${2:-}"; shift 2 ;;
    *) echo "Unknown option: $1" >&2; exit 2 ;;
  esac
done

if [[ ! -t 0 ]]; then
  echo "Run this script in an interactive terminal." >&2
  exit 2
fi

printf 'Paste the NEW GitHub fine-grained PAT (hidden, never printed): '
IFS= read -r -s NEW_TOKEN
printf '\n'
NEW_TOKEN="${NEW_TOKEN//$'\r'/}"
NEW_TOKEN="${NEW_TOKEN//$'\n'/}"
if [[ -z "$NEW_TOKEN" ]]; then
  echo "Empty token; nothing changed." >&2
  exit 1
fi

# Validate the token with GitHub using a curl config on stdin (token never in argv/env).
if ! curl -fsS -K - https://api.github.com/user >/dev/null <<EOF
header = "Authorization: Bearer $NEW_TOKEN"
header = "Accept: application/vnd.github+json"
user-agent = "multiflix-token-rotate"
EOF
then
  echo "GitHub rejected the token (or network failed). Nothing changed." >&2
  exit 1
fi
if ! curl -fsS -K - https://api.github.com/repos/pagamim/multiflix-tv >/dev/null <<EOF
header = "Authorization: Bearer $NEW_TOKEN"
header = "Accept: application/vnd.github+json"
user-agent = "multiflix-token-rotate"
EOF
then
  echo "Token is valid but cannot read pagamim/multiflix-tv. Nothing changed." >&2
  exit 1
fi

umask 077
mkdir -p "$(dirname "$TOKEN_FILE")"
TMP="$(mktemp "$(dirname "$TOKEN_FILE")/.github_token.XXXXXX")"
printf '%s' "$NEW_TOKEN" > "$TMP"
chmod 600 "$TMP"
mv -f "$TMP" "$TOKEN_FILE"

# Configure git to use the token from ~/.git-credentials, so the agent can push
# without ever reading or printing the token itself.
CRED_FILE="$HOME/.git-credentials"
CRED_TMP="$(mktemp "$HOME/.git-credentials.XXXXXX")"
if [[ -f "$CRED_FILE" ]]; then
  grep -vE '^https://[^@]*@github\.com/?$' "$CRED_FILE" > "$CRED_TMP" || true
fi
printf 'https://x-access-token:%s@github.com\n' "$NEW_TOKEN" >> "$CRED_TMP"
chmod 600 "$CRED_TMP"
mv -f "$CRED_TMP" "$CRED_FILE"
if [[ -d "${MULTIFLIX_REPO_DIR:-$HOME/multiflix-tv}/.git" ]]; then
  git -C "${MULTIFLIX_REPO_DIR:-$HOME/multiflix-tv}" config --local credential.helper store
fi
unset NEW_TOKEN

# Optional: update a GitHub Actions secret so CI uses the same rotated PAT.
if [[ -n "$SECRET_NAME" && -n "$REPO" && -x "$(command -v gh 2>/dev/null || true)" ]]; then
  if gh auth status >/dev/null 2>&1; then
    gh secret set "$SECRET_NAME" --repo "$REPO" < "$TOKEN_FILE"
    echo "Updated GitHub Actions secret $SECRET_NAME in $REPO."
  else
    echo "gh is not logged in; skipped updating secret $SECRET_NAME." >&2
  fi
fi

echo "Stored the new token in $TOKEN_FILE (mode 600) and configured git credential store."
echo "Now revoke the OLD token in GitHub → Settings → Developer settings → Fine-grained tokens."
echo "Give it only: Repository access = pagamim/multiflix-tv; Contents = Read and write; Metadata = Read."
