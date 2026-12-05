# Shifu (紙布)

Fabric の MOD と Bukkit / Paper のプラグインを同時に動かす Minecraft サーバー。

名前は「紙(Paper)」と「布(Fabric)」から。

Lithium や Carpet のような Fabric MOD と、WorldEdit や EssentialsX のような Bukkit
プラグインを、1 つのサーバーに入れて同時に使える。ゲームの中身は逆コンパイルした
vanilla そのままで、プラグインを入れていなければ処理順まで vanilla と同じになる。

## 状態

検証段階。Paper の正式版がある 44 の版(1.14〜26.3)に、版ごとのブランチがある。
Paper の無い 1.16、1.20.3、1.21.2、26.1 は対象にしていない。

| Minecraft | ブランチ | 試した Java | MOD の名前空間 |
|---|---|---|---|
| 26.1.1、26.1.2、26.2、26.3 | `ver/<版>`(26.2 は `main`) | 25 | mojmap(26.1 で難読化が無くなった) |
| 1.21.3〜1.21.11 の 9 版 | `ver/<版>` | 25 | intermediary |
| 1.14〜1.21.1 の 31 版 | `ver/<版>` | 22 | intermediary |

配布物は [Releases](https://github.com/TMCJapan/ShifuMC/releases) に、26.2、1.21.11、1.20.6、1.19.4、1.18.2 の
5 つの版の分を 1 つのリリースにまとめて置いている。ほかの版は、その版のブランチから自分でビルドする。

起動側(`shifu.jar`)は Java 21 向けに組んでいる。サーバーは `shifu.jar` を動かした Java で
動くので、古い版も Java 21 以上で動かす。

上の 5 つの版では、プラグイン無しの起動、MOD とプラグインを同時に入れた起動(MOD 95〜126 個)、
bot を参加させてプラグインの操作(AuthMe、HuskHomes、EssentialsX、WorldEdit など)を
通す検査を回している。44 の版すべてで、世界まわりの API を一通り呼ぶ試し用のプラグインを
本物の Paper と並べて回し、結果を比べている。版ごとの結果と、Paper と違う動きが残っている所は
[docs/STATUS.md](docs/STATUS.md)(各ブランチのもの)にある。

## 要るもの

* Java(上の表)
* 空のフォルダ 1 つ

Minecraft のサーバー本体は入っていない。初回の起動時に Mojang の公式 server.jar を
取ってきて、手元で組み立てる。

## 動かし方

Releases から、使う版の `shifu-<版>.jar`(起動側、約 100 KB)と `shifu-server-<版>.jar`
(サーバー本体、35〜55 MB)を落として、空のフォルダに置く。
`eula.txt` は自分で書く。Minecraft の EULA に同意したことになるので、中身を確かめてから。

```
java -jar shifu-26.2.jar nogui
```

起動側は、同じフォルダの `shifu-server*.jar` から自分の版のものを探して使う
(名前ではなく jar の中の版で見る)。見つからなければ Paper の公式ビルドを組み立てるので、
Shifu のイベント発火層が入らない(下の「設定」)。

初回は次の順で進む。数分かかる。

1. Mojang の公式 server.jar を落として、Shifu のサーバーを組み立てる
2. Fabric Loader とその依存を取ってくる
3. 1.21.11 以前は、MOD の名前(intermediary)とサーバーの名前(mojmap)を繋ぐ。
   Mojang のマッピングと Fabric の intermediary を落とし、サーバーの jar を intermediary に
   写したものを作る(1 分ほど)
4. vanilla に寄せる設定を書く(`spigot.yml` と、1.19 以降は `config/paper-world-defaults.yml`、
   1.18.2 は `paper.yml`)
5. サーバーを起動する

`Done (...)` が出たら `127.0.0.1:25565` で入れる。

初回に `versions/` `libraries/` `cache/` `.shifu/` `world/` `logs/` ができる。
`shifu-server-<版>.jar` を新しいものに入れ替えたら、起動側が中身のハッシュで見分けて
組み立て直す(`versions/<版>/paper-<版>.jar.from` に記録している)。消す必要はない。
同じ版の `shifu-server*.jar` が 2 つ以上あると、どれを使うか決めずに止まる。
`server-paperclip` に書いたサーバーの版と `minecraft-version` が違うときも、組み立てる前に止まる。

## 設定

`shifu.properties` が無ければ、初回の起動で次の内容で作る。書いていない鍵はこの既定値になる。

```
# 対象の Minecraft バージョン(既定は shifu.jar の版)
minecraft-version = 1.21.6

# Paper のビルド番号。latest でその時点の最新
paper-build = latest

# Shifu 自身のサーバー(paperclip 形式)。パスか URL
# 空なら同じフォルダの shifu-server*.jar から minecraft-version の版のものを使う。
# それも無ければ Paper 公式ビルドをそのまま組み立てる(イベント発火層は入らない)
server-paperclip =

# fabric-loader のバージョン
fabric-loader-version = 0.19.5

# Paper が vanilla から変えている挙動を、戻せる範囲で戻す
vanilla-parity = true

# 世界データの持ち方。vanilla は主世界の世界データを全ての世界で使う。
# per-world は Paper と同じく世界ごとに持つ
world-data = vanilla

# PlayerLoginEvent を出す段。vanilla は世界に入れる直前に出す。
# paper は PlayerLoginEvent に登録があるときだけ、Paper と同じくログインの段で出す
login-event = vanilla

# Bukkit が自分で登録するコマンド(help、reload、version、timings など)の名前。
# vanilla は bukkit: の付いた名前だけ。paper は Paper と同じく接頭辞なしでも登録する
bukkit-commands = vanilla

# Paper がプロキシを前提に login へ足している処理(名前の字の検査、同じ名前の人を切る、など)。
# vanilla は入れない。paper は Paper と同じく入れる
proxy-login = vanilla

# サーバー JVM に渡す引数。空白を含む引数は引用符で囲める
jvm-args = -Xmx2G
```

Windows のパスはバックスラッシュのまま書ける(`server-paperclip = C:\server\shifu-server.jar`)。

`server-paperclip` が空で、同じフォルダに版の合う `shifu-server*.jar` も無いと、Paper の公式ビルドが
組み上がる。この状態では Shifu のイベント発火層が入らないので、プラグインは動くが MOD との同居は
Shifu のものではなくなる。
`world-data`、`login-event`、`bukkit-commands` も効かない。

`vanilla-parity` は、Paper がエンティティの活性化範囲や湧き上限を vanilla から
変えている分を設定で戻す。Paper 公式ビルドを組み立てる使い方のための設定。
Shifu 自身のサーバーを使うときは効き目が無い。同じフォルダの `shifu-server*.jar` を使う普通の使い方も、
`server-paperclip` に指定したときも同じで、その設定を読む処理がサーバーに入っていない。
詳しくは [docs/VANILLA-PARITY.md](docs/VANILLA-PARITY.md)。

`world-data` は、ゲームルール、難易度、天気、時刻、ワールドボーダーなどの世界データの置き場を決める。
既定の `vanilla` では、ネザーとジ・エンドが主世界の `level.dat` を共有する。
vanilla のサーバーと同じ動きになる。
`per-world` では、ネザーとジ・エンドが `world/DIM-1/level.dat` と `world/DIM1/level.dat` に
自分の世界データを持つ。主世界は `world/level.dat` のまま。
データパックで足した次元は、どちらの設定でも主世界の世界データを使う。
`Bukkit.createWorld` で作った世界は、どちらの設定でも Paper と同じく自分の世界データを持つ。
`per-world` では、`/gamerule` と `/worldborder` も Paper と同じく実行した世界のものを変える。
`per-world` では、クライアントの画面から難易度を変える操作は Paper と同じく効かない。
`World` の PDC は、主世界の分はどちらの設定でも Paper と同じく `level.dat` に残る。
ネザーとジ・エンドの分は `per-world` のときだけ残る。

vanilla の世界で `world-data` を `per-world` に切り替えた最初の起動では、ネザーとジ・エンドは
主世界の `level.dat` を読んで世界データを引き継ぐ。Paper の移行と同じで、ジ・エンドの竜の戦いも続きになる。
次の起動からは `DIM-1` と `DIM1` の `level.dat` を読む。
`per-world` から `vanilla` に戻すと、ジ・エンドの竜の戦いは `per-world` に切り替える前の状態に戻る。
`per-world` の間の竜の戦いは `world/DIM1/level.dat` に残るが、`vanilla` では読まない。

Shifu 自身のサーバーを使うとき、Paper で作った世界のフォルダを置いて起動すると、起動側が
Shifu の並びへ移し、`world-data` を `per-world` に書き換える。
何をどこへ移したかと、書き換える前の `world-data` の値は `.shifu/world-import/` に残る。
Paper 公式ビルドを組み立てたときは、Paper の並びのまま読むので移さない。

`login-event` は、`PlayerLoginEvent` を出す段を決める。既定の `vanilla` では、BAN、ホワイトリスト、満員の判定と、
同じ UUID のプレイヤーの切断を vanilla が済ませたあと、プレイヤーを世界に入れる直前に出す。
`paper` にすると、`PlayerLoginEvent` に登録があるときだけ、Paper と同じくログインの段で、
vanilla の判定を結果の初期値にして出すようになっている。
このとき vanilla が `handleConfigurationFinished` で行う参加の処理の後半を発火層が代わりに行うので、
そこを狙う MOD の mixin は効かなくなる。

`proxy-login` は、Paper がプロキシ(BungeeCord / Velocity)を前提に login へ足している処理を入れるかを決める。
既定の `vanilla` では入れず、vanilla のサーバーと同じ動きになる。`paper` にすると、Paper と同じく次のようになる。
ここでの online-mode は、`server.properties` の `online-mode` か、Paper の設定のプロキシの online-mode。

- `spigot.yml` の `settings.bungeecord` が無効なのに、転送の形のホスト名で来た接続を切る("Unknown data in login hostname")
- online-mode でないときは、名前の字を確かめない。online-mode のときは、英数字と `_`、`.` の 16 字までかを確かめる
- online-mode のとき、同じ名前(大文字と小文字は区別しない)で UUID の違うプレイヤーが入っていれば切る
- online-mode でないとき、名前から UUID を Mojang に問い合わせない(オフラインの UUID を使う)

`bukkit-commands` は、Bukkit が自分で登録するコマンドの名前を決める。既定の `vanilla` では
`/bukkit:help` のように `bukkit:` の付いた名前だけで登録し、`/help` と `/reload` は vanilla のものになる。
プラグインを入れているときは、vanilla に無い名前(`/timings` など)を接頭辞なしでも足す。
プラグインが無いときは `bukkit:` の付いた名前も登録せず、コマンドは vanilla と同じになる。
Paper 独自の `/paper`、`/mspt`、`/plugins`、`/version` も、プラグインがあるときと `paper` のときだけ登録する。
プラグインが無いときは打てない。打ちたいときは `paper` にする。
vanilla にも `/version` があるので、`vanilla` では Paper の `version` を `/bukkit:version`、`/ver`、`/about` で打つ。
`paper` にすると Paper と同じく接頭辞なしでも登録し、`/help` と `/reload` は Bukkit のものになる。

HAProxy の PROXY protocol は、1.18.2 以降で Paper と同じ設定(`paper-global.yml` の
`proxies.proxy-protocol`、1.18.2 は `paper.yml` の `settings.proxy-protocol`)を読む。

## MOD とプラグイン

MOD は `mods/`、プラグインは `plugins/` に置く。どちらも普通の Fabric サーバー・
Paper サーバーと同じ置き方でよい。MOD はその版の Fabric 向けのものをそのまま使う。

ブロックやバイオームを足す MOD を入れると、Fabric のレジストリ同期が素のクライアントを
弾く(「This server requires Fabric Loader and Fabric API installed on your client!」)。
入れるなら、遊ぶ側も Fabric のクライアントにする。最適化系の MOD
(Lithium、FerriteCore、Krypton、C2ME など)だけなら素のクライアントで入れる。

Spigot 向けに書かれたプラグイン(NMS を Spigot の名前で呼ぶもの)は、1.20.6 以降は Paper が、
1.19.4 と 1.18.2 は Shifu が、読み込むときに名前を写す。

独自の packet を使う MOD は、Fabric のクライアントを繋いだ確認をしていない。

## 自分でビルドする

`sh tools/dist.sh --build` で `tools/build/dist/` に `shifu.jar` と `shifu-server.jar` が出る。
環境の用意は [CONTRIBUTING.md](CONTRIBUTING.md) と [docs/DEVELOPING.md](docs/DEVELOPING.md)。

## 仕組みと開発

| | |
|---|---|
| [CONTRIBUTING.md](CONTRIBUTING.md) | 開発に参加する。環境、守ること、PR の前に通すもの |
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | なぜこの作りなのか、層の分け方 |
| [docs/DEVELOPING.md](docs/DEVELOPING.md) | ビルドの回し方、追加の書き方、道具 |
| [docs/STATUS.md](docs/STATUS.md) | 測った数字 |
| [docs/VANILLA-PARITY.md](docs/VANILLA-PARITY.md) | vanilla との差と、戻している設定 |
| [docs/FOUNDATION-OPTIONS.md](docs/FOUNDATION-OPTIONS.md) | 土台の選択肢と、捨てた案の記録 |

## ライセンス

GPLv3。Paper (Bukkit / CraftBukkit / Spigot 由来) のライセンスを継承する。

Minecraft のバイナリは配布物に含まない。実行時に Mojang の公式 server.jar を取得して、
ユーザーのマシン上で合成する。Paper 由来のコードはサーバーの jar に入る(GPLv3)。
