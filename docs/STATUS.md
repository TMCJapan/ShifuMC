# 現状(ver/1.18.2)

このブランチは Minecraft 1.18.2。`ver/1.19.4` から切った。節ごとにどの版で測ったかを頭に書いてある。

<!-- paper-compare-2026-12-01 -->
## 1.18.2 と本物の Paper の比べ(2026-12-02)

世界まわりの API を一通り呼ぶ試し用のプラグイン(54 段。プレイヤーは入らない)を、Shifu と本物の Paper 1.18.2 で
同じ世界から回して、段ごとの値を比べた。比べている段の行は全部 Paper と同じ(ok=54 bad=0)。

ソースから数えたイベントの型は、Paper が出す 318 種のうち Shifu が出すのが 313 種。差のうち `BossEvent`、`ClickEvent`、`CraftPortalEvent`、`CustomBossEvent`、`ServerBossEvent` はイベントではない型の名前。

### Paper と違う動きが残っている所

- 巣を出るハチの湧きを `CreatureSpawnEvent` で取り消すと、vanilla が先に足した蜂蜜は戻すが、鳴らした音と game event は戻らない。Paper はハチを湧かせてから蜂蜜を足し、取り消されたら何もしない。
- `save-all` のときの WorldSaveEvent の世界の順。Shifu は vanilla が世界を持つ順のままで、ネザーとジ・エンドの順は起動ごとに変わりうる。Paper は主世界、ネザー、ジ・エンドの順。保存の順は tick の順と同じものなので、変えていない。
- 死んだ位置から 10 ブロックより離れた所に復活すると、`<名前> moved too quickly!` と出て、復活した位置へ戻す teleport が走ることがある。vanilla も同じで、復活のあと次の tick まで移動の判定の基準が死んだ位置のまま残る(vanilla は 1.21.2 で直した)。Paper は復活の中で基準を置き直すので出ない。Shifu はこの戻しのとき `PlayerTeleportEvent`(`UNKNOWN`)を出す。
- `PlayerLoginEvent` を出す段。Paper はログインの段(成功のパケットの前)で出す。Shifu は既定(`login-event = vanilla`)では vanilla がプレイヤーを作ったあとに出すので、断ったときも成功のパケットを先に送る。理由はクライアントへ届くが、画面の見出しが違う。`shifu.properties` の `login-event = paper` で Paper と同じ段に移る。
- `login-event = paper` のとき、ホワイトリストと満員で切る文は vanilla の文(翻訳の鍵)のまま。Paper は `spigot.yml` の `messages` の文を送る。同じ UUID の人がすでに入っているときは、Paper と同じく `PlayerLoginEvent` を出す前にその人を保存して切り、満員の判定にその人を数えない(`PlayerKickEvent` で取り消されたら、入ったまま数えて出す)。切った人がサーバーの一覧から抜けるのは vanilla と同じく少しあとなので、`PlayerLoginEvent` のあいだは `Bukkit.getPlayer` で見える(Paper は見えない)。proxy-login も paper で online-mode なら、Paper と同じく名前が同じで UUID の違う人も、同じように出す前に保存して切り、満員の判定に数えない。`PlayerKickEvent` で取り消された人は、そのログインでは vanilla も切り直さないので、`PlayerKickEvent` は Paper と同じく 1 回だけ出る。このとき新しい接続は Paper と同じく、その人が抜けるまで待つ。`PlayerLoginEvent` に登録が無いときは、`login-event = paper` でも出す前に切る処理を通らず、vanilla の段で切る。
- Paper の `log-player-ip-addresses` を false にしても、記録の住所を伏せない。
- `world/datapacks/bukkit` は、プラグインが `UnsafeValues.loadAdvancement` で進捗を書くときに作る。Paper は起動のたびに作る。起動で作ると、プラグインが無いときの世界の `level.dat` が vanilla と変わるため。
- HAProxy の PROXY protocol は、設定を待ち受けの開始後に読む。起動の途中、設定を読む前に来た接続には効かない。Unix domain socket には対応していない。
- ネザーとジ・エンドの `World` の PDC は、`world-data = vanilla`(既定)では再起動で消える。2 つは主世界と世界データ(`level.dat`)を共有していて、置き場が無い。Paper は `world_nether` と `world_the_end` の `level.dat` に書く。`world-data = per-world` では Paper と同じく残る。
- `world-data = per-world` のとき、起動時にネザーとジ・エンドのスポーンのチャンクを読まない。Paper は `paper.yml` の `keep-spawn-loaded`(既定は読む)に従って、どの世界でも読んで残す。この版の Shifu には、地獄と果てに Paper の待ち方で札を付ける所を入れていない。
- Paper 独自の `/paper` と `/mspt`。既定の `bukkit-commands = vanilla` でプラグインが無いときは打てず、クライアントへ送る木にも入らない。木を vanilla と同じにするため。プラグインがあるときと `bukkit-commands = paper` のときは、Paper と同じ名前で打てる。
- C2ME を入れているとき、`Bukkit.unloadWorld` で閉じた世界の読みを止める直しは効かない。C2ME が chunk、POI、実体の読み書きを自分の仕組みに差し替えるため。閉じたあとの読みは C2ME の動きになり、試していない。
- Bukkit が自分で登録するコマンド(`help`、`reload`、`version`、`plugins`、`timings`)。Shifu は既定(`bukkit-commands = vanilla`)では `bukkit:` の付いた名前だけで登録し、`/help` と `/reload` は vanilla のもの。プラグインがあるときは vanilla に無い名前を接頭辞なしでも足す。プラグインが無いときは `bukkit:` の付いた名前もクライアントへ送る木に入れず、木は vanilla と同じ。`shifu.properties` の `bukkit-commands = paper` で Paper と同じ登録になり、vanilla の `/help` と `/reload` を打つ名前は無くなる。
- 起動時のネザーとジ・エンドの `WorldInitEvent` は、全部の世界を作ったあとに主世界、ネザー、ジ・エンドの順で出す。Paper は世界を作るたびに出す。vanilla が世界を作る順は起動ごとに変わるため。出すあいだ、まだ出していない世界は `getWorld` と `getWorlds()` に出ない。`MinecraftServer` の世界の一覧には、その時点で全部の世界が入っている。

