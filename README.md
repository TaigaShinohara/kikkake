# きっかけ (Kikkake)

**きっかけを置くだけで、スマホが動く。**

自動化アプリをもっと簡単に。①きっかけ → ②やること → ③条件（任意）を、色分けされたブロックから選ぶ3ステップで、誰でも自動化が作れるAndroidアプリです。

- きっかけ17種：時刻・場所・電池残量・Wi-Fi・充電開始・アプリを開いたら など
- やること41種：通知・声で知らせる・音・おやすみモード・ライト・明るさ など
- 自動化の判定は端末内で行います。天気・Gemini API・Web リクエストを選んだ場合の外部通信と、Android のバックアップについては [プライバシーポリシー](docs/policy/index.html) を参照してください。

## からくり坂（v2.20.0）

初回の「見本を動かす」で、設定を保存せずに玉を転がせます。条件はゲート、やることは実行順に最大3台の装置と残りの件数で表示します。仕上げでは「条件に合う」「見送る」の両方を見られます。「今すぐ実行」は条件と待ち時間を飛ばして端末で実行します。「最近の実行」で手動実行と自動実行を区別できます。

[2.20.0 の検証記録](docs/KARAKURI_2_20.md) ・ [掲載資料案](store/ja-JP/review.md)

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
