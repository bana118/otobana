# Otobana（音華）

Spotify などで音楽を再生している間に起動して使う、Android 向けの音楽ビジュアライザーアプリです。

## 予定している機能

- 再生中の音楽に合わせて背景にビジュアライザーを描画する
- 再生中の曲名・再生位置のバー・音量スライダーを表示する
- 起動中は画面を常時オンにする
- キャラクターを音楽に合わせて踊らせる

## ビルド

```sh
./gradlew assembleDebug
```

## キャラクター

`dancer/` は three-vrm で VRM モデルを踊らせる Web ページです。
ビルド結果は `app/src/main/assets/dancer/` に出力され、アプリ内の WebView で表示します。

```sh
cd dancer
npm install
npm run build
```

VRM モデルは再配布が禁止されていることが多いため、リポジトリには含めていません。
アプリの設定シートの「VRMを読み込む」から端末内のファイルを選んで読み込みます。