試していない所: 作ったジ・エンドの世界にプレイヤーが入って竜が出る所、実クライアントでの確認。
<!-- /paper-compare-2026-12-01 -->

## 1.18.2 の状態(2026-09-16)

コンパイル 0 件、公式に戻したクラスへの参照の欠落 0 件(`LinkCheck`。読めない型を「ある」とみなしていたころの数で、2026-09-21 のレビューでは同じ jar に 16 件あった)、プラグイン無しで起動(Done 1.5s、例外 0)。
`shifu.jar`(Fabric Loader 0.19.5)+ MOD 16 個(fabric-api の中身を含めて 95)+ プラグイン 25 個で起動し
(Mixin の失敗 0)、bot が参加して drive の一連が 1.19.4 と同じ数で通る
(拾う 2、InventoryClick 1、爆発 1、BlockBreak 1、PlayerMove 2、gamemode、/home、TNT、ドア)。

### 済んだこと

| | |
|---|---|
| Paper 1.18.2 | `f34f678b2`(1.19 へ移る直前)を `/d/.pw182` に展開。server 2545 / 2548 のパッチが入る(外れた 3 件は build.gradle.kts。velocity-native / mapping-io / log4j 2.17.1 を手で足した) |
| vanilla の木 | codebook + Vineflower 1.11.1(`-udv=1`。0 だと引数名が var1 になる)。基点 `bed1f08` |
| 規則 | 607 件が全部当たる(1.19 の機能: sculk・warden・frog・camel・署名付きチャットの規則は外した)。発火層は PotionUtils / TextComponent / Registry の形 |
| 1.18.2 だけの直し | record の中に paperweight 1.3 が残した難読化名の欄と 1 文字の構築子を shim が写さない。`PaperConfiguredStructure.init()` を起動側で呼ぶ(Paper は vanilla の static ブロックに置く)。`RangedAttribute.maxValue` の unfinal。AT で広げただけの欄(`SkeletonHorse.trapTime` など)は classic 版では全部明示の access 規則 |
| adventure の文 | Paper 1.18.2 は packet に足した欄 `adventure$message` / `components` を書き換えた write() で流す。Shifu は write() が vanilla なので、packet に adventure を受ける構築子を hand で足し、CraftPlayer の 14 箇所を adapter でそちらに向けた。`PaperAdventure.asVanilla` の遅延包みは Paper の Serializer 登録が無いと書けないので、深い変換に落とす adapter も入れた |
| bot / drive | 1.18.2 の API(署名無しチャット、bundle 無し、コマンドは `/` 付きのチャット)に写した |
| MOD 併用 | Fabric API の BedBlockMixin は `BedBlock.use` の ifLeft ラムダに @Inject する。発火の呼び出しでラムダに world / pos を捕まえさせると合成メソッドの記述子が変わって当たらないので、`PlayerEvents.armBedPos` で呼ぶ前に static に控える |
| launcher | fabric-loader は開発経路(`fabric.development=true`、MOD を intermediary から写すために使っている)で MOD の順を毎回シャッフルする。Mixin の同順位の適用順がそれに従うので、同じ呼び出しを @Redirect する krypton と lithium(`ChunkMap.TrackedEntity` の `Sets.newIdentityHashSet()`)は後になった方が外れ、`defaultRequire: 1` の krypton が起動の半分で落ちた。`-Dfabric.debug.disableModShuffle=true` で本番と同じ id 順に固定(1.20.6 / 1.21.11 / 1.19.4 にも入れた) |
| MOTD | Paper は MOTD を AdventureComponent のまま ServerStatus に入れ、書き換えた Serializer で JSON にする。Shifu は Serializer が vanilla なので `PaperAdventure.asVanilla` に変換して入れる adapter。サーバー一覧 ping で MiniMOTD の装飾付きの文が返る |
| 世界生成の突き合わせ | 同じシードで vanilla 4 回、Shifu 2 回(Done の 20 秒後に stop)。ばらつきを両側から引いた残り **18 チャンクは 17 一致、不一致 1**(ブロック配列の 1 バイト)。1.18.2 も vanilla 同士で 532 中 478 が違い、比べられる範囲が狭い |
| 処理順の突き合わせ | tickstop の agent で 1200 tick ちょうどで止める。vanilla 4 回と Shifu 2 回でばらつきを引いた残り **1374 チャンクのうち 1371 一致、不一致 3**(r.-1.-1 の (19,29) (19,30) (20,29)、隣り合う 3 チャンクのブロック配列)。同じ方法で vanilla 同士を比べると 1 回目 vs 4 回目で不一致 8、1 回目 vs 3 回目で 10。3 チャンクの中身を NBT で読むと、チャンク境界(z=14〜15)の閃緑岩の塊が安山岩になっている 89 ブロックと、水がシーグラスになっている 9 ブロックで、block_entities / block_ticks / Heightmaps は同じ。どれも隣のチャンクの装飾が重なる場所で、後から置いた方が残る種類の差(ore の置換対象は互いを含む)。この 3 チャンクは起動時のスポーン範囲の外で 1200 tick の間に生成されたもので、隣同士のどちらが先に装飾されるか(生成順)の差。tickstop の `trace=` で装飾の順を書かせて比べると(2026-09-16、乱数固定、worker 1 本、スポーンの 625 チャンクは全部 tick 0)、**vanilla 同士でも 625 中 603 の位置が違い**、vanilla と Shifu の差(567〜607)と同じ幅。生成順は vanilla 自身が走行ごとに変えるもの(server thread と worker のタイミング)で、Shifu 側で揃えるものは無い |

### 通っていないもの

