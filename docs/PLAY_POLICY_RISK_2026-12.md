# Google Play 審査リスクの洗い出し（2026-12-10、v2.17.1 時点）

対象：`app/src/main/AndroidManifest.xml` の強い権限と、シェルコマンド・JavaScript 実行機能。
方針：権限ごとに「必要性・申告内容・却下リスク・代替案」を並べる。ポリシーは日付つきで改定されるため、
**提出前に下の出典ページを開き直して最新の文言を確認すること**（このメモの判断は 2026-12-10 時点の公開ヘルプに基づく）。

## まとめ（却下リスクの上位3件）

| 順位 | 対象 | リスク | 要点 |
|---|---|---|---|
| 1 | `ACCESS_BACKGROUND_LOCATION`（＋ `FOREGROUND_SERVICE_LOCATION`） | 高 | 「アプリの中核機能」でないと承認されない。自動化アプリの一機能（場所きっかけ）なので審査で問われやすい。Console 申告＋動画＋アプリ内の目立つ開示が必須。2027-01-27 からは精密位置の最小範囲ポリシーも加わる |
| 2 | `FOREGROUND_SERVICE_SPECIAL_USE`（`DeviceMonitorService`） | 高 | specialUse は他の種別に当てはまらない場合だけの例外枠。監視内容が多岐（充電・ヘッドホン・Wi-Fi・アプリ遷移など）で、「WorkManager や放送受信で足りるのでは」と差し戻されやすい。Console 申告＋機能ごとの動画が要る |
| 3 | シェルコマンド実行（`COMMAND_RUN`）／JavaScript 実行（`JS_RUN`） | 中〜高 | 「Device and Network Abuse」の対象。端末内でのユーザー作成スクリプトは原則許されるが、書き出し／読み込みで他人のスクリプトが入る経路があり、悪用の踏み台と見なされる余地がある。審査メモでの説明が要る |

次点：`SCHEDULE_EXACT_ALARM`（中）、`PACKAGE_USAGE_STATS`・通知リスナー（中、目立つ開示が要る）。

## 権限・機能ごとの評価

### ACCESS_BACKGROUND_LOCATION / ACCESS_FINE_LOCATION / FOREGROUND_SERVICE_LOCATION
- 必要性：場所きっかけ（`LOCATION`、到着・出発）と、日の出・日の入り（`SUN_EVENT`）・天気の座標取得。アプリを閉じていても到着・出発を判定するためにバックグラウンド位置が要る。
- 申告内容：Play Console「アプリのコンテンツ」→ 位置情報の権限（バックグラウンド）。宣言できる機能は1つだけ。「保存した場所への到着・出発で、利用者が設定した自動化を動かす」。30秒程度の動画で、①アプリ内の開示画面（"位置情報" と "バックグラウンド" を含む文言）②実行時の許可ダイアログ③アプリを閉じた状態で到着を検知して動作する様子、を見せる。
- 却下リスク：高。「位置が中核機能か」の判定が審査員次第。開示が設定の奥にある、`location` という語やバックグラウンドで使う旨が無い、戻るボタンで同意扱いになる、のいずれでも却下される。
- 代替案：
  1. 最初の提出版では場所きっかけを外し（バックグラウンド位置を manifest から削除）、前面での位置（日の出・天気）だけで出す。承認後に追加申請する。
  2. 残す場合は、場所きっかけを選んだ時だけ出す全画面の開示（同意／同意しないの2択）を用意する（画面は他セッションの担当）。
  3. 2027-01-27 からの精密位置の最小範囲ポリシー：一度きりの位置取得（日の出・天気）は粗い位置か Android の位置ボタンへ寄せ、精密位置の申告を準備する。

### FOREGROUND_SERVICE / FOREGROUND_SERVICE_SPECIAL_USE（DeviceMonitorService）
- 必要性：利用者がオンにした「端末の監視」中、充電・ヘッドホン・Wi-Fi・電池・場所・アプリ遷移・省電力・機内モード・おやすみモードの変化を即時に拾う。これらの多くは Android 8 以降、manifest 宣言の放送受信では受け取れない。
- 申告内容：Console「アプリのコンテンツ」→ フォアグラウンド サービス。機能の説明、遅延・中断した場合の利用者への影響（「充電を始めた瞬間に動くはずの自動化が数分〜数時間遅れる」）、機能ごとの動画リンク。manifest の `PROPERTY_SPECIAL_USE_FGS_SUBTYPE` も審査員が読む。
- 却下リスク：高。specialUse は他の種別に当てはまらない場合だけの例外枠で、審査が厳しい。監視項目が多すぎると「必要な間だけ」に見えない。
- 代替案：
  1. 位置は `location` 型、それ以外の多くは `connectedDevice` 型（ヘッドホン・Bluetooth）などへ分けられないか検討し、specialUse の説明範囲を狭める。
  2. 電池・充電・省電力のように数分の遅れが許されるものは WorkManager の定期確認（既存の `MonitorWorker`）へ寄せ、前面サービスは「即時性が要る自動化がある時だけ」起動する。
  3. 前面サービスの通知に「止める」操作を常に出す（ポリシーの「利用者が止められること」）。
  4. 場所は Geofence API（PlaceFences、v2.17.x 次版）で出入りを受け取るようになった。2027-01-27 から「ジオフェンス」は前面サービスの承認用途から外れるため、申告では場所を `location` 型の主用途として書かず、確認用の位置更新としてのみ説明するか、位置の前面サービス自体を外すことを検討する。

