# 現状(ver/26.1.2)

2026-09-04 時点。構成は [ARCHITECTURE.md](ARCHITECTURE.md)、開発の手順は
[DEVELOPING.md](DEVELOPING.md)。

<!-- paper-compare-2026-12-01 -->
## 26.1.2 と本物の Paper の比べ(2026-12-02)

世界まわりの API を一通り呼ぶ試し用のプラグイン(54 段。プレイヤーは入らない)を、Shifu と本物の Paper 26.1.2 で
同じ世界から回して、段ごとの値を比べた。終わりの集計は Paper が ok=54 bad=0、Shifu が ok=53 bad=1。spawn の段が Shifu だけ失敗した。levelDat の段が Paper「false false true false」、Shifu「false false true true」。

ソースから数えたイベントの型は、Paper が出す 378 種のうち Shifu が出すのが 377 種。`PaperInventoryMoveItemEvent` は Paper の内部の型で、`InventoryMoveItemEvent` としては出している。

### Paper と違う動きが残っている所

- 巣を出るハチの湧きを `CreatureSpawnEvent` で取り消すと、vanilla が先に足した蜂蜜は戻すが、鳴らした音と game event は戻らない。Paper はハチを湧かせてから蜂蜜を足し、取り消されたら何もしない。
- `save-all` のときの WorldSaveEvent の世界の順。Shifu は vanilla が世界を持つ順のままで、ネザーとジ・エンドの順は起動ごとに変わりうる。Paper は主世界、ネザー、ジ・エンドの順。保存の順は tick の順と同じものなので、変えていない。
- `World.spawnEntity` の直後に `Bukkit.getEntity(UUID)` が null を返すことがある。出る回と出ない回がある。直していない。
- `PlayerLoginEvent` を出す段。Paper はログインの段(成功のパケットの前)で出す。Shifu は既定(`login-event = vanilla`)では vanilla がプレイヤーを作ったあとに出すので、断ったときも成功のパケットを先に送る。理由はクライアントへ届くが、画面の見出しが違う。`shifu.properties` の `login-event = paper` で Paper と同じ段に移る。
- `login-event = paper` のとき、ホワイトリストで切る文は vanilla の文(翻訳の鍵)のまま。Paper は `spigot.yml` の `messages` の文を送る。同じ UUID の人がすでに入っているときも、Paper と同じく `PlayerLoginEvent` をログインの段で出し、その人を切るのは出したあと。このとき参加するプレイヤーは vanilla が作り直すので、イベントの `Player` は参加したプレイヤーと別のものになる(Paper は同じもの)。
- `world/datapacks/bukkit` は、プラグインが `UnsafeValues.loadAdvancement` で進捗を書くときに作る。Paper は起動のたびに作る。起動で作ると、プラグインが無いときの世界の `level.dat` が vanilla と変わるため。
- HAProxy の PROXY protocol は、設定を待ち受けの開始後に読む。起動の途中、設定を読む前に来た接続には効かない。Unix domain socket には対応していない。
- `save-all` の直後に世界を閉じて開き直すと、書き込みが終わる前に読むことがあり、スポーンの位置が保存した値になる回とならない回がある。Paper も同じ道を通り、結果は決まらない。
- プレイヤーのいない世界でも、行商人の湧きの時計が進む。vanilla と同じ。Paper は湧きの処理をプレイヤーのいる世界だけで回す。試しでは、作った世界を 1300 tick 進めて閉じると Shifu は `wandering_trader.dat` を書き、Paper は書かなかった。
- `/version`。既定の `bukkit-commands = vanilla` では、プラグインがあっても `/version` は vanilla のもの。Paper 独自の `version` は `/bukkit:version`、`/ver`、`/about` で打つ。`bukkit-commands = paper` で Paper と同じく `/version` も Paper のものになる。
- Paper 独自の `/paper` と `/mspt`。既定の `bukkit-commands = vanilla` でプラグインが無いときは打てず、クライアントへ送る木にも入らない。木を vanilla と同じにするため。プラグインがあるときと `bukkit-commands = paper` のときは、Paper と同じ名前で打てる。
- 既定の `bukkit-commands = vanilla` で、プラグインの jar があっても読めたプラグインが 1 つも無いとき、brigadier で書いた Paper 独自の `/version` と `/plugins` は起動のあとで外すが、起動で読んだデータパックの関数からは使える。vanilla ではこれらのコマンドを使う関数は読み込めない。Paper は外さない。データパックを読み直すと vanilla と同じになる。
- Bukkit が自分で登録するコマンド(`help`、`timings`、`bukkit:reload`)。Shifu は既定(`bukkit-commands = vanilla`)では `bukkit:` の付いた名前だけで登録し、`/help` は vanilla のもの。プラグインがあるときは `/timings` を接頭辞なしでも足す。プラグインが無いときは `bukkit:` の付いた名前もクライアントへ送る木に入れず、木は vanilla と同じ。`shifu.properties` の `bukkit-commands = paper` で Paper と同じ登録になり、vanilla の `/help` を打つ名前は無くなる。
- 起動時のネザーとジ・エンドの `WorldInitEvent` は、全部の世界を作ったあとに主世界、ネザー、ジ・エンドの順で出す。Paper は世界を作るたびに出す。vanilla が世界を作る順は起動ごとに変わるため。出すあいだ、まだ出していない世界は `getWorld` と `getWorlds()` に出ない。`MinecraftServer` の世界の一覧には、その時点で全部の世界が入っている。主世界の `WorldInitEvent` の時点では、ワールドボーダーの最大の大きさがまだ入っていない。