* MOD 併用で落ちるプラグイン: Chunky / ChunkyBorder は同名の Fabric MOD とクラスを取り合う。Veinminer は CommandAPI が 1.18.2 非対応。どちらも版の組み合わせの問題。
* TAB 6.1.3 は 1.18.2 を「もう対応しない」と自分で止める。GriefPrevention は 1.18.2 の API に無い `PlayerSignOpenEvent` を登録しようとして落ちる。
* Multiverse-Core の `SpawnCategoryMapper` は `CraftSpawnCategory` を reflection で探して見つけない(1.18.2 の CraftBukkit に無いクラス)。

### 2026-09-16 に確かめたこと(「まだ確かめていないこと」のうち 1.18.2 で通したもの)

| | |
|---|---|
| プレイヤーが遊ぶ範囲の処理順 | bot を op にして参加直後に `/tp 0 120 0` へ飛ばし(参加の位置は spawnRadius の乱数で毎回違う。agent は `java.util.Random` を固定しない)、空中を 0.2 / 0.1 ブロックずつ 900 歩(45 秒、x 180 / z 90)歩かせながら tickstop で 1200 tick で止める(scratchpad の walk18-all.ps1)。vanilla 4 回、Shifu 2 回。**vanilla-1 vs Shifu-1(控え vanilla-2・3・4、Shifu-2)は 1887 チャンク中 1879 一致、不一致 8。同じ方法の vanilla-1 vs vanilla-3(控え vanilla-2・4)は 1946 中 1920 一致、不一致 26**。Shifu の差は vanilla 同士の幅の中。不一致のチャンクの中身は木・草・シダの配置(装飾)で、生成順の差と同じ種類 |
| 乗り物に乗っている間の `PlayerMoveEvent` | 1.18.2 には無かった(`handleMoveVehicle` の発火は 1.21.11 の `player-server.rules` にだけあった)。`ShifuEvents.vehicleMove` を `rootVehicle.absMoveTo(d, d1, d2, f, f1)` の直後に入れた。drive がボートに乗せて bot に `ServerboundMoveVehiclePacket` を送らせると届く: from=(42, 150, 46) to=(44, 150, 46)、イベントの中の `getLocation()` は (42, 149.6, 46)(動く前。1.21.11 と同じ) |
| プラグインメッセージの本文 | 1.18.2 の `ServerboundCustomPayloadPacket` はチャンネルと生の bytes なので bot から送れる。`PluginMessages.handle` はあったが `handleCustomPayload`(vanilla は空)に繋がっていなかった。`player.rules` で繋いだ。bot が `shifu:test` に "hello from bot" を送ると drive の `registerIncomingPluginChannel` の listener に 15 バイトで届く |
| 経済系のプラグイン | Vault 1.7.3 + EssentialsX 2.20.1(HuskHomes は `/home` が重なるので外す。scratchpad の run-mix18-eco.ps1)。Vault の `Economy` サービスが登録され、`getBalance` 0.0 → `depositPlayer` 100 → 100.0、bot の `/balance` に "$100" が返る。EssentialsX は「Fabric 混成では動かすな」と ERROR を 1 行出すが動く |
| 別の世界へのテレポート | `CraftPlayer.teleport` の cross-world は `PlayerList.respawn`(CraftBukkit は同じ ServerPlayer を使い回す)を通る。3 つ足りなかった: vanilla の `restoreFrom(自分)` が `recipeBook.copyOverData(自分)` で NPE(CraftBukkit はその行をコメントアウト)→ `patches/narrow` で `ShifuEvents.restoreSelf` に向けた。Paper の `noCollision(entity, box, loadChunks)`(CollisionGetter に足したもので、Shifu は公式に戻す)→ hand で `ServerLevel` に 2 引数へ渡す版。`Level.getHardCollidingEntities`(生成器が写した本体は Paper の entitySliceManager を読む。Shifu では null)→ hand で vanilla の `getEntities` から答える。drive の the_end への teleport → true、`Bukkit.getPlayer(uuid) == bot`、戻りも通る |
| HuskHomes の `teleportAsync` | `MinecraftServer.scheduleOnMain`(Paper が `BlockableEventLoop` に足したもの。LinkCheck は親を辿って読めない型(`BlockableEventLoop` が実装する `Executor`)に当たると「ある」と答えていたので見落とした)を hand で足し、`DistanceManager.chunkMap`(Paper 1.18.2 は構築子で渡す。生成器が写した欄は誰も入れない)を ChunkMap の構築子から入れる(hand の `shifuSetChunkMap` + wire)。`/home` が届く(distance 0.0)。mix の例外 19 → 15 |
| 世界ごとのスポーン | vanilla の nether / end の `serverLevelData` は `DerivedLevelData` で、`setSpawn` / `getSharedSpawnPos` が主世界のものへ通る。Multiverse のように世界ごとに `setSpawnLocation` すると主世界のスポーンが変わる形だった。主世界以外は `ServerLevel.shifuSpawn`(hand)に置いて `CraftWorld` が読む。drive で nether を (10, 64, 10) にしても主世界は (0, 66, 0) のまま |
| 局所変数・ラムダの数 | `run-server.ps1` の後処理の出力: LvtMatch reverted 2 / left alone 2634、LambdaMatch args moved 2・renumbered 20・rewritten 3・left alone 4、公式に戻したクラス 636、Shifu が触って残したクラス 891、公式 jar に無いクラス 18、LinkCheck missing 0(読めない型を「ある」とみなしていたころの数。2026-09-21 のレビューでは 16 件)、名前の違う無名クラス 29 |

確かめられなかったもの: 独自 packet を使う MOD(Fabric のクライアントが要る。bot は vanilla の packet しか話さない)。

### 2026-09-16 に直したもの

