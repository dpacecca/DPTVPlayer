#!/usr/bin/env bash
# Merge the commit Gitea just built into the same branch on GitHub and push it. No force push:
# a merge conflict, or GitHub moving during the push, fails the job and changes nothing there.
# Tags are not pushed, so this never starts a second release from GitHub Actions.
#
# Needs: GH_SYNC_TOKEN (Contents and Workflows read/write on the repository), SYNC_REPO
# (owner/name), SYNC_BRANCH, and a checkout with full history.
set -euo pipefail

: "${SYNC_REPO:?}" "${SYNC_BRANCH:?}"
[ -n "${GH_SYNC_TOKEN:-}" ] || { echo "::error::Add the GH_SYNC_TOKEN secret to sync with GitHub."; exit 1; }
url="${SYNC_URL:-https://github.com/$SYNC_REPO.git}"

# Through the environment, so the token is in neither the process list nor .git/config.
export GIT_CONFIG_COUNT=1
export GIT_CONFIG_KEY_0="http.https://github.com/.extraheader"
export GIT_CONFIG_VALUE_0="AUTHORIZATION: basic $(printf 'x-access-token:%s' "$GH_SYNC_TOKEN" | base64 | tr -d '\n')"
export GIT_AUTHOR_NAME="Gitea sync" GIT_AUTHOR_EMAIL="gitea-sync@localhost"
export GIT_COMMITTER_NAME="$GIT_AUTHOR_NAME" GIT_COMMITTER_EMAIL="$GIT_AUTHOR_EMAIL"

built=$(git rev-parse HEAD)
git fetch --no-tags "$url" "$SYNC_BRANCH"
work=$(mktemp -d)
trap 'git worktree remove --force "$work" 2>/dev/null || true' EXIT
git worktree add --detach "$work" FETCH_HEAD
git -C "$work" merge --no-edit -m "Merge $SYNC_BRANCH from Gitea" "$built"
git -C "$work" push "$url" "HEAD:refs/heads/$SYNC_BRANCH"
echo "GitHub $SYNC_REPO $SYNC_BRANCH is up to date with ${built::7}."