試していない所: `PlayerFailMoveEvent` を受けるプラグイン、`world-data = per-world` の行商人の値の置き場(回したのは 26.3)、`PlayerLoginEvent` で断ったときにクライアントへ届くパケット(1.20.2 以降は試しの道具が設定の段を通れない)、実クライアントでの確認。
<!-- /paper-compare-2026-12-01 -->

## できていること

vanilla の NMS は素でコンパイルが通る。Paper の `patches/sources` を 1 つも当てない状態で
`paper-server/src/minecraft/java` はエラー 0。足りないものを要求するのはアダプタ層だけ。

shim(追加だけのパッチ)が生成できる。アダプタ層が要求するメンバーの宣言だけを
Paper のパッチから抜き出して、型の本体の末尾に足す。既存の行は触らない。

イベント発火層が動く。差し込みは行番号ではなくアンカー(その位置の行そのもの)で指定し、
見つからない・複数あるときは失敗させる。

MOD とプラグインが同じサーバーで同時に動き、プレイヤーの経路も通る。

## 数字

追加の数はリポジトリの規則ファイルを数えたもの。それ以外は測った日付を付けた。

| | 件数 |
|---|---|
| 素の vanilla に対するコンパイルエラー | 1703 → 0 |
| 起動 | `Done (0.639s)!`(エラー・例外 0) |
| 生成した宣言(`patches/shim`) | 238 メンバー / 104 ファイル |
| 自前で書いた追加(`patches/hand`) | 265 メンバー / 88 ファイル |
| 可視性を広げた宣言(`patches/access`) | 21 件 / 16 ファイル |
| Bukkit 層の配線(`patches/wire`) | 70 箇所 / 37 ファイル |
| 無名クラスへの差し込み(`patches/anon`) | 7 箇所 / 5 ファイル |
| 逆コンパイルの取りこぼしを戻した行(`patches/decompile`) | 60 件 / 43 ファイル |
| 式の末尾に足した発火(`patches/expr`) | 1 件 |
| アダプタ層の書き換え(`patches/adapter`) | 61 件 / 40 ファイル |
| 差し込んだ発火 | 866 箇所 / 354 ファイル(規則 559 件。うち 53 件は生成) |
| 発火層(`src/event`) | 10 ファイル 9012 行 |
| 発火しても一部効かないもの | 97 種 |
| 入れられなかった発火 | 2 件(どちらもブロックキャプチャが前提) |
| 世界生成の一致 | vanilla 同士のばらつき(22〜23 チャンク)の中に収まる |
| 1200 tick 走らせた世界の一致 | vanilla 同士 17 チャンク、それを引いた Shifu との差は 2 |
| 公式の局所変数が公式の番号に座っていないメソッド | 182 → 21 |