| | |
|---|---|
| Spigot 向けのプラグイン | Spigot のサーバーは NMS をクラスは Spigot の名前(`EntityPlayer`)、欄とメソッドは難読化名(`b`、`fr`)で持つ(1.18.2 の BuildData に members.csrg は無い)。Paper 1.18.2 はプラグインを写さないので、Shifu(mojang 名)では `ClassNotFoundException` / `NoSuchMethodError` だった。`dev.shifu.remap.PluginRemapper` が `CraftMagicNumbers.processClass`(クラスを定義する直前)で spigot 名 → mojang 名に写す。表は `tools/make_plugin_mappings.py` が BuildData の cl.csrg と paperweight の `official-mojang+yarn.tiny` から組んで jar の `META-INF/mappings/` に入れる(クラス 4046、欄 21203、メソッド 32932)。メソッド名は宣言したクラスで引くので、呼び出し箇所の所有クラスから親へ辿る(サーバーのクラスは reflection、プラグインのクラスは読み込む前に plugins の jar を走査して控えた継承関係)。manifest に `paperweight-mappings-namespace: mojang` があるプラグインは写さない。InvSee++ 0.31.15、DecentHolograms 2.10.1 が有効になり、WorldEdit 7.2.20 の Paper 向けアダプタ(`PaperweightWorldNativeAccess`)が載って `//set stone` が 27 / 27、`//undo` が 27 / 27。そのアダプタが呼ぶ Paper の `LevelChunk.setBlockState(pos, state, moved, doPlace)` は hand で足した。mix の例外は 27 → 19 |
| Multiverse-Core | nether / end の `serverLevelData` は vanilla では `DerivedLevelData` なので、`PrimaryLevelData` への cast(CraftWorld 4 か所、ChunkStatus、ScheduleCommand)で落ちていた。`PrimaryLevelData` でなければサーバーの `WorldData`(3 次元で 1 つ)を読む。Bukkit の `createWorld` で作った世界は CraftServer が `PrimaryLevelData` を持たせるのでそのまま。nether の region は一度も作られていなかったので、ChunkStatus の cast も nether の生成で落ちる形だった |
| adventure の boss bar | Paper は `BossEvent` に欄 `adventure` を足して getter で先に見る。Shifu の `BossEvent` は vanilla なので、作ったときの値しか届かなかった。`HackyBossBarPlatformBridge` の listener で、変化のたびに adventure 側の値を `ServerBossEvent` の setter(値が変わったときだけ packet を送る)に写す。drive の boss bar(0.25 BLUE → 0.75 / 名前 / RED)が bot に add → progress → name → style → remove の順で届く |

---

# 現状(ver/1.19.4)

このブランチは Minecraft 1.19.4。`ver/1.20.6` から切った。節ごとにどの版で測ったかを頭に書いてある。
構成は [ARCHITECTURE.md](ARCHITECTURE.md)、開発の手順は [DEVELOPING.md](DEVELOPING.md)。

## 1.19.4 の状態(2026-09-13)

コンパイル 0 件、公式に戻したクラスへの参照の欠落 0 件(`LinkCheck`。読めない型を「ある」とみなしていたころの数)、プラグイン無しで起動(Done 4.8s、例外 0)。
`shifu.jar`(Fabric Loader 0.19.5)+ プラグイン 19 個で起動し、bot が参加して drive の一連が通る。

### 済んだこと

| | |
|---|---|
| Paper 1.19.4 | `100462074`(1.20 へ移る直前)を `/d/.pw194` に展開。API 993 / 993、server 2899 / 2900 のパッチが入る(`tools/setup-classic.sh`) |
| vanilla の木 | codebook で LVT を付けた jar を Vineflower 1.11.1 で戻したもの(`docs/DEVELOPING.md`)。`-TouchedOnly` で触ったファイルだけ写し、触っていないクラスは公式のバイトコードに戻す |
| 規則 | 627 件が全部当たる(`check_events.py`)。`4c9fae4` で外していた 188 ブロックと発火層 67 メソッドを 1.19.4 の API で戻した。reanchor --write が別の行に付けていた規則(DispenseItemBehavior の 6 件、MinecraftServer の heartbeat、Raider、AbstractMinecart、EnderMan、FishingHook)を直し、当たらなかった 56 件を 1.19.4 の行に付け直した |
| MOD + プラグイン | Fabric の MOD 102 個(Fabric API、Lithium、Carpet、C2ME など)とプラグイン 19 個を同時に載せて起動し、Mixin の失敗 0、bot が参加して drive の一連が通る。LvtMatch の slot の対応を位置で絞り、nextContainerCounter を vanilla の void に戻して直った |
| drive(プラグイン 19 個 + bot) | 1.21.11 の基準と同じ数: AuthMe の登録・ログイン、HuskHomes の sethome/home、vanilla の gamemode、PlayerCommandPreprocessEvent、拾う 2、InventoryClick 1、爆発 1、PlayerMove 2、TNT の着火、ドアの BlockMultiPlaceEvent、BlockBreakEvent、CreatureSpawnEvent / ItemSpawnEvent |
| 道具 | `LinkCheck`(公式に戻したクラスへの参照を数える。公式の jar も読む)、`link_to_required.py`、`closure.ps1` / `run-server.ps1` |

### 通っていないもの

* **spigot マッピング前提のプラグイン。** 1.19.4 の Paper はプラグインを実行時に写さないので、
  NMS を `net.minecraft.server.level.EntityPlayer` の名前で呼ぶプラグイン(FancyNpcs、FancyHolograms、TAB、NBTAPI、InvSee++)は
  mojmap の Shifu では `ClassNotFoundException`。WorldEdit 7.2.20 も同じ理由でアダプタが載らず(`does not fully support`)、
  `//set` が何も返さない。避けられない。
* Veinminer は 1.19.4 非対応で自分で disable する。QuickShop-Hikari は混成サーバーを止めるので試験から外している。
* 世界生成の突き合わせ(同じシードで vanilla 4 回、Shifu 2 回、Done の 20 秒後に stop): ばらつきを両側から引いた
  残り **18 チャンクは 18 一致、不一致 0**。ただし 1.19.4 はこの測り方だとばらつきが大きい
  (vanilla 同士で 530 中 417 が違う。Shifu 同士も 532 中 458)ので、比べられる範囲が狭い。
  sh の版は MSYS の fork が枯れて止まるので、PowerShell の runner(scratchpad の worldgen19-all.ps1 / ticks19-all.ps1)で回した。