### SCHEDULE_EXACT_ALARM
- 必要性：時刻きっかけ・日の出／日の入りを指定時刻ちょうどに動かす。
- 申告内容：`SCHEDULE_EXACT_ALARM` は利用者が許可する方式で、Console 申告は不要（申告が要るのは `USE_EXACT_ALARM`）。Android 14 以降は新規インストールで既定オフのため、許可の案内が要る。
- 却下リスク：中。目覚まし・カレンダー以外の正確なアラームは Google が抑制方向。`USE_EXACT_ALARM` へ変えると目覚まし／カレンダー専用アプリでないため却下される。**`USE_EXACT_ALARM` は追加しないこと。**
- 代替案：許可が無い時は `setAndAllowWhileIdle`（数分のずれ）で動かし、画面で「ちょうどに動かすには許可を」と案内する（現状の作りを維持）。

### PACKAGE_USAGE_STATS（アプリを開いたら）
- 必要性：「アプリを開いたら」きっかけで前面のアプリを判定する。Accessibility を使わない方式で、ポリシー上はこちらの方が安全。
- 申告内容：Console 申告は不要（特別なアクセスで利用者が設定画面から許可）。データセーフティで「アプリの操作履歴（アプリの利用状況）」を端末内処理として申告する。
- 却下リスク：中。設定画面へ飛ばす前にアプリ内で目的を説明していないと、ユーザーデータポリシー（目立つ開示）違反とされうる。
- 代替案：きっかけ選択時に「どのアプリを開いたかを端末内で確認するため」と説明してから設定画面へ送る。
- 注意：Accessibility API は使っていない。今後も自動化目的で使わない（Accessibility は別の厳しい申告が要る）。

### 通知リスナー（BIND_NOTIFICATION_LISTENER_SERVICE）
- 必要性：「通知が来たら」きっかけで送信元・タイトル・本文を照合する。
- 申告内容：Console 申告は不要。データセーフティで「メッセージ（その他のアプリ内メッセージ）」等を端末内処理・非送信として申告。プライバシーポリシーに明記済み。
- 却下リスク：中。通知の中身は機微情報。v2.17.x 以降、通知きっかけの自動化が無ければ本文を読まずに抜けるよう改めた（`Receivers.kt` の `KikkakeNotificationListener`）。
- 代替案：きっかけ選択時の説明を必ず挟む。通知本文を外部（Web に送る・AI に聞く）へ渡す変数がある場合はプライバシーポリシーとデータセーフティで送信ありと申告する。

### READ_CALENDAR / WRITE_CALENDAR
- 必要性：READ＝「今日のおすすめ」（任意・既定オフ）の予定判定。WRITE＝「予定を追加」アクション。
- 申告内容：Console 申告は不要。データセーフティで「カレンダーの予定」を端末内処理として申告。
- 却下リスク：低〜中。機能を使う時だけ実行時に許可を求めていれば問題になりにくい。
- 代替案：WRITE は `Intent.ACTION_INSERT`（カレンダーアプリに追加画面を開かせる）へ置き換えれば権限そのものを外せる。ただし裏で自動追加できなくなる。

### SET_WALLPAPER
- 必要性：壁紙を変えるアクション。通常権限（インストール時に付与）で、申告不要。リスク低。

### WRITE_SETTINGS
- 必要性：明るさ・画面消灯時間を変えるアクション。利用者が設定画面で許可する特別なアクセス。
- 申告内容：不要。却下リスク：低（目的の説明があれば）。代替案：不要。

### ACCESS_NOTIFICATION_POLICY・MODIFY_AUDIO_SETTINGS・VIBRATE・BLUETOOTH_CONNECT・NFC・ACCESS_WIFI_STATE・ACCESS_NETWORK_STATE・RECEIVE_BOOT_COMPLETED・INTERNET・POST_NOTIFICATIONS
- いずれもコード上で使っている（おやすみモード、音量、振動、Bluetooth きっかけ、NFC きっかけ、Wi-Fi きっかけ、再起動後の再予約、天気・AI・Web、通知）。申告不要。リスク低。
- `<queries>` は LAUNCHER と TTS に限定しており、`QUERY_ALL_PACKAGES` は使っていない（申告不要）。

