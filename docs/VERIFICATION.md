# 実機なし検証（交付前チェック）

2026-11-23 の標準化（AGENTS.md「Pre-delivery UI verification standard」）に基づく、
きっかけの JVM 検証の正本。エミュレータの無いビルド VM でも、画面の崩壊・真っ白・
遷移破綻を交付前に捕まえるための仕組み。

## 回し方（2026-12-10 改訂：このMacと CI で同じ手順）

```bash
./run-tests.sh          # 全部実行（スクショはゴールデンと照合＝verify）
./run-tests.sh record   # 全部実行（スクショを再記録。目視確認してからゴールデンとして確定）
./run-tests.sh ci       # 全部実行（スクショ照合なし。CI と同じ）
./run-tests.sh verify --tests '*StoreSafetyTest'   # 追加の Gradle 引数はそのまま渡る
```

- 中身は `./gradlew :app:testDebugUnitTest --rerun` に、Roborazzi の切り替え
  （`-Proborazzi.test.verify=true`／`-Proborazzi.test.record=true`）を付けたもの。
  `app/build.gradle.kts` の `tasks.withType<Test>` が、この Gradle プロパティをテスト JVM のシステムプロパティへ渡す。
- JDK は `scripts/find-jdk.sh` が自動で選ぶ（17 か 21 で、このマシンで実際に `java -version` が通るもの）。
  シェルの `JAVA_HOME` が別アーキテクチャ用の JDK（例：`/usr/local/opt/openjdk@17`、「Bad CPU type」で起動しない）を
  指していても飛ばす。場所を固定したいときは `KIKKAKE_JAVA_HOME` を指定する。`gradle.properties` の
  `org.gradle.java.home` は環境ごとに違うため使わない。
- 署名鍵（`.local/`）が無い環境（CI、git worktree など）では `CI=true` として鍵なしで回す。
- Gradle を直接回す場合は `./build.sh <タスク>`（JDK を選んでから `./gradlew` を呼ぶだけ）。
- CI（`.github/workflows/ci.yml`）は `./gradlew :app:testDebugUnitTest`（照合なし）。スクショのゴールデン照合は
  フォント差で環境により崩れるため、手元の `./run-tests.sh` で行う。
- `lintRelease` は 2026-12-10 時点で WizardScreen.kt の MissingPermission 1件で失敗するため、CI には入れていない。
  権限まわりの修正（別作業）が main に入って `./build.sh :app:lintRelease` が通るようになったら、CI の
  Unit tests の後に `./gradlew :app:lintRelease` を足す。

## テスト構成（2026-12-20）

全件数は実行後に `app/build/test-results/testDebugUnitTest/TEST-*.xml` の tests を合計して確認する。
ロジック、保存・復旧、権限、バックグラウンド処理、端末 AI、下書き、画面遷移と表示を検証する。

ゴールデン画像は `app/src/test/screenshots/`（29枚）。記録後は全枚を目視確認する。
「からくり坂」では初回・一覧・工作台・ヘルプに加え、部品一覧、ゲート通過、連動、静止、
小型端末の文字200%、横向き、タブレット、ダーク表示のアイコン・ウィジェットと履歴を含む。
見本を押しても保存されないこと、100件の一覧から履歴へ移動できることも確認する。

専用 Android 11 エミュレーターでの確認は次の順で行う。

- 旧版のデータを残して上書きし、動作の順序・条件・有効状態を比較する。
- 再起動後、時刻変更やアプリの起動前に `dumpsys alarm` で AlarmReceiver を確認する。時刻変更も再登録の契機になるため、通知試験とは分ける。
- 時刻指定の通知はアプリを開かずに待ち、通知本文・実行履歴・次回登録を照合する。アニメーション倍率 0 で「今すぐ実行」の結果も確認する。
- 起動計測は起動直後のシステム負荷を避ける。起動待ちタイムアウトと、イベントログの ANR は区別し、対象プロセスを記録する。読み上げ用の情報と実際の TalkBack 音声の確認も分ける。

> 以下「この VM 固有の注意」と各版の結果は、2026-11 の別 VM（`~/workspace/tools` のミラー・ビルドロック・
> JUnitCore 直叩き）時代の記録。現行の手順は上の「回し方」。

