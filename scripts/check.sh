#!/usr/bin/env bash
# MediaApp 一键本地门禁：构建 + 单测 + ktlint + detekt。
# 用法：
#   scripts/check.sh            # 无设备步骤（debug 构建 + 单测 + 质量门禁）
#   scripts/check.sh --release  # 追加 assembleRelease（R8 验证，M6 起用）
set -euo pipefail
cd "$(dirname "$0")/.."

TASKS=(
  :app:assembleDebug
  :app:testDebugUnitTest
  :app:ktlintCheck
  :app:detekt
)
if [[ "${1:-}" == "--release" ]]; then
  TASKS+=(:app:assembleRelease)
fi

exec ./gradlew "${TASKS[@]}" --console=plain