* 処理順の突き合わせ(tickstop の agent で乱数の種を固定し 1200 tick ちょうどで止める。vanilla は mojmap に写した公式 jar):
  vanilla 4 回と Shifu 2 回でばらつきを引いた残り **1395 チャンクのうち 1384 一致、不一致 11**。
  同じ方法で vanilla 同士(1 回目 vs 4 回目、2・3 回目を控えに)を比べると不一致 7、1 回目 vs 3 回目で 27。
  11 はその幅の中なので、この測り方では vanilla と Shifu を区別できない。1.19.4 は種を固定しても
  vanilla 同士で 2066 中 597 のチャンクが変わる(1.20.6 の 108 よりずっと多い)。agent が固定していない乱数の入口が
  1.19.4 にはまだあるということで、突き合わせを細かくするならそこから。
* 1.18.2 の Paper-API に無いイベントは、規則の差し込みも発火層の関数も置かない(AsyncStructureGenerate、AsyncStructureSpawn、
  BlockBreakProgressUpdate、CompostItem、EntityCompostItem、EntityFertilizeEgg、EntityPortalReady、
  EntityPushedByEntityAttack、EntityRemove、EntityToggleSit、PlayerFailMove、PlayerFishEvent の LURED、
  PlayerInventorySlotChange、PlayerOpenSign、PlayerPickItem、PlayerRecipeBookSettingsChange、PlayerShieldDisable、
  PlayerSignOpen、PlayerTrackEntity、PlayerUntrackEntity、PrePlayerAttackEntity、ShulkerDuplicate)。

### 分かったこと

* 触っていないクラスを公式に戻すと、Paper がそのクラスに足した欄・メソッド(`TicketType.PLUGIN`、
  `LevelAccessor.getMinecraftWorld`)への参照が起動時に落ちる。`LinkCheck` で起動前に数える。
  親や interface が置き場に無いときに「有る」とみなすと、interface の default メソッドの欠落が隠れる。
* 1.19.4 の bot は `setProtocol` を自分で呼ばない(intention より先に LOGIN になって黙って切れる)。
  ClientInformation は Login packet を受けてから送る(サーバーが PLAY へ切り替える前に届くと id が無い)。
* Bukkit のスケジューラは `tickChildren` の先頭で回す。付け直しで `statusIcon` の行に付いていて 1 tick も回らなかった。

---

以下は `ver/1.20.6` で測ったもの。1.19.4 では測り直していない。

# 現状(ver/1.20.6)

このブランチは Minecraft 1.20.6。節ごとにどの版で測ったかを頭に書いてある。
26.2 の分は `main`、1.21.11 の分は `ver/1.21.11` の同じファイル。
構成は [ARCHITECTURE.md](ARCHITECTURE.md)、開発の手順は [DEVELOPING.md](DEVELOPING.md)。

## 1.20.6 で通っているところ(2026-09-09)

| | |
|---|---|
| コンパイル | エラー 0(`once.sh`) |
| 落ちた規則 | 0 |
| 起動(MOD 無し) | プラグイン 24 個が有効化まで進む |
| 起動(MOD 込み) | MOD 102(直接入れたのは 16)・プラグイン 24 で `Done (1.772s)`。`java -jar shifu.jar` だけで通る |
| vanilla 一致(世界) | 起動して 20 秒・1200 tick のどちらも、vanilla が再現するチャンクで違い 0(詳細は [VANILLA-PARITY.md](VANILLA-PARITY.md)) |
| プレイヤー | bot が参加 → 登録 → テレポート → コマンド → WorldEdit の `//set` `//undo` → 落ちた物の拾い上げまで通る(`tools/mods-and-plugins.sh`) |

### Bukkit 層で空だったものを埋めた(2026-09-09)

bot を繋いで初めて分かった分。起動だけを見ていたときは出なかった。

