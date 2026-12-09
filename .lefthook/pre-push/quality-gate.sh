#!/usr/bin/env sh
#
# pre-push: the full mechanical gate.
#
# This is the one gate command, never a faster hook-only subset. In CI the pull-request jobs of
# .github/workflows/verify.yml together run exactly its tasks: `static` is this command minus `test` and
# `jacocoTestCoverageVerification`, and `test-core` plus `test-ui` are those two tasks. A green push therefore
# implies green pull-request jobs for the same tree (design.md D8; the job table is in
# docs/project/ci-and-hooks.md). CI adds only what needs the network (the license report) or the Linux runner.
#
# It lives here rather than inline in lefthook.yml because lefthook filters pre-push *jobs* against
# `{push_files}` and skips them when that list is empty, which happens on ordinary pushes. Scripts are not
# file-filtered. See the pre-push comment block in lefthook.yml for the full reasoning.
#
# Bypass with `git push --no-verify` and let CI be the gate instead.

set -eu

exec ./gradlew clean build check spotlessCheck
