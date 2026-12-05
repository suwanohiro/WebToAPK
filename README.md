# WebToAPK

指定した Web ページを全画面または通常表示で開く Android WebView APK を、
ブラウザから GitHub Actions にビルド依頼できるプロジェクトです。

## 主な構成

- `web-form/`: APK ビルド依頼用のブラウザフォーム
- `android/`: Kotlin / Gradle の Android テンプレート
- `scripts/apply_config.py`: アプリ名・パッケージ名・URL・アイコンを反映
- `.github/workflows/build.yml`: APK のビルドと Artifact アップロード

## APK をビルドする

1. リポジトリの **Actions** タブを開く。
2. **Build WebView APK** ワークフローを選択する。
3. `Run workflow` からアプリ名、パッケージ名、URL、フルスクリーン設定、表示方式、
   追加機能、必要ならアイコンを指定する。
4. 完了後、実行詳細の Artifacts から APK をダウンロードする。

ブラウザフォームからもビルドを開始できます。GitHub Pages を使う場合は、リポジトリの
**Settings → Pages** で `main` ブランチの `/(root)` を公開元に設定します。公開URLのルートにある
`index.html` が `/web-form/` へ転送するため、リポジトリの Pages URL を開くだけでフォームが表示されます。
フォームはPWA対応で、HTTPSで開くとインストール可能になり、フォーム本体はオフラインでも起動できます。
更新時は管理ページ上部のバージョンと `web-form/service-worker.js` のキャッシュ名を更新します。
Personal Access Token や GitHub API の応答は Service Worker のキャッシュ対象外です。Personal Access Token は
ブラウザに保存しないことを推奨します。
画像を選択した場合はそれを優先して WebP 圧縮し、Actions 上で Android 用 PNG に変換します。
選択がない場合はページ内の favicon をActionsで探し、フォームにもプレビューします。取得できない場合は既定アイコンを使います。
Android 8 以降では画像をアダプティブアイコンの表示領域に合わせます。透明部分の背景は青色になり、実際の輪郭は端末のランチャーによって異なります。

## 生成したアプリの操作と認証

- ビルド時に `webview`（アプリ内表示）または `chrome`（Chrome Custom Tabs で起動）を
  選択できます。WebView を選んだ APK には Chrome 互換モードのコードや依存関係を含めません。
  Google ログイン時の外部ブラウザへの案内やパスキー対応は WebView の基本機能として残ります。
- カメラ・マイク・位置情報はそれぞれ選択できます。無効にした機能の Android 権限と
  不要なコードは、最適化ビルドから除外されます。3つとも無効にすると基本機能のみの
  WebView をビルドできます。初期値はすべて無効なので、必要な機能だけ選択してください。
  Chrome 側のサイト権限は Chrome が管理し、これらの WebView 用設定には依存しません。
- 画面右上のメニューボタンからページの再読み込み、ブラウザで開く操作ができます。
  サイトが別ウィンドウを開いた場合は、メニューまたは戻る操作で閉じられます。
- WebView 内の HTTPS サイトがカメラ・マイク・位置情報を要求すると、要求元を表示して
  確認し、続けて必要な Android 権限を要求します。許可しない場合はサイトに渡しません。
  位置情報は端末側の位置情報設定にも依存します。
- Android WebView は Chrome と同じ Web API をすべて提供していません。Web NFC や
  Web Push 通知など Chrome 側の機能が必要な場合は、ビルド時に `chrome` を選択してください。
  この APK は Chrome で起動し、閉じると WebView に戻ります。WebView のメニューから次回以降の
  Chrome 起動を切り替えることもできます。ネイティブ NFC ブリッジや WebView の Web Push は未実装です。
  このモードはインストール済みの Google Chrome を Custom Tabs として開き、Chrome の
  Cookie・権限・対応 API を使用します。Chrome が無効または未インストールの場合は開けません。
  Chrome のツールバーが表示され、WebView のフルスクリーン設定は適用されません。
  WebView と Chrome のログイン状態は共有されないため、Chrome 側でログインしてください。
  利用できる API は Chrome と Android のバージョン、端末、サイトの HTTPS や権限設定に依存します。
  画面共有の `getDisplayMedia()` は [MDN の互換性情報](https://developer.mozilla.org/docs/Web/API/MediaDevices/getDisplayMedia#browser_compatibility)
  では Android 版 Chrome 自体が未対応のため、このモードでも使用できません。
- パスキーは対応する Android System WebView と資格情報プロバイダ、および HTTPS のサイトが必要です。
  サイトの所有者はログインドメインの `https://<ドメイン>/.well-known/assetlinks.json` に、
  生成した APK のパッケージ名と署名証明書の SHA-256 指紋を登録してください。
  `relation` には `delegate_permission/common.get_login_creds` を指定します。
  詳細は [Android の公式手順](https://developer.android.com/identity/credential-manager/prerequisites)
  を参照してください。WebView の条件付き UI（`mediation: "conditional"`）には対応していません。
  サイト側を設定できない場合は WebView 内のパスキーを保証できません。
- このワークフローはデバッグ署名 APK を生成します。GitHub Actions の実行ごとに署名鍵が
  変わる場合があるため、各 APK の指紋を Android SDK の
  `apksigner verify --print-certs <APK>` で確認してサイト側に登録する必要があります。
  継続的な配布には、別途管理された固定の署名鍵を使ったビルドが必要です。
- Google は WebView 内の OAuth ログインを許可していません。Google のログイン画面への
  遷移を検出するとブラウザを開く案内が表示されます。ブラウザでサイトを開き、ログインを
  最初からやり直してください。ブラウザでのリダイレクトはブラウザ内で完了します。
  ブラウザと WebView の Cookie やログイン状態は共有されないため、ログイン後も
  ブラウザでサイトを利用してください。自動検出されないログイン方式ではメニューの
  「ブラウザで開く」を利用してください。

Actions はコードを最適化した、デバッグ鍵で署名された APK を作成します。ローカルでビルドする場合は
`assembleOptimized` に `-PdisplayMode=webview` または `-PdisplayMode=chrome` と、
`-PenableCamera=true` のような設定を渡します。
省略時は WebView と3機能無効です。削減できる容量は選択した機能や依存関係により異なります。

## 必要な設定

ビルドは GitHub Actions 上で実行するため、ローカルへの Android Studio、
Android SDK、JDK のインストールは不要です。ワークフローを実行する前に、
リポジトリの **Settings → Actions → General** で Actions の実行が許可されて
いることを確認してください。

## 権限

GitHub Personal Access Token は Fine-grained PAT を使用し、対象リポジトリの
**Actions: read and write** 権限を付与してください。トークンを保存する設定を
有効にするとブラウザの localStorage に保存されます。共有端末では有効にしないで
ください。