vanilla の行を書き換えてよいのは 4 種類で、`tools/verify_additive.py` が closure の最後に形を確かめる(2026-09-23 は形に収まらないものが 29 件残っていて、closure はそこで止まる)。
内訳は [ARCHITECTURE.md](ARCHITECTURE.md) の「vanilla の行に触っている 4 か所」。

## プレイヤー経路(実測、2026-09-03)

`sh tools/player-events.sh` で bot を繋いで通した。届いたもの:

| イベント | 確かめたこと |
|---|---|
| `PlayerJoinEvent` / `PlayerQuitEvent` | 届く |
| `PlayerTeleportEvent` | `PLUGIN`(`Player.teleport`)と `COMMAND`(`/tp`)で届く |
| `PlayerMoveEvent` | 届く。取り消すと bot に戻すテレポートが届く |
| `AsyncChatEvent` | 届く(同期)。`message()` の差し替えが送信に反映される |
| `PlayerDropItemEvent` | 届く |
| `InventoryClickEvent` | 届く(`LEFT` / `PICKUP_ALL`、raw slot 36) |
| `BlockExplodeEvent` | `World.createExplosion` で届く |
| `EntityExplodeEvent` | 発生源がプレイヤーのもの、TNT のもの(`ExplosionPrimeEvent` も)で届く |
| `PlayerDeathEvent` | 届く。`deathMessage()` の差し替えが死亡画面と告知に反映される |
| `PlayerRespawnEvent` | 届く。`setRespawnLocation` が反映される |
| リスポーン後の `Player` | 死ぬ前と同じオブジェクト(`Bukkit.getPlayer(uuid) == 前の参照`) |
| `AsyncPlayerPreLoginEvent` / `PlayerPreLoginEvent` / `PlayerLoginEvent` | 届く(async は別スレッド、他はサーバースレッド) |
| `PlayerInteractEvent` | ブロックの右クリック(`RIGHT_CLICK_BLOCK`)と左クリックで届く |
| `BlockBreakEvent` | クリエイティブの即時破壊で届く |
| `BlockGrowEvent` | 蔓と小麦の生長で届く(1 回の走行で 6934 件)。取り消すと 1 tick 後に元の状態に戻る |
| `BlockSpreadEvent` | 届く(2876 件) |
| `EntityChangeBlockEvent` | 届く(75 件) |
| `PlayerToggleFlightEvent` | 届く。取り消すと `flying` は false のまま。2 回目(許可)で true |
| `PlayerGameModeChangeEvent` | `/gamemode` で `COMMAND`、`Player.setGameMode` で `PLUGIN` |
| `TNTPrimeEvent` | レッドストーンブロックで点火して `REDSTONE` |
| `PlayerItemConsumeEvent` | パンを食べ終えて届く(`hand=HAND`) |
| プラグインメッセージ | クライアントの名乗り(`minecraft:brand`)が `Player.getClientBrandName()` に入る |
| `FoodLevelChangeEvent` | 食べ終えて届く(`getItem()` は `BREAD`) |
| `WorldBorderBoundsChangeEvent` | `WorldBorder.setSize` で届く。取り消すと大きさが変わらない |
| `WorldGameRuleChangeEvent` | API と `/gamerule` の両方で届く |
| `TimeSkipEvent` | `/time set` で届く(`COMMAND`) |

サーバー側のエラー・例外は 0。`stop` のあと JVM は保存の直後に exit 0 で終わる。

## 実際のプラグイン(実測、2026-09-03)

`sh tools/real-plugins.sh` で 5 つのプラグイン(WorldEdit 7.4.5、EssentialsX 2.22.0、
LuckPerms 5.5.71、Vault 1.7.3、ProtocolLib 5.5.0)を入れ、bot を繋いでコマンドを叩かせた。

