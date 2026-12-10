# きっかけ (Kikkake)

**きっかけを置くだけで、スマホが動く。**

自動化アプリをもっと簡単に。①きっかけ → ②やること → ③条件（任意）を、色分けされたブロックから選ぶ3ステップで、誰でも自動化が作れるAndroidアプリです。

- きっかけ7種：時刻／電池が少ない／Wi-Fi／充電開始／ケーブルを抜いたら／ヘッドホン／アプリを開いたら
- やること16種：通知・声で知らせる・音・おやすみモード・ライト・明るさ など
- 自動化の判定は端末内で行います。天気・Gemini API・Web リクエストを選んだ場合の外部通信と、Android のバックアップについては [プライバシーポリシー](docs/policy/index.html) を参照してください。

## 開発

- パッケージ: com.taigashinohara.kikkake
- ビルド: `./gradlew assembleDebug`（Gradle 8.9 / JDK 21 / Android SDK 35-36）
- 仕様: docs/SPEC.md ／ アート方針: docs/ART_DIRECTION.md ／ UIカタログ: docs/UI_CATALOG.md

## 署名

- 専用鍵（kikkake のみで使用）。Google Play App Signing を使い、この鍵はアップロード鍵として扱う。
- 証明書 SHA-256：`6f8a01f39c5696c348a2773c6bb00d4fa4e69fb09ce0516c8a1d9a1b0ac08278`（`app/build.gradle.kts` で照合し、違えばビルドを止める）
- 保管：1Password `Developer` 保管庫「kikkake / Android署名 / 現役」（鍵ファイル・パスワード・別名・指紋）
- 手元の置き場：`.local/kikkake.keystore` と `.local/signing.properties`（Git対象外）。無ければビルドは止まる（CI の単体テストのみ鍵なしで動く）
- 別のマシンでは、1Password の項目から上の2ファイルを戻す（`op read "op://Developer/<項目ID>/keystore" --out-file .local/kikkake.keystore` など）

## ライセンス

MIT License
