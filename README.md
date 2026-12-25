# Shifu (紙布)

Fabric の MOD と Bukkit / Paper のプラグインを同時に動かす Minecraft サーバー。

名前は「紙(Paper)」と「布(Fabric)」から。

Lithium や Carpet のような Fabric MOD と、CoreProtect や EssentialsX のような Bukkit
プラグインを、1 つのサーバーに入れて同時に使える。ゲームの中身は逆コンパイルした
vanilla そのままで、プラグインを入れていなければ処理順まで vanilla と一致する。

## 対応バージョン

検証段階。Paper の正式版がある 45 のバージョン(1.14〜26.4.1)を、1 つのブランチで管理している。
Paper の無い 1.16、1.20.3、1.21.2、26.1 は対象外。

| MCバージョン | 検証に使った Java | MOD の名前空間 |
|---|---|---|
| 26.1.1、26.1.2、26.2、26.3、26.4.1 | 25 | mojmap(26.1 で難読化が無くなった) |
| 1.21.3〜1.21.11 の 9 バージョン | 25 | intermediary |
| 1.14〜1.21.1 の 31 バージョン | 22 | intermediary |

使い方、設定、バージョンごとの結果は、以前のバージョンごとのブランチ `ver/<バージョン>` の次の文書にある。設定の項目と既定値はバージョンごとに違う。
`ver/<バージョン>` は 26.3 までで、更新は止めている。

| | |
|---|---|
| `README.md` | 使い方と設定 |
| `docs/ARCHITECTURE.md` | アーキテクチャと選定理由 |
| `docs/STATUS.md` | 検証結果、Paper と差異がある箇所 |
| `docs/VANILLA-PARITY.md` | vanilla との差 |
| `docs/FOUNDATION-OPTIONS.md` | 土台の選択肢と選定理由 |

例: [ver/26.3 の README](https://github.com/TMCJapan/ShifuMC/blob/ver/26.3/README.md)

PR は `main` に出す。

## 配布物

[Releases](https://github.com/TMCJapan/ShifuMC/releases) に、すべてのバージョンの分を 1 つのリリースにまとめて置いている。0.2.0 は 26.3 までの 44 バージョンで、26.4.1 はまだ無い。
使うバージョンの `shifu-<バージョン>.jar`(起動側)と `shifu-server-<バージョン>.jar`(サーバー本体)を落として、空のフォルダに置く。

```
java -jar shifu-<バージョン>.jar nogui
```

起動側(`shifu.jar`)は Java 21 向けにビルドしている。サーバーは `shifu.jar` を動かした Java で
動くので、古いバージョンでも Java 21 以上で動かす。

Minecraft のサーバー本体は入っていない。
初回の起動時に Mojang の公式 server.jar をDLして、ローカルで合成する。

## 構成

| | |
|---|---|
| `patches/` | vanilla と Paper に当てる rule。全バージョンで 1 つにまとめ、違うところは version range で分ける |
| `src/`、`shifu-bootstrap/`、`shifu-events/` | イベントの発火層、起動側などの Java のソース。違うところは同じく version range で分ける |
| `versions/<バージョン>/` | Paper の commit などの設定(`version.toml`)と、rule を当てる場所を記録した lock |
| `tools/shifu.py`、`tools/rules/` | rule を当てるツールと、その試験 |
| `tools/make/` | 作業ディレクトリの用意から jar までのスクリプト |

## ビルド

Windows の Git Bash でビルドする。Python 3.11 以上と、JDK 17、21、25 が要る。1.16.5 以前は JDK 8 も要る。

```
sh tools/make/build.sh <バージョン>
```

Paper の作業ディレクトリを作り(既定はリポジトリの親の `shifu-pw/<バージョン>`)、rule を当ててコンパイルし、jar を
`build/<バージョン>/dist` に置いて、空の場所で起動して Done まで見る。中間物も `build/<バージョン>/` に置く(git 管理外)。
JDK と Paper の clone 元は `tools/env.local.sh`(git 管理外)か環境変数で渡す。名前は `tools/make/env.sh` の頭にある。
段ごとの中身は `tools/make/build.sh` の頭に書いてある。
rule は `versions/<バージョン>/pretree.lock` と `anchors.lock` と照合して当て、合わなければ止まる。
`patches/access`、`narrow`、`shim`、`hand` を変えたときと、`required-members.txt` が変わって合わなくなったときは、
`SHIFU_VERSION=<バージョン> sh tools/make/relock.sh` で lock を作り直す。

`patches/` を書き換えたら、`python tools/shifu.py fmt` で書き方をそろえ、`python tools/shifu.py lint` で version range とコメントのパスの間違いを見る。

## CI とリリース

push と PR では、ツールの試験、rule の lint と整形、スクリプトの構文、全バージョンの起動側の jar を見る。
PR では、作業ディレクトリの作り方が違う 7 バージョンのサーバーもビルドして起動する。

リリースは Actions の「リリース」を手で始める。全バージョンをビルドして起動し、すべて通ると下書きのリリースに jar が載る。
本文を書いて公開するのは人がする。

## ライセンス

GPLv3。Paper (Bukkit / CraftBukkit / Spigot 由来) のライセンスを継承する。
