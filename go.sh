#!/usr/bin/env bash
# pushes the check of the free channels during a match; read it with: git fetch -f origin probe:refs/remotes/origin/probe
set -e; cd "$(dirname "$0")"; rm -rf .git; git init -q -b probe-try; git add -A; git -c user.name=Claude -c user.email=noreply@anthropic.com commit -q -m "${1:-the free channels during a match}"; git push -q -f "$(git -C /home/claude/drivecast-tv remote get-url origin)" probe-try; echo pushed
