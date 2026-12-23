# Shifu (紙布)

Fabric の MOD と Bukkit / Paper のプラグインを同時に動かす Minecraft サーバー。

名前は「紙(Paper)」と「布(Fabric)」から。

Lithium や Carpet のような Fabric MOD と、WorldEdit や EssentialsX のような Bukkit
プラグインを、1 つのサーバーに入れて同時に使える。ゲームの中身は逆コンパイルした
vanilla そのままで、プラグインを入れていなければ処理順まで vanilla と同じになる。

## ブランチ

`main` には説明だけを置いている。コードはバージョンごとのブランチ `ver/<バージョン>` にある。

検証段階。Paper の正式版がある 44 のバージョン(1.14〜26.3)に、バージョンごとのブランチがある。
Paper の無い 1.16、1.20.3、1.21.2、26.1 は対象にしていない。

| Minecraft | ブランチ | 試した Java | MOD の名前空間 |
|---|---|---|---|
| 26.1.1、26.1.2、26.2、26.3 | `ver/<バージョン>` | 25 | mojmap(26.1 で難読化が無くなった) |
| 1.21.3〜1.21.11 の 9 バージョン | `ver/<バージョン>` | 25 | intermediary |
| 1.14〜1.21.1 の 31 バージョン | `ver/<バージョン>` | 22 | intermediary |

動かし方、設定、バージョンごとの結果は、各ブランチの次の文書にある。設定の項目と既定値はバージョンによって違う。

| | |
|---|---|
| `README.md` | 動かし方と設定 |
| `CONTRIBUTING.md` | 開発に参加する。環境、守ること、PR の前に通すもの |
| `docs/ARCHITECTURE.md` | なぜこの作りなのか、層の分け方 |
| `docs/DEVELOPING.md` | ビルドの回し方、追加の書き方、道具 |
| `docs/STATUS.md` | 測った数字と、Paper と違う動きが残っている所 |
| `docs/VANILLA-PARITY.md` | vanilla との差と、戻している設定 |
| `docs/FOUNDATION-OPTIONS.md` | 土台の選択肢と、捨てた案の記録 |

例: [ver/26.3 の README](https://github.com/TMCJapan/ShifuMC/blob/ver/26.3/README.md)

PR は対象のバージョンのブランチに出す。

## 配布物

[Releases](https://github.com/TMCJapan/ShifuMC/releases) に、44 バージョンすべての分を 1 つのリリースにまとめて置いている。
使うバージョンの `shifu-<バージョン>.jar`(起動側)と `shifu-server-<バージョン>.jar`(サーバー本体)を落として、空のフォルダに置く。

```
java -jar shifu-<バージョン>.jar nogui
```

起動側(`shifu.jar`)は Java 21 向けに組んでいる。サーバーは `shifu.jar` を動かした Java で
動くので、古いバージョンも Java 21 以上で動かす。

Minecraft のサーバー本体は入っていない。初回の起動時に Mojang の公式 server.jar を
取ってきて、手元で組み立てる。

## unify で組む

`unify` ブランチだけで、1 つのバージョンのサーバーの jar を組める。今は 26.4.1、26.3、1.21.1、1.16.5 で試した。
26.4.1 には `ver/<バージョン>` のブランチも配布物も無い。

```
sh tools/make/build.sh <バージョン>
```

Paper の作業場を作り(既定はリポジトリの親の `shifu-pw/<バージョン>`)、rule を当ててコンパイルし、jar を
`build/<バージョン>/dist` に置いて、空の場所で起動して Done まで見る。中間物も `build/<バージョン>/` に置く(git 管理外)。
JDK と Paper の clone 元は `tools/env.local.sh`(git 管理外)か環境変数で渡す。名前は `tools/make/env.sh` の頭にある。
段ごとの中身は `tools/make/build.sh` の頭に書いてある。
rule は `versions/<バージョン>/pretree.lock` と `anchors.lock` と照合して当て、合わなければ止まる。
`required-members.txt` が変わって合わなくなったときは、`SHIFU_VERSION=<バージョン> sh tools/make/relock.sh` で lock を作り直す。

`patches/` を書き換えたら、`python tools/shifu.py fmt` で書き方をそろえ、`python tools/shifu.py lint` で version range とコメントのパスの間違いを見る。

## ライセンス

GPLv3。Paper (Bukkit / CraftBukkit / Spigot 由来) のライセンスを継承する。

Minecraft のバイナリは配布物に含まない。実行時に Mojang の公式 server.jar を取得して、
ユーザーのマシン上で合成する。Paper 由来のコードはサーバーの jar に入る(GPLv3)。
