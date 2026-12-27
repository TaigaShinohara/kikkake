# きっかけ (Kikkake)

**きっかけを置くだけで、スマホが動く。**

自動化アプリをもっと簡単に。①きっかけ → ②やること → ③条件（任意）を、色分けされたブロックから選ぶ3ステップで、誰でも自動化が作れるAndroidアプリです。

- きっかけ17種：時刻・場所・電池残量・Wi-Fi・充電開始・アプリを開いたら など
- やること41種：通知・声で知らせる・音・おやすみモード・ライト・明るさ など
- 自動化の判定は端末内で行います。天気・Gemini API・Web リクエストを選んだ場合の外部通信と、Android のバックアップについては [プライバシーポリシー](docs/policy/index.html) を参照してください。

## 端末で試す前に（v2.22.0）

最初の画面で「仕掛ける」を押すと、10秒後（またはケーブルを挿した時）に端末が1回だけ振動するか話します。保存や許可は不要で、画面を離れると取りやめます。一覧の51例の「見本を動かす」は絵だけが動きます。追加は別の操作です。

「つくったもの」では、各カードの「要設定」から不足している設定へ進めます。「今すぐ実行」は条件と待ち時間を飛ばして実際に動かします。自動実行の確認にはカードの「実行履歴」を開いてください。見守りの開始前には、電池が減っても自動で動きません。

夜の例は22時に着信を消音し、選んだ時刻に変更前の着信モードへ戻します。変更を取り消すにはカードの「今すぐ元に戻す」を使います。本人があとで別の値に変更した場合はその設定を維持します。タイミングや動作は端末の許可と省電力設定に左右されます。

[2.22.0 の体験の採点](docs/EXPERIENCE_SCORE_2026-12-27.md) ・ [2.21.0 の変更と検証](docs/UX_FOLLOWUP.md) ・ [2.20.0 の検証記録](docs/KARAKURI_2_20.md) ・ [掲載資料案](store/ja-JP/review.md)

## 開発

- パッケージ: com.taigashinohara.kikkake
- 必要なもの：JDK 17 または 21（`scripts/find-jdk.sh` が自動で選ぶ。固定するなら `KIKKAKE_JAVA_HOME`）、Android SDK 35-36。Gradle 8.9 は wrapper で入る
- ビルド: `./build.sh :app:assembleDebug`／リリースAPKとAAB: `./build.sh :app:assembleRelease :app:bundleRelease`（専用鍵 `.local/` があればそれを使う。無ければ標準のデバッグ署名。Play へ出すときは専用鍵が要る）
- テスト: `./run-tests.sh`（単体テスト＋スクショのゴールデン照合）、`./run-tests.sh record`（スクショ再記録）、`./run-tests.sh ci`（照合なし＝CI と同じ）。詳細は docs/VERIFICATION.md
- ストア審査のリスク: docs/PLAY_POLICY_RISK_2026-12.md
- 仕様: docs/SPEC.md ／ アート方針: docs/ART_DIRECTION.md ／ UIカタログ: docs/UI_CATALOG.md

## 署名

- 専用鍵（kikkake のみで使用）。Google Play App Signing を使い、この鍵はアップロード鍵として扱う。
- 証明書 SHA-256：`6f8a01f39c5696c348a2773c6bb00d4fa4e69fb09ce0516c8a1d9a1b0ac08278`（`app/build.gradle.kts` で照合し、違えばビルドを止める）
- 保管：1Password `Developer` 保管庫「kikkake / Android署名 / 現役」（鍵ファイル・パスワード・別名・指紋）
- 手元の置き場：`.local/kikkake.keystore` と `.local/signing.properties`（Git対象外）。あるときは指紋が違うとビルドを止める。無いときは鍵を作らず、標準のデバッグ署名に落とす
- 別のマシンでは、1Password の項目から上の2ファイルを戻す（`op read "op://Developer/<項目ID>/keystore" --out-file .local/kikkake.keystore` など）

## ライセンス

MIT License