### シェルコマンド実行（COMMAND_RUN）・JavaScript 実行（JS_RUN）
- 実装：`/system/bin/sh -c`（アプリの権限の範囲内、15秒で打ち切り、出力1,000字）と、Rhino の解釈モード（2秒の命令数制限、Android API への橋渡しなし、`print` のみ）。どちらも利用者が入力した文字列を端末内で動かし、外部からコードを取得しない。
- 関係するポリシー：Device and Network Abuse（実行時に読み込む解釈言語は Play ポリシー違反を可能にしてはならない／Google Play 外から実行コードを取得しない）、Malware。
- 却下リスク：中〜高。
  - Rhino は Android API に触れないため、「インタプリタ内で間接的にしか API に触れない」例外に近い。
  - シェルはアプリ権限内とはいえ任意コマンドで、`exportJson`/`importJson` の書き出し・読み込みで他人のコマンドが入る経路がある（読み込み時は無効化され、書き出し時に「コマンド・スクリプト」を含む旨を警告する作りにはなっている）。審査員が「任意コード実行の踏み台」と見なす余地がある。
- 申告・説明：審査メモ（App access / リリースノート）に「上級者向け、利用者が自分で入力したものだけを端末内で実行。外部から取得しない。読み込んだ自動化は無効の状態で入る」と書く。
- 代替案：
  1. 最初の提出版ではシェル実行を外す（または開発者向け設定の奥へ隠す）。JS 実行は残す。
  2. 読み込んだ自動化にコマンド・スクリプトが含まれる場合、有効化の前に中身を全文表示して確認を求める。
  3. Web に送る・URL の内容をそのままコマンドへ渡す変数展開を禁じる（外部からのコード注入経路を断つ）。

## 削った権限
- 2026-12-10 時点で、manifest の権限はすべてコードから参照されており、未使用で外せるものは無かった（Wi-Fi 周りは別セッションが作業中のため触っていない）。

## プライバシーポリシーとの突き合わせ（docs/policy/index.html）
2026-12-10 に次のずれを直した：
- Wi-Fi 名・Bluetooth 機器・NFC タグの識別子・選んだアプリ一覧を端末内で扱う旨が無かった → 追記。
- シェルコマンド・JavaScript 実行（端末内で動き、利用者のコマンドが通信する場合がある）の記載が無かった → 追記。
- 読めなかった設定を復旧用に端末内へ退避すること（v2.17.x の保全処理）→ 追記。
- データの削除方法（アンインストール・アプリのデータ消去、バックアップ側の扱い）が無かった → 追記。

## 提出前チェック（このメモから）
- [ ] 位置（バックグラウンド）申告と動画、アプリ内の目立つ開示画面
- [ ] 前面サービス（specialUse・location・shortService）申告と機能ごとの動画。shortService は MacroRunService（時刻・ジオフェンスの知らせから自動化をその場で実行、約3分）。遅延時の影響は「決めた時刻・場所に着いた時の自動化が数分〜数時間遅れる」
- [ ] データセーフティ：位置・アプリの利用状況・通知内容・カレンダー・Wi-Fi 名を「収集（端末内処理）」「送信：天気（おおよその位置）／Gemini API（質問文）／Web に送る（利用者指定）」で申告
- [ ] 審査メモにシェル・JS 実行の説明
- [ ] `USE_EXACT_ALARM` を追加していないこと

## 出典（2026-12-10 確認）
- [Permissions and APIs that Access Sensitive Information](https://support.google.com/googleplay/android-developer/answer/16558241)
- [Understanding location in the background permissions](https://support.google.com/googleplay/android-developer/answer/9799150?hl=en)
- [Minimum Scope: Foreground Location Access and the Location Button](https://support.google.com/googleplay/android-developer/answer/17033915?hl=en)
- [Policy announcement: October 29, 2026](https://support.google.com/googleplay/android-developer/answer/18100766?hl=en)
- [User Data](https://support.google.com/googleplay/android-developer/answer/10144311?hl=en)／[Best practices for prominent disclosure and consent](https://support.google.com/googleplay/android-developer/answer/11150561?hl=en)
- [Understanding foreground service and full-screen intent requirements](https://support.google.com/googleplay/android-developer/answer/13392821?hl=en)／[Foreground service types](https://developer.android.com/develop/background-work/services/fgs/service-types)
- [Device and Network Abuse](https://support.google.com/googleplay/android-developer/answer/16559646?hl=en)
- [Schedule alarms](https://developer.android.com/develop/background-work/services/alarms)／[Schedule exact alarms are denied by default](https://developer.android.com/about/versions/14/changes/schedule-exact-alarms)