| 何が起きたか | 何が原因だったか | 直し方 |
|---|---|---|
| ログに例外が 17675 行(その 4307 行が `CraftWorld.getUID() is null`) | Paper が `ServerLevel` の構築子で入れる `convertable` `uuid` と、`bukkitName`、`CraftServer.addWorld` が丸ごと落ちていた。`Bukkit.getWorlds()` が空で、世界の名前も UUID も null | 構築子の末尾で配線する。UUID は次元ごとのフォルダ(overworld は世界の直下、他は `DIM-1` / `DIM1`)の `uid.dat` から作る。addWorld が UUID の同じ世界を重複として弾くので、次元ごとに違う必要がある。例外は **14 行**になった |
| `ServerLevel.getTypeKey()` が null を返す | Paper は `LevelStorageAccess.dimensionType` を返すが、そこに次元を入れるのは `CraftServer.createWorld` だけ。vanilla の `Main` は次元を渡さない版を呼ぶ | 入っていなければ `dimension().location()` から `ResourceKey<LevelStem>` を作る(`patches/hand`) |
| 非同期のチャットと別スレッドからの kick が返ってこない | `MinecraftServer.processQueue` を誰も流していなかった。積んだ側は `Waitable` で待つ | CraftBukkit と同じく `popPush("levels")` の直後で流す |
| プラグインが `PlayerJoinEvent` `PlayerQuitEvent` を受け取らない | 発火の規則も発火層の `playerJoin` / `playerQuit` も落ちていた | `PlayerList` と `ServerGamePacketListenerImpl` の告知の文を囲む(`main` と同じ形) |
| WorldEdit の `//set` が `NoSuchMethodError` | `LevelChunk.setBlockState(BlockPos, BlockState, boolean, boolean)` は CraftBukkit の追加で、Shifu には 3 引数の vanilla の版しか無い | 4 引数の版を足す。`doPlace` が true のときは vanilla の版へ渡し、false のときだけ `onPlace` を抜いた写しを通る |
| プラグインがエンティティを 1 つも出せない(`World.dropItem` / `spawn` / `spawnEntity` が NPE) | 生成した `ServerLevel.addEntity(Entity, SpawnReason)` が Paper のチャンク系(`entityLookup`)へ渡していた。Shifu はそこを繋いでいない | イベントを出すところまでは Paper と同じで、最後の 1 行だけ vanilla の `addEntity(Entity)` へ渡す。`tryAddFreshEntityWithPassengers` と `addWorldGenChunkEntities` も同じ形で `entityManager` へ向けた |
| 拾い上げのイベントが 1 つも出ない | `ItemEntity` の規則ごと落ちていた | `main` の規則を 1.20.6 の行に当て直す(`orgCount` → `i`)。bot で `PlayerAttemptPickupItemEvent` と `EntityPickupItemEvent` の発火を確かめた |
| ブロックの破壊と設置のイベントが 1 つも出ない | 発火層のメソッドごと落ちていた(`BlockBreakEvent` は import だけが残っていた)。保護系のプラグインはこれで一切効かない | `main` から写して 1.20.6 の行へ。設置は vanilla のとおり先に置いてから発火し、取り消されたときだけ控えへ戻す |
| 移動のイベントが 1 つも出ない | 同じく発火層ごと。`hand` の `internalTeleport` と `shifuMoveFrom` も無かった | `absMoveTo` の直前で発火。1/256 ブロック・10 度に満たない動きでは出さない(Paper と同じ) |
| 湧きのイベントが 1 つも出ない | `patches/events/entity-spawn.rules` が空だった。`CreatureSpawnEvent` / `ItemSpawnEvent` / `ProjectileLaunchEvent` / `VehicleCreateEvent` / `LightningStrikeEvent` / `EntitySpawnEvent` は全部ここから出る | vanilla の `addEntity(Entity)` が `entityManager` へ入れる直前で `doEntityAddEventCalling` を呼ぶ。**登録が無ければ呼ばない**(組み立てが分類に関わらず走るため)。bot で 65 件 / 102 件 |
| kick した瞬間に NPE | 1.20.6 の `ServerGamePacketListenerImpl` は `player` を自分でも宣言していて、親(`ServerCommonPacketListenerImpl`)の同名の欄を隠す。親の方を読む 4 箇所が全部 null | 構築子とリスポーンの 2 箇所で `super.player` にも入れる |
| kick したときに NPE | `ServerCommonPacketListenerImpl.cserver` が空 | 構築子で入れる |
| 誰が繋いでも `Player.locale()` が en_US | `adventure$locale` が既定値のまま | `clientOptions.language()` を読んだ直後に入れる |
| `setSleepingIgnored` が効かない / `PlayerNaturallySpawnCreaturesEvent` が出ない | 数え上げ側の規則と発火そのものが落ちていた | `SleepStatus.areEnoughDeepSleeping` と `ServerChunkCache.tickChunks` に足す |

### 命令列の差 1705 件の内訳(2026-09-09)

`tools/build/code-differs.txt`(`tools/postcompile.sh` の 4 段目)を、
差が出た最初の命令の形と、そのファイルに Shifu の規則が当たるかで分けた。

| | 規則の当たるファイル | 当たらないファイル |
|---|---|---|
| 分岐の向きが逆(`IFEQ`↔`IFNE` など) | 462 | 171 |
| `goto` で 1 つの `return` にまとめるか、その場で返すか | 276 | 119 |
| `dev.shifu` / `org.bukkit` / `io.papermc` の記号が出る | 136 | 19 |
| その他 | 272 | 251 |
| 計 | 1146 | 560 |

**6 割(1028 件)は逆コンパイラの制御構造の形。** 同じ形が、Shifu が 1 行も触っていない
ファイルにも 290 件出ている。差し込みが原因と分かるのは 155 件(9%)。
残る 523 件は 1 件ずつ読まないと分からない。

CodeDiff はメソッドごとに**最初の 1 件**しか出さないので、
「差し込みの記号」の 155 件は下限になる。

### 1.20.6 に足りていないもの(2026-09-10 に測った)

    python tools/event_coverage.py --list

数え方は「当てた木の `net/minecraft` から、発火層 `dev.shifu.event.*` と
`CraftEventFactory` をたどって届くイベント型」。Paper 側は Paper-Server の
HEAD の同じファイルから同じ手順で数える。`patches/events` の数は使わない
(shim が Paper のコードを木へ持ち込むので、置いてあるだけで届かないものが混ざる)。

| | 1.20.6 | Paper 1.20.6 |
|---|---|---|
| 発火の規則 | 577 | - |
| **NMS から届くイベントの型** | **353** | 355 |

差の 2 件はどちらも数え方の当たりで、Paper が出していて Shifu が出していない
イベントは残っていない。分けと理由は
[backlog/events-missing.txt](backlog/events-missing.txt)。

木の側で数えるのは「名前が出てくる型」ではなく、
**`new XxxEvent(` か `callXxxEvent(` で実際に組み立てている型**。
名前だけなら import やコメントでも当たるので、出していないものまで数えてしまう。
発火層(`src/event`)は木から呼ばれるものしか置かないので、そちらは名前で数える。

1.20.6 の Paper は classic の並べ方で、**CraftBukkit が触った 543 ファイルの差分が
spigot 側の逆コンパイラの方言**になっている。文脈行が vanilla の木と一致しないので
`make_events.py` が読めず、機械で出せるのは 21 件しかない。Bukkit のイベントは
ほぼ全部その 543 件の側にある。そこで `main`(26.2)の規則を移した。

| | 件数 |
|---|---|
| アンカーがそのまま当たる | 31 |
| `reanchor.py` が局所変数の名前だけ当て直して通る | 66 |
| 近い行が無い | 81 |
| ファイルごと無い | 52 |