## なぜ Paparazzi ではなく Roborazzi か

当初 Paparazzi 1.3.5 で進めたが、Robolectric と同居させると Paparazzi の Renderer が
`android.os.Build` の内部クラスを layoutlib の `_Original_Build` と突き合わせる処理
（configureBuildProperties）で落ちる（内部クラスの顔ぶれが android-all と layoutlib で違う）。
Roborazzi は Robolectric のネイティブグラフィクス上でそのまま撮れるため同居できる。
方式は QRいっき読みの実績方式（captureRoboImage 直接呼び＋ゴールデン照合）に合わせた。

## この VM 固有の注意（旧環境・2026-11 の記録）

- **ComponentActivity の宣言**：Compose テストルールが使う `androidx.activity.ComponentActivity` は
  ライブラリのマニフェストに無く、Robolectric が起動できずに落ちる。`app/src/debug/AndroidManifest.xml`
  で debug ビルドだけに宣言してある（release には含まれない）。
- **android-all のオフライン種まき**：Robolectric の android-all は Java の直接通信では取得できない。
  run-tests.sh がローカルミラーのディスクキャッシュから `app/build/robolectric-deps/` へコピーし、
  `-Drobolectric.offline=true` で読ませる。キャッシュに無い環境では HTTP ミラー経由にフォールバック。
- **java.io.tmpdir の逃がし先**：Robolectric はネイティブライブラリを tmpdir へ展開する。
  この VM の /tmp は 512MB の tmpfs で、他プロジェクトの展開残骸と奪い合って満杯になる
  （"No space left on device" で native runtime のロードが落ちる）。run-tests.sh は
  `-Djava.io.tmpdir=app/build/jvmtmp` を指定してワークスペース側へ逃がしている。
- **ビルド直列化**：コンパイルもテスト実行も with-build-lock.sh 経由（全プロジェクト同時2本まで）。

## 結果（2026-11-23 初回）

- record：全26件合格。ゴールデン6枚を全枚目視確認（ホーム／オンボーディング／Step1／Step3／
  大きな文字2枚）— 崩壊・見切れ・真っ白なし。大きな文字でもタイルの「テスト」が欠けず、
  Step3 の条件チップは FlowRow で行折り返しになることを確認（v2.2.4／v2.2.5 の事故の再発なし）。
- verify：全26件合格（ゴールデン照合一致）。

## 結果（2026-11-24、v2.3.0）

- verify：全28件合格（ゴールデン照合一致）。ゴールデン7枚を目視確認
  （フィード先頭カード＝フローチップ・ひとこと・追加済み表示に崩れなし／ホーム2枚は差替後も崩れなし）。
- フィード遷移テストの教訓：LazyColumn は画面外の項目を合成しない／合成しても bounds 0 で押せない。
  テストでは対象を `performScrollToIndex` で画面内へ入れてから探す・押すこと。
  部分一致のテキスト検索はスナックバー文言にも当たるため、タイル名は完全一致で探すこと。

## 結果（2026-11-24、v2.4.0）

- verify：全28件合格（ゴールデン照合一致）。フィードのゴールデンをワクワク仕様
  （色巡回＋グラデ帯＋バッジ）で再記録し目視確認（先頭カードのタイトル折り返し崩れを
  バッジ位置の移動で修正済み）。テンプレは18件に増量したが、フィード遷移テストの
  対象（先頭側の並び）は不変のため既存テストのまま合格。
- release ビルド注意：`lintVitalAnalyzeRelease` が "For input string: 37.2" で落ちるのは
  SDK プラットフォーム android-37.2 の版文字列を旧 AGP lint が解析できない環境要因
  （アプリの不具合ではない）。当面は `-x lintVitalAnalyzeRelease` を付けてビルドする。

## 結果（2026-11-24、v2.5.0）

- verify：全28件合格（ゴールデン照合一致）。テンプレ31件化に伴いフィードの
  件数表示が「全31件」になった分だけゴールデンを再記録し目視確認（先頭カード群は不変）。
  新規テンプレ13件は全てエンジン側の param 仕様（SUN_EVENT の "sunset@緯度,経度"、
  LOCATION の "arrive@…"、REPEAT の "3回"、WALLPAPER の色名、NOTIFICATION_POSTED の
  "パッケージ|キーワード"）を実コードで確認してから作成した。

