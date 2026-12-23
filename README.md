# Shifu (紙布)

Fabric の MOD と Bukkit / Paper のプラグインを同時に動かす Minecraft サーバー。

名前は「紙(Paper)」と「布(Fabric)」から。

Lithium や Carpet のような Fabric MOD と、WorldEdit や EssentialsX のような Bukkit
プラグインを、1 つのサーバーに入れて同時に使える。ゲームの中身は逆コンパイルした
vanilla そのままで、プラグインを入れていなければ処理順まで vanilla と同じになる。

## ブランチ

`main` には説明だけを置いている。コードは版ごとのブランチ `ver/<版>` にある。

検証段階。Paper の正式版がある 44 の版(1.14〜26.3)に、版ごとのブランチがある。
Paper の無い 1.16、1.20.3、1.21.2、26.1 は対象にしていない。

| Minecraft | ブランチ | 試した Java | MOD の名前空間 |
|---|---|---|---|
| 26.1.1、26.1.2、26.2、26.3 | `ver/<版>` | 25 | mojmap(26.1 で難読化が無くなった) |
| 1.21.3〜1.21.11 の 9 版 | `ver/<版>` | 25 | intermediary |
| 1.14〜1.21.1 の 31 版 | `ver/<版>` | 22 | intermediary |

動かし方、設定、版ごとの結果は、各ブランチの次の文書にある。設定の項目と既定値は版によって違う。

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

PR は対象の版のブランチに出す。

## 配布物

[Releases](https://github.com/TMCJapan/ShifuMC/releases) に、44 バージョンすべての分を 1 つのリリースにまとめて置いている。
使う版の `shifu-<版>.jar`(起動側)と `shifu-server-<版>.jar`(サーバー本体)を落として、空のフォルダに置く。

```
java -jar shifu-<版>.jar nogui
```

起動側(`shifu.jar`)は Java 21 向けに組んでいる。サーバーは `shifu.jar` を動かした Java で
動くので、古い版も Java 21 以上で動かす。

Minecraft のサーバー本体は入っていない。初回の起動時に Mojang の公式 server.jar を
取ってきて、手元で組み立てる。

## unify で組む

`unify` ブランチだけで、1 つの版のサーバーの jar を組める。今は 26.4.1、26.3、1.21.1、1.16.5 で試した。
26.4.1 には `ver/<版>` のブランチも配布物も無い。

```
sh tools/make/build.sh <版>
```

Paper の作業場を作り(既定はリポジトリの親の `shifu-pw/<版>`)、規則を当ててコンパイルし、jar を
`build/<版>/dist` に置いて、空の場所で起動して Done まで見る。中間物も `build/<版>/` に置く(git 管理外)。
JDK と Paper の clone 元は `tools/env.local.sh`(git 管理外)か環境変数で渡す。名前は `tools/make/env.sh` の頭にある。
段ごとの中身は `tools/make/build.sh` の頭に書いてある。
規則は `versions/<版>/pretree.lock` と `anchors.lock` と照合して当て、合わなければ止まる。
`required-members.txt` が変わって合わなくなったときは、`SHIFU_VERSION=<版> sh tools/make/relock.sh` で lock を作り直す。

`patches/` を書き換えたら、`python tools/shifu.py fmt` で書き方をそろえ、`python tools/shifu.py lint` で version range とコメントのパスの間違いを見る。

## ライセンス

GPLv3。Paper (Bukkit / CraftBukkit / Spigot 由来) のライセンスを継承する。

Minecraft のバイナリは配布物に含まない。実行時に Mojang の公式 server.jar を取得して、
ユーザーのマシン上で合成する。Paper 由来のコードはサーバーの jar に入る(GPLv3)。
