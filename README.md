# Otobana（音華）

Spotify などで音楽を再生している間に起動して使う、Android 向けの音楽ビジュアライザーアプリです。

## 予定している機能

- 再生中の音楽に合わせて背景にビジュアライザーを描画する
- 再生中の曲名・再生位置のバー・音量スライダーを表示する
- 起動中は画面を常時オンにする
- （できれば）ちびキャラを音楽に合わせて踊らせる

## ビルド

```sh
./gradlew assembleDebug
```

## キャラクター

`stage/` は three.js で MMD モデル（PMX / PMD）を表示する Web ページです。
ビルド結果は `app/src/main/assets/stage/` に出力され、アプリ内の WebView で表示します。

```sh
cd stage
npm install
npm run build
```

モデルとモーション（VMD）は再配布が禁止されていることが多いため、リポジトリには含めていません。
アプリの設定シートの「zipを読み込む」から、配布されている zip をそのまま選んで読み込みます。

- モデルの zip に衣装違いが入っていれば、設定シートで切り替えられます。
- モーションは曲の再生位置に合わせて動くため、そのモーションが作られた曲を再生すると歌や踊りが合います。
  ほかの曲では、モーションの長さで繰り返します。

### 使用している素材

いずれもリポジトリには含めていないため、配布ページの規約を確認したうえでダウンロードしてください。

- モデル：けみか式SDミク_Ver2.01
  - https://3d-arts.misanyan.jp/articles/1700
  - https://seiga.nicovideo.jp/seiga/im3734086
  - https://bowlroll.net/file/31321
- モーション：初音ミク - 深海少女 / MMD FIRST TAKE【モーション配布】
  - https://www.nicovideo.jp/watch/sm39831890
  - https://bowlroll.net/file/269124
