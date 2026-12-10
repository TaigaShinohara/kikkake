#!/bin/bash
# きっかけ — 単体テスト＋JVM画面検証ランナー（docs/VERIFICATION.md）。
#
#   ./run-tests.sh          全部実行。スクショはゴールデン（app/src/test/screenshots/）と照合
#   ./run-tests.sh record   全部実行。スクショを再記録（目視確認してからゴールデンとして確定）
#   ./run-tests.sh ci       全部実行。スクショの照合はしない（CI と同じ。フォント差で環境により崩れるため）
#
# 追加の Gradle 引数はそのまま渡す（例：./run-tests.sh verify --tests '*StoreSafetyTest'）。
set -euo pipefail
cd "$(dirname "$0")"
MODE="${1:-verify}"
[ $# -gt 0 ] && shift
case "$MODE" in
  verify) ROBORAZZI=(-Proborazzi.test.verify=true) ;;
  record) ROBORAZZI=(-Proborazzi.test.record=true) ;;
  ci) ROBORAZZI=() ;;
  *) echo "usage: $0 [verify|record|ci] [gradle args...]" >&2; exit 2 ;;
esac

# shellcheck source=scripts/find-jdk.sh
source scripts/find-jdk.sh
echo "JAVA_HOME=$JAVA_HOME"

# 署名鍵（.local/）が無い環境でも単体テストは回せるよう、鍵が無ければ CI 扱いにする
if [ ! -f .local/kikkake.keystore ]; then
  export CI=true
fi

# スクショは前回の結果を使い回さないよう、テストを毎回走らせる（--rerun）
exec ./gradlew :app:testDebugUnitTest --rerun ${ROBORAZZI[@]+"${ROBORAZZI[@]}"} "$@"