## 結果（2026-11-24、v2.6.0）

- verify：全29件合格（ゴールデン照合一致）。フィードのホーム化に伴いゴールデンを
  組み替え：起動直後＝ launch_feed.png（フロートボタン「マイセット（2件）」が見える）、
  マイセット画面＝ myset.png（遷移テスト内で撮影する方式を新設）、旧 home_with_macros 系は廃止。
  遷移テストは「起動→フィード」「FAB→マイセット」「マイセット→ウィザード」を実遷移で確認。
  両画面とも目視確認済み（崩壊・見切れなし）。

## v2.7.0（2026-11-24）UX審査の致命的4件の再設計

- verify：全30件合格（ゴールデン照合一致）。新規＝初回フィード＋試し置きカードの
  フローテスト2件（表示／電池選択→追加→「今すぐ試す」表示）とゴールデン
  launch_feed_trial.png。旧オンボーディングのテスト・ゴールデンは廃止。
- ゴールデン変化：launch_feed.png（導入文から「全31件」削除、追加済みカードの
  チップ整理）、myset.png（ヘッダーは「使い方」のみ、管理系は「その他の設定」に
  畳み）。全画面を目視確認済み（崩壊・見切れなし、試し置きカードの3択と
  「許可が要る」チップも表示確認）。

## v2.8.0（2026-11-25）カードの情報最小化＋ブックマーク

- verify：全33件合格（ゴールデン照合一致）。新規＝展開フローテスト
  （畳んだ状態ではフローが見えず、「仕組みを見る」で開く）と
  ブックマークのフローテスト（🔖保存→ブックマーク画面で見返す）、
  ゴールデン bookmarks.png を追加。
- ゴールデン変化：フィード系は全て折りたたみカードの見た目に更新。
  全画面を目視確認済み（カードはタイトル＋ひとこと＋チップ＋ボタンだけに
  軽くなり、崩壊・見切れなし）。

## v2.9.0（2026-11-25）テンプレ20件追加＋フィード軽量化

- verify：全34件合格（ゴールデン照合一致）。新規＝テンプレ健全性テスト
  （51件・macroName重複なし・動作とひとことが空でない）。
- 軽量化：許可要否の判定をカードごとの計算から全件一括の事前計算
  （rememberPermNeeds）に変更。フィード先頭のゴールデンは不変で、
  新テンプレは下スクロール側に追加（目視はフィード先頭で崩壊なしを確認）。

## v2.10.0（2026-11-25）ヘッダー修正＋他画面の情報量統一＋「つくる」の最適化

- verify：全35件合格（ゴールデン照合一致）。新規＝タイル要約テスト
  （文面を出さず「ほかN件」形式になること）。
- ゴールデン変化：フィードヘッダー（タイトル2段＋ブックマークピル）と
  マイセット（短いタイル要約＋コンパクトな権限チェック）を目視確認済み。
- 「＋つくる」の重さは実機体感のみで測れる性質のため、JVM検証の対象外
  （原因の同期列挙を非同期化したことはコードで確認済み）。実機待ち行列へ。

## v2.11.0（2026-11-25）全体最適化

- verify：全36件合格（ゴールデン照合一致＝見た目の変化なし）。新規＝
  missingPermKeys スナップショット版の純粋判定テスト。
- 最適化の内訳：許可スナップショット化（フィード初回表示の問い合わせ
  約460回→9回）、MacroStore 解析キャッシュ、アプリ選択アイコンの
  LruCache 化。体感速度は実機のみで測れるため実機待ち行列へ。

## 2026-12-10 手順の改訂（run-tests.sh を Gradle 直実行へ）

- run-tests.sh を `~/workspace/tools`（旧VM用）依存から、`./gradlew :app:testDebugUnitTest` 直実行へ改めた。
  JDK は `scripts/find-jdk.sh` で自動選択。
- verify（このMac、temurin-17 を自動選択）：全96件合格（ゴールデン9枚と一致）。main（PR #26）へ rebase 後は全109件で再確認。
- 照合が効いていることの確認：feed_first.png を別画像に差し替えて `./run-tests.sh verify --tests '*ScreenshotTest'` を
  回すと feed_firstCards が失敗した（確認後に元へ戻した）。