| 確かめたこと | 結果 |
|---|---|
| 読み込みと有効化 | 5 つとも通る。EssentialsX は設定ファイルを一式作る |
| LuckPerms と Vault | 起動し、Vault が LuckPerms を権限の提供元として掴む。`lp info` が応答する |
| ProtocolLib | 有効化され、プレイヤーが繋がった状態でも例外を出さずに終わる(netty のパイプラインに割り込む) |
| `//pos1` `//pos2` `//set stone` | 3×3×3 の 27 ブロックすべてが石になる |
| `//undo` | 27 ブロックすべてが空気に戻る |
| `/sethome` と `/home` | 離れた場所から家へ戻る |
| `/flyspeed 3` | 飛行速度が 0.1 → 0.3(`/speed 3` は飛んでいないと歩く速さを変えるので、drive は `/flyspeed` を送る) |
| `/gamemode survival`(EssentialsX 版) | 変わる |
| サーバー側の例外 | 0 |

EssentialsX は起動時に「You are running an unsupported server version!」と出す。
EssentialsX が知っているバージョンの一覧に 26.2 が無いため。

`plugins` と `version` は Paper 独自のコマンドで、クラスは `PaperPluginsCommand` と `PaperVersionCommand`。
プラグインがあるときと `bukkit-commands = paper` のときだけ、Paper と同じく接頭辞なしと `bukkit:` の付いた名前で登録する。
vanilla にも `/version` があるので、既定の `bukkit-commands = vanilla` では `/version` は vanilla のまま残す。
Paper の `version` は `/bukkit:version`、`/ver`、`/about` で打つ。
Bukkit が自分で登録するコマンド(`SimpleCommandMap` の構築子と `setFallbackCommands` が
登録するもの)は、`patches/adapter/org-bukkit-craftbukkit-command-CraftCommandMap.rules` で
既定(`bukkit-commands = vanilla`)では `bukkit:` の付いた名前(`/bukkit:help` など)だけにしている。
`/help` と `/reload` は vanilla のもの。`bukkit-commands = paper` で Paper と同じく接頭辞なしでも登録する。
プラグインが無いときは、`bukkit:` の付いた名前もクライアントへ送る木に入れない。

## MOD とプラグインを同時に(実測、2026-09-04)

`sh tools/mods-and-plugins.sh` で MOD 17 個・プラグイン 29 個を同時に入れ、
bot をプレイヤーとして繋いだ。参加・WorldEdit の `//set` と `//undo`・
EssentialsX の `/home` まで通る(例外 0)。

MOD は Fabric API、Lithium、FerriteCore、Krypton、C2ME、Carpet、Ledger、styled-chat、
spark、ServerCore、Alternate Current、VeryManyPlayers、Chunky、No Chat Reports ほか。
プラグインは WorldEdit、WorldGuard、EssentialsX、LuckPerms、Vault、Multiverse、Via、
Chunky、TAB、TabTPS、VeinMiner、PlaceholderAPI、DecentHolograms、FancyHolograms、
FancyNpcs、NBT-API、MiniMOTD、InvSee++、Skript、GriefPrevention、HuskHomes、
QuickShop-Hikari、BlueMap、ProtocolLib ほか。

内容を足す MOD も含めた 139 mod でも起動は通る(Done 5.5 秒、例外 0)。
Fabric のレジストリ同期が素のクライアントを弾くので、遊ぶには Fabric のクライアントが要る。

触っていないクラスは Mojang 公式のバイトコードをそのまま置くようにした。
7442 クラス中 6028 が公式のままになり、そこに mixin を当てる MOD は vanilla と同じものを見る。

動かないもの:

| | 誰の問題か |
|---|---|
| Architectury API 21.0.7 | Shifu。手を入れたクラスに `@Local` で局所変数を捕まえるので当たらない |
| FastAsyncWorldEdit 2.15.4 | Shifu の設計。Paper の chunk システムの内部が要る |
| Krypton + GrimAC | 両者の衝突。GrimAC だけなら動く。どちらも netty のパイプラインを組み替える |
| PacketEvents 2.13.0 | プラグイン側。26.2 の packet id を持っておらず、ログインで接続が切れる |
| CoreProtect CE 24.0 | プラグイン側。`VersionCheckService` が 26.1.2 を上限として自分で弾く。本家 Paper 26.2 でも同じ |

`LifecycleEvents` の registry と tag の入口(Paper は 6 ファイルで発火する)は
まだ通していない。

プラグインが要る NMS のメンバーは、動かす前に `python tools/missing_members.py` で
数えられる。ProtocolLib・NBT-API・TabTPS・PlaceholderAPI は 0 件だった。

