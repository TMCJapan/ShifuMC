# Shifu (紙布)

Fabric の MOD と Bukkit / Paper のプラグインを同時に動かす Minecraft サーバー。

名前は「紙(Paper)」と「布(Fabric)」から。

Lithium や Carpet のような Fabric MOD と、CoreProtect や EssentialsX のような Bukkit
プラグインを、1 つのサーバーに入れて同時に使える。ゲームの中身は逆コンパイルした
vanilla そのままで、プラグインを入れていなければ処理順まで vanilla と一致する。

## ブランチ

`main` には説明だけを置いている。コードはバージョンごとのブランチ `ver/<バージョン番号>` にある。

検証段階。Paper の正式版があるバージョンに、それぞれのブランチがある。
Paper の無い 1.16、1.20.3、1.21.2、26.1 は対象外。

| MCバージョン | 検証に使った Java | MOD の名前空間 |
|---|---|---|
| 26.1.1、26.1.2、26.2、26.3 | 25 | mojmap(26.1 で難読化が無くなった) |
| 1.21.3〜1.21.11 の 9 バージョン | 25 | intermediary |
| 1.14〜1.21.1 の 31 バージョン | 22 | intermediary |

使い方、設定、バージョンごとの結果は、各ブランチの次の文書にある。設定の項目と既定値はバージョンごとに違う。

| | |
|---|---|
| `README.md` | 使い方と設定 |
| `CONTRIBUTING.md` | 開発に参加する。環境、ルール |
| `docs/ARCHITECTURE.md` | 現在のアーキテクチャと選定理由 |
| `docs/DEVELOPING.md` | ビルド方法、ツール |
| `docs/STATUS.md` | 検証結果、Paper と差異がある箇所 |
| `docs/VANILLA-PARITY.md` | vanilla との差 |
| `docs/FOUNDATION-OPTIONS.md` | 土台の選択肢と選定理由 |

例: [ver/26.3 の README](https://github.com/TMCJapan/ShifuMC/blob/ver/26.3/README.md)

PR は対象のバージョンのブランチに出す。

## 配布物

[Releases](https://github.com/TMCJapan/ShifuMC/releases) に、すべてのバージョンの分を 1 つのリリースにまとめて置いている。
使うバージョンの `shifu-<バージョン>.jar`(起動側)と `shifu-server-<バージョン>.jar`(サーバー本体)を落として、空のフォルダに置く。

```
java -jar shifu-<バージョン>.jar nogui
```

起動側(`shifu.jar`)は Java 21 向けに組んでいる。サーバーは `shifu.jar` を動かした Java で
動くので、古いバージョンでも Java 21 以上で動かす。

Minecraft のサーバー本体は入っていない。
初回の起動時に Mojang の公式 server.jar をDLして、ローカルで合成する。

## ライセンス

GPLv3。Paper (Bukkit / CraftBukkit / Spigot 由来) のライセンスを継承する。