写した 97 件のうち `settle_events.sh` を通ったのは 34 件。そのあと、落ちた分の
「アンカーは当たるが本体が 26.2 の局所変数を呼ぶ」を 1 件ずつ直して 10 件戻した
(`reanchor.py` はアンカーが当たる規則を見ないので、本体だけ古い名前が残る)。

残る 121 の型は、発火層のメソッドごと落ちているものが多い。`main` の発火層は
メソッド 400、1.20.6 は 215。**空のクラスだけが残っているものもある**
(`InventoryClicks` は中身が無く、`BlockBreakEvent` は import だけがあった)。
1 件ずつ Paper の 1.20.6 のハンクを読んで戻すことになる。

落ちている例: 拾い上げ(`PlayerAttemptPickupItemEvent` / `PlayerPickupItemEvent` /
`EntityPickupItemEvent`)、ディスペンサー、`ServerPlayerGameMode`、`Entity`、`Raid`、
`AnvilMenu`。`tools/check_wires.py main` は配線 31 件を挙げるが、読むと全部
26.2 だけのものか名前の違いだった。

足したが誰も代入しない欄があった。Paper のチャンク系(`chunkTaskScheduler`、
`newChunkHolder`)とブロックエンティティの `persistentDataContainer` は
2026-09-10 に vanilla のチャンク系と遅延生成へ繋ぎ直した(下)。

### アダプタ層が Paper の作りを前提にしているところ(2026-09-10 に直した)

MOD 102 個とプラグイン 26 個を入れて動かしたときの例外は 24 → 2 になった。

| 出ていたもの | 何が起きていたか | 直し方 |
|---|---|---|
| **WorldGuard が有効にならない**、HuskHomes の `teleportAsync` が失敗、NBTAPI の 4 件 | shim が `ServerLevel.chunkTaskScheduler` の宣言だけ持ち込み、Shifu は何も入れていない。`CraftWorld.getLoadedChunks` / `getChunkAtAsync` / `removePluginChunkTickets` と `ChunkHolder.isFullChunkReady` が全部 NPE | vanilla のチャンク系(`chunkSource.chunkMap`、`DistanceManager` の ticket の表)に繋ぎ直す。非同期の読み込みは `getChunkFutureMainThread` を main の上で呼ぶ(公開の `getChunkFuture` は main で `managedBlock` するのでそこで止まる) |
| WorldEdit が起動時に NPE を 2 件出す | WorldEdit は STARTUP の enable の中で `WatchdogThread.tick()` を呼ぶが、`instance` を反射で読むだけで null を見ない。`doStart` が `enablePlugins(STARTUP)` の後だった | `doStart` をプラグインを読む前に出す |
| NBTAPI の `NBTTiles` 2 件 | ブロックエンティティの `persistentDataContainer` を作りも読み書きもしていない | 要るときに作る(Paper はコンストラクタで必ず作る)。読み書きは `PublicBukkitValues` が付いているときだけ |
| NBTAPI の `ItemConversionTest` / `DirectApplyTest` | `DataComponentPatch.Builder` に `equals` / `hashCode` が無い。shim は「アダプタ層が名前で呼ぶメンバー」だけを足すが、この 2 つは Object から継承していて名前で解決するので要求として拾えない。`CraftMetaItem.equalsCommon` は `unhandledTags` をこの `equals` で比べるので、**中身が同じ ItemMeta が必ず不一致になっていた** | `patches/hand` で足す |

残る 2 件はどちらも Shifu の外。`ca/spottedleaf/starlight/.../SchedulingUtil` が無いという
Mixin の警告(Paper 1.20.6 にも無いクラス。当たらない mixin は飛ばされる)と、
AuthMe の GeoLite2 の取得失敗(ファイルが無く、落としに行けない)。

### 名前空間の橋(1.20.6)

1.20.6 の Paper は mojmap で動くが、Fabric の MOD は intermediary のまま。
起動側(`dev.shifu.launcher.Namespace`)が 3 つを用意して fabric-loader に渡す。

1. intermediary と Mojang の `server.txt` を合わせた tiny v2
2. `fabric.mappingPath` ほか 5 つのシステムプロパティ
3. サーバー jar を intermediary に写したリマップ用クラスパス

合成とリマップは fabric-loader が同梱している mapping-io と tiny-remapper を
子 JVM で使う(`dev.shifu.launcher.Bridge`)。26.1 以降は intermediary が
公開されていないので、404 を見た時点で橋を作らずに進む。

### 名前空間を繋いだあとに直したもの(1.20.6)

MOD 側が悪いように見えて、全部 Shifu 側だった。公式の jar と 1 命令ずつ突き合わせて直した。

| 何が起きたか | 何が原因だったか | 直し方 |
|---|---|---|
| fabric-entity-events が `LivingEntity.checkBedExists` のラムダに当たらない | 差し込みがラムダを 1 つ足して、後ろの番号が繰り下がっていた | for 文に書き換えた(`patches/events/entity-core.rules`) |
| carpet の `@Shadow field_12858` が `LevelChunk` に見つからない | CraftBukkit に倣って `LevelChunk.level` を `ServerLevel` に狭めていた。`@Shadow` は署名で照合する | 狭めるのをやめ、Paper から写した本体の側で絞る |
| fabric-api が `ServerPlayerGameMode.destroyBlock` の局所変数に当たらない | ProGuard は読み終わった変数の slot を次の変数に使い回すが、javac は scope の終わりまで空けない | `LvtMatch` でも使い回す(公式とずれる変数 42 → 19) |
| C2ME が `ChunkMap.scheduleChunkGeneration` のラムダに当たらない | 逆コンパイルで式の順が変わり、ラムダが捕まえた引数の並びが公式と入れ替わっていた | `LambdaMatch` で引数と積む順を並べ替える |
| ServerCore の `@Redirect` が `Cat.tickCount` を見つけられない | paperweight の `fixJarForReobf` が field の所有クラスを宣言クラスへ書き換える。reobf には要るが mojmap の出力にも入っていた | mojmap 側は書き換える前の jar を使う(`tools/keepfields.gradle`) |
| Ledger の `@Local BlockEntity` が `CampfireBlock` で候補 0 件 | 逆コンパイラが `instanceof` の前の変数を畳んでいた | `patches/decompile/locals.rules` に 4 件足した |
| Ledger が `CauldronInteraction.lambda$bootStrap$5` に当たらない | 逆コンパイラが `static` 初期化子を別の位置に置くので、ラムダの番号の割り当てが入れ替わる | `LambdaMatch` で番号を付け直す(5 クラス 30 個) |
| Alternate Current が `WireHandler` の構築子で落ちる | Paper 1.20.6 が同名パッケージの Alternate Current を同梱していて、サーバー側のクラスが MOD を隠していた | Paper の同梱分を外す。`RedStoneWireBlock` は `redstoneImplementation == VANILLA` で分岐するだけで `alternate.current` を呼ばず、`WireHandler` を作る Paper の `ServerLevel` の配線も Shifu は取っていない。`ALTERNATE_CURRENT` の設定値は外す前から何もしていない |
| MOD を入れると NMS 側のログが 1 行も出ない | Paper の `SpigotLibraryLoader` が `libraries/` へ落としたプラグインの slf4j-api 1.7.36 が、Paper の 2.0.9 より先にクラスパスへ載って SLF4J が NOP になっていた | bundler の `META-INF/libraries.list` に載っている分だけを載せる |