## 世界生成の一致(実測)

同じシード(1234567890)で vanilla と Shifu を走らせ、region ファイルのチャンクを
展開して突き合わせた。プラグインは入れない。

同じものを 2 回走らせても違いは出る。起動から停止までのあいだ原点まわりが tick され、
乱数の入る処理がそのぶん進むため。「違いが 0 か」ではなく「同じもの同士のばらつきより
小さいか」で見る。

| 比べたもの | 違うチャンク |
|---|---|
| vanilla ↔ vanilla | 23 |
| Shifu ↔ Shifu | 24 |
| vanilla ↔ Shifu(上の 23 を除いたもの) | 1 |

ばらつきの下限が 22〜24 チャンクで、vanilla と Shifu の差はその中の 1。
この測り方では両者を区別できない。発火 318 箇所、339 箇所、382 箇所の 3 つの時点で
同じ数字。残る 1 の位置は走るたびに変わる。412 箇所にしたあとは測っていない。

## 処理順(実測)

`tools/compare-ticks.sh` で 1200 tick まで測った。測定用の Java agent(`tools/tickstop`)で
乱数の種を決定的にし、ちょうど N tick で止める。vanilla 同士で 17 チャンクずれ、
それを引いた Shifu との差は 2 チャンク(走らせるたびに 2〜4 で揺れる)。

## 配布物(実測、2026-09-03)

`sh tools/dist.sh` で 2 つを組んで、まっさらなフォルダで動かした。

| 出るもの | 大きさ | 中身 |
|---|---|---|
| `shifu.jar` | 69 KB | 起動側。Minecraft も Paper も Shifu のサーバーも入っていない |
| `shifu-server.jar` | 63 MB | Shifu のサーバー(paperclip 形式)。Minecraft のクラスは入っていない |

まっさらなフォルダに `shifu.jar` を置いて `java -jar shifu.jar` を走らせると、この順で進む。

1. `shifu-server.jar`(パスか URL は `shifu.properties` の `server-paperclip`)を
   paperclip として走らせ、Mojang の公式 server.jar を落として Shifu のサーバーを組み立てる
2. Fabric Loader とその依存を取る
3. vanilla に寄せる設定(`spigot.yml`、`paper-world-defaults.yml`)を書く
4. Shifu の GameProvider を通してサーバーを起動する

確かめたこと: `Done (1.403s)`、Fabric の MOD が初期化されてレジストリを読む、
Bukkit のプラグイン(WorldEdit)が有効化される、例外 0。

Minecraft のバイナリは配布物に入らない。Paper 由来のコードは `shifu-server.jar` に入るが、
Shifu も Paper も GPLv3 で、ソースを出していれば配れる。

## まだ確かめていないこと

プレイヤーが遊ぶ範囲の処理順。`tools/compare-ticks.sh` は無人のサーバーを N tick
走らせるだけで、bot を決まった手順で動かした比較はしていない。
残っている 2〜4 チャンクの差が何のずれかも特定していない。

乗り物に乗っている間の `PlayerMoveEvent` は出るが、イベントの中で
`player.getLocation()` を読むと動く前の位置になる。Paper はプレイヤーを乗り物の位置へ
先に動かすが、それは vanilla に無い動き。

プラグインメッセージの本文の受信。実装は入れたが、vanilla の codec は知らないチャンネルの
本文を書かないので bot からは送れない。実クライアントかプロキシで見る必要がある。

`ServerCommonPacketListenerImpl.clientBrand` と `pluginMessagerChannels` は、
vanilla の `CommonListenerCookie` に成分が無いので配線できない。
足したが誰も代入しない欄はこの 2 つだけ残っている。

公式の局所変数が公式の番号に座っていないメソッド 21 と、ラムダの署名が公式と違う 6 クラス。
残っているのは、ラムダの引数の順が違う(引数は位置で決まるので動かせない)、
同じ名前が複数の slot にある、一時変数や寿命の重なりで空けられない、
公式にしかないラムダ(逆コンパイラが式に展開してしまい、合成メソッドが無い)のいずれか。
ここから先は、差し込みをソースではなく公式のバイトコードに対して行うことになる。

独自 packet を使う MOD とプラグイン、経済系のプラグイン。