### 残っている食い違い(1.20.6)

`tools/check_lambdas.py` が 4 クラス、`tools/compare_lvt.py` が 15 変数を挙げる
(差し込みが原因の 4 件は 2026-09-09 に直した)。
`ServerLevel` と `ItemStack` は Paper が足したメソッドの分だけラムダが増えるので、
番号の付け直しでは合わせられない。

残る 15 のうち 11 はラムダで、捕まえた引数の並びが公式と違う。`LambdaMatch` は
「indy の直前に並んだ命令が xLOAD だけ」のときしか並べ替えない。
`Block.popResource` のように式の途中に副作用があると並べ替えられないため。
残り 4 は逆コンパイラの側(`HangingEntity.offs` と `ChunkMap.getDependencyStatus` は
static と instance の食い違い、`Strider.tick` と `LootTable.shuffleAndSplitItems` は
slot の使い回し)。

Chunky と ChunkyBorder は、Chunky の Fabric MOD と Bukkit プラグインが
同じパッケージ名(`org.popcraft.chunky`)を持つため衝突する。MOD 側が先に載る。

## 1.21.11 で通っているところ

| | |
|---|---|
| コンパイル | エラー 0(`once.sh`) |
| 差し込み | 発火 828 箇所 / 337 ファイル、配線 75 箇所 / 38 ファイル、落ちた規則 0 |
| 追加だけであること | closure の最後に `verify_additive.py` が走る。2026-09-23 に当てた木では 46 件が決めた形に収まらず、closure はそこで止まる |
| 起動 | `Done (0.440s)!`。例外 0 |
| Bukkit の世界 | 3 つ(`world` / `world_nether` / `world_the_end`)。環境と UUID は別々 |
| スケジューラ | 毎 tick 走る。`MinecraftServer.currentTick` も進む |
| 停止 | `Bukkit.shutdown()` で JVM まで落ちる |

まだ見ていないもの: プレイヤーを繋いだ経路、実際のプラグイン、Fabric MOD、
vanilla との tick 一致(`compare-ticks.sh` / `compare-worldgen.sh`)。

### 数(1.21.11)

| | 件数 |
|---|---|
| 生成した宣言(`patches/shim`) | 126 メンバー / 98 ファイル |
| 自前で書いた追加(`patches/hand`) | 182 メンバー / 91 ファイル |
| 可視性を広げた宣言(`patches/access`) | 22 件 / 18 ファイル |
| Bukkit 層の配線(`patches/wire`) | 75 箇所 / 38 ファイル |
| 無名クラスへの差し込み(`patches/anon`) | 7 箇所 / 5 ファイル |
| 逆コンパイルの取りこぼしを戻した行(`patches/decompile`) | 45 件 |
| 式の末尾に足した発火(`patches/expr`) | 1 件 |
| アダプタ層の書き換え(`patches/adapter`) | 61 件 / 37 ファイル |
| 差し込んだ発火 | 828 箇所 / 337 ファイル(規則 828 件。うち 293 件は生成) |
| 発火層(`src/event`) | 10 ファイル 8895 行 |

---

以下は `main`(26.2)で測ったもの。1.21.11 では測り直していない。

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

vanilla の行を書き換えてよいのは 4 種類で、`tools/verify_additive.py` が closure の最後に形を確かめる(2026-09-23 は形に収まらないものが 46 件残っていて、closure はそこで止まる)。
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
| `PlayerItemConsumeEvent` | パンを食べ終えて届く。この版の Paper-API には `getHand()` が無い。Paper-API に入ったのは 1.19.2 から |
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

`plugins` と `version` は Bukkit が自分で登録するコマンド。
プラグインがあるときと `bukkit-commands = paper` のときは、接頭辞なしの `/plugins` と `/version` も登録する。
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
同じ数字。残る 1 の位置は走るたびに変わる。

発火 577 箇所(2026-09-10)では、vanilla を 4 回走らせて変わる 108 チャンクを
両側から引いたうえで **比べたチャンク 736 / 一致 736、不一致 0**。

## 処理順(実測)

`tools/compare-ticks.sh` で 1200 tick まで測った。測定用の Java agent(`tools/tickstop`)で
乱数の種を決定的にし、ちょうど N tick で止める。vanilla 同士で 17 チャンクずれ、
それを引いた Shifu との差は 2 チャンク(走らせるたびに 2〜4 で揺れる)。

発火 577 箇所(2026-09-10)では、vanilla 同士のばらつき 112 チャンクを引いて
**比べたチャンク 732 / 一致 732、不一致 0**。Level.setBlock の先頭に
木の生成の控えを足したあとも変わらない(控えは聞き手がいるときだけ立つ)。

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
