# -*- coding: utf-8 -*-
"""mojang の名前に写した 1.16.5 以前の Paper-Server で、CraftBukkit が足した名前と vanilla の名前が重なったところを
Paper 1.17 の名前に替える。

    python tools/make/rename_remap_collisions.py <Paper-Server の src/main/java> [--write]

spigot の名前では別だった 2 つが、mojang の名前に写すと同じ名前になる。

| 型 | CraftBukkit が足したもの(spigot の名前) | vanilla(spigot の名前 → mojang の名前) | Paper 1.17 の名前 |
|---|---|---|---|
| Level | `CraftServer getServer()` | `getMinecraftServer()` → `getServer()` | `getCraftServer()` |
| ServerGamePacketListenerImpl | フィールド `CraftServer server` | フィールド `minecraftServer` → `server` | `cserver` |
| BeaconBlockEntity | `int getLevel()`(効果の時間) | `getWorld()` → `getLevel()` | `getEffectDuration()`(Shifu の名前) |
| AreaEffectCloud / Arrow | `String getType()`(薬の種類) | `getEntityType()` → `getType()` | `getPotionType()`(Shifu の名前) |
| CraftingMenu | フィールド `Inventory player` | 難読化名のフィールド → `player` | getBukkitView は vanilla のフィールドを読む |
| RegionFile(1.14.1 以前) | フィールド `File file` | フィールド `c`(RandomAccessFile)→ `file` | `regionFile`(Shifu の名前) |

あわせて、Mercury が完全修飾で書いた型に付いた checker framework の注釈の位置を直す(fix_type_use)。

Paper-Server はこのままではコンパイルできない(同じ名前の宣言が 2 つある)。Shifu は vanilla の宣言を残すので、
CraftBukkit の側の呼び出しが vanilla の型(MinecraftServer)に結び付き、
「getPluginManager() location: class MinecraftServer」が 70 件ほど出た(1.16.5)。

型を見ずに文字で替えるので、替えるのは CraftServer にしか無い名前を続けて呼ぶところだけ。
受け手が Level でない `getServer()`(`Bukkit.getServer()`、CraftEntity の `getServer()`)は
受け手の名前で外す。替え損ねたものは javac が「cannot find symbol」で止める。
"""

import io
import os
import re
import sys

# CraftServer(と CraftBukkit が足したフィールド)にしか無い名前。vanilla の MinecraftServer には無い
CRAFT_ONLY = ("getPluginManager", "getLogger", "getScheduler", "getViewDistance", "ignoreVanillaPermissions",
              "getCommandBlockOverride", "getMessenger", "dispatchCommand", "isPrimaryThread", "getServicesManager")
# Level を指す受け手。CraftWorld / Bukkit の World を指す getWorld() は含めない
RECEIVER = r"(?:[\w$]+\.)*(?:level|world|worldserver|worldIn|worldServer|serverLevel|nmsWorld|getLevel\(\))"
LEVEL_CALL = re.compile(r"\b(" + RECEIVER + r")\.getServer\(\)\.(?=(?:" + "|".join(CRAFT_ONLY) + r")\b)")
LEVEL_ASSIGN = re.compile(r"\b(CraftServer|org\.bukkit\.craftbukkit\.CraftServer)(\s+\w+\s*=\s*)(" + RECEIVER + r")\.getServer\(\);")
ENTITY_GET = re.compile(r"CraftEntity\.getEntity\((" + RECEIVER + r")\.getServer\(\),")
SGPLI_CRAFT = ("getPluginManager", "dispatchCommand", "getMessenger", "getPlayer", "isPrimaryThread", "getServer")
# 型ごとの重なり。CraftBukkit が足したメソッドの名前(spigot の名前のまま)が、vanilla のメソッドの mojang の名前と同じになるもの。
# 戻り値の型が違うので、Paper-Server のままでは上書きとしてコンパイルできない
#   BeaconBlockEntity.getLevel()(効果の時間の int)と BlockEntity.getLevel()(spigot は getWorld)
#   AreaEffectCloud / Arrow.getType()(薬の種類の名前)と Entity.getType()(spigot は getEntityType)
SAME_FILE = {
    "net/minecraft/world/level/block/entity/BeaconBlockEntity.java": (
        ("    private int getLevel() {", "    private int getEffectDuration() {"),
        ("this.getLevel(), this.getAmplification()", "this.getEffectDuration(), this.getAmplification()"),
    ),
    # CraftBukkit のフィールド player(Inventory)と vanilla のフィールド player(Player。spigot は難読化名のまま)。getBukkitView は持ち主の
    # Player しか使わないので、vanilla のフィールドから読む
    "net/minecraft/world/inventory/CraftingMenu.java": (
        ("new CraftInventoryView(this.player.player.getBukkitEntity(), inventory, this);",
         "new CraftInventoryView(this.player.getBukkitEntity(), inventory, this);"),),
    "net/minecraft/world/entity/AreaEffectCloud.java": (("    public String getType() {", "    public String getPotionType() {"),),
    "net/minecraft/world/entity/projectile/Arrow.java": (("    public String getType() {", "    public String getPotionType() {"),),
    "org/bukkit/craftbukkit/entity/CraftAreaEffectCloud.java": (
        ("CraftPotionUtil.toBukkit(this.getHandle().getType())", "CraftPotionUtil.toBukkit(this.getHandle().getPotionType())"),),
    "org/bukkit/craftbukkit/entity/CraftTippedArrow.java": (
        ("CraftPotionUtil.toBukkit(this.getHandle().getType())", "CraftPotionUtil.toBukkit(this.getHandle().getPotionType())"),),
}

# そのバージョンの Spigot と CraftBukkit にしか無い重なり(バージョンは SHIFU_VERSION。tools/make/env.sh が渡す)。
# 足りない行があると止まるので、バージョンで分ける
REGION_FILE = {
    # 1.14.1 の Spigot のフィールド file(File)と vanilla のフィールド file(RandomAccessFile。spigot は難読化名 c)。
    # File として読むところ(パスを書く、壊れたファイルを写す、大きすぎるチャンクのファイル名)だけを regionFile にする
    "net/minecraft/world/level/chunk/storage/RegionFile.java": (
        ("    final File file; // Paper - private -> package", "    final File regionFile; // Paper - private -> package"),
        ("        this.file = file; // Spigot // Paper - We need this earlier",
         "        this.regionFile = file; // Spigot // Paper - We need this earlier"),
        ("this.file.getAbsolutePath()", "this.regionFile.getAbsolutePath()"),
        ("this.file.getParentFile()", "this.regionFile.getParentFile()"),
        ("this.file.getName()", "this.regionFile.getName()"),
        ("this.file.toPath()", "this.regionFile.toPath()"),
    ),
    "net/minecraft/world/level/chunk/storage/RegionFileStorage.java": (("regionfile.file,", "regionfile.regionFile,"),),
}
DIMENSION_1_14 = {
    # 1.14 の CraftBukkit のフィールド ServerLevel.dimension(DimensionType)と vanilla のフィールド Level.dimension(Dimension。spigot は
    # worldProvider)。Shifu の ServerLevel は vanilla なので CraftBukkit のフィールドは無い。1.14.1 の CraftBukkit はフィールドを消して
    # getDimension().getType() から読むので、同じ形にする
    "net/minecraft/server/level/ServerPlayer.java": (
        ("this.dimension = ((ServerLevel) this.level).dimension;",
         "this.dimension = ((ServerLevel) this.level).getDimension().getType();"),
        ("dimensionmanager = worldserver1.dimension;", "dimensionmanager = worldserver1.getDimension().getType();"),
    ),
    "net/minecraft/server/MinecraftServer.java": (
        ("this.levels.put(world.dimension, world);", "this.levels.put(world.getDimension().getType(), world);"),),
    "net/minecraft/server/players/PlayerList.java": (
        ("((CraftWorld) newLoc.getWorld()).getHandle().dimension;",
         "((CraftWorld) newLoc.getWorld()).getHandle().dimension.getType();"),
        ("d3, world.dimension, world, packet);", "d3, world.dimension.getType(), world, packet);"),
    ),
    "net/minecraft/server/commands/ForceLoadCommand.java": (
        ("source.getLevel().dimension; // CraftBukkit", "source.getLevel().getDimension().getType(); // CraftBukkit"),),
    "net/minecraft/world/item/MapItem.java": (
        ("((ServerLevel) world).dimension)", "((ServerLevel) world).dimension.getType())"),
        ("((ServerLevel) world).dimension ==", "((ServerLevel) world).dimension.getType() =="),
    ),
    "org/bukkit/craftbukkit/CraftServer.java": (
        ("server.dimension.getId() + 1", "server.getDimension().getType().getId() + 1"),
        ("console.levels.put(internal.dimension, internal);", "console.levels.put(internal.getDimension().getType(), internal);"),
        ("console.levels.containsKey(handle.dimension)", "console.levels.containsKey(handle.getDimension().getType())"),
        ("if (handle.dimension == DimensionType.OVERWORLD)", "if (handle.getDimension().getType() == DimensionType.OVERWORLD)"),
        ("console.levels.remove(handle.dimension);", "console.levels.remove(handle.getDimension().getType());"),
    ),
    "org/bukkit/craftbukkit/entity/CraftEntity.java": (
        ("getHandle().dimension, new BlockPos(", "getHandle().getDimension().getType(), new BlockPos("),),
    "org/bukkit/craftbukkit/entity/CraftPlayer.java": (
        ("moveToWorld(entity, toWorld.dimension, true,", "moveToWorld(entity, toWorld.getDimension().getType(), true,"),),
    "org/bukkit/craftbukkit/event/CraftEventFactory.java": (
        ("world.getHandle().dimension != DimensionType.OVERWORLD", "world.getHandle().getDimension().getType() != DimensionType.OVERWORLD"),),
    "org/bukkit/craftbukkit/map/CraftMapView.java": (
        ("((CraftWorld) world).getHandle().dimension;", "((CraftWorld) world).getHandle().getDimension().getType();"),),
    "com/destroystokyo/paper/PaperWorldMap.java": (
        ("last.dimension.getId()+1", "last.dimension.getType().getId()+1"),
        ("this.get(((ServerLevel) value).dimension)", "this.get(((ServerLevel) value).dimension.getType())"),
        ("return iterator.next().dimension;", "return iterator.next().dimension.getType();"),
        ("new SimpleEntry<>(entry.dimension, entry)", "new SimpleEntry<>(entry.dimension.getType(), entry)"),
    ),
    # 同じ重なりで、setEnvironment は CraftBukkit のフィールド dimension を元に Dimension を差し替えていた。vanilla の
    # Level.dimension は final で、1.14.1 の CraftBukkit はこのメソッドを消した(1.14 にも呼び手は無い)
    "org/bukkit/craftbukkit/CraftWorld.java": (
        ("""            switch (env) {
                case NORMAL:
                    world.dimension = new NormalDimension(this.world, world.dimension);
                    break;
                case NETHER:
                    world.dimension = new NetherDimension(this.world, world.dimension);
                    break;
                case THE_END:
                    world.dimension = new TheEndDimension(this.world, world.dimension);
                    break;
            }
""", "            // Shifu - vanilla の Level.dimension は final なので Dimension は差し替えない\n"),),
    # Paper 1.14 のフィールド NodeEvaluator.world(Level)が、写したあとの引数 world(BlockGetter)に隠れる。getBlockIfLoaded は
    # 1.14 では LevelReader にあり、BlockGetter に移るのは 1.14.1 から
    "net/minecraft/world/level/pathfinder/WalkNodeEvaluator.java": (
        ("Block block = world.getBlockIfLoaded(new BlockPos(x, y - 1, z)); // Paper",
         "Block block = this.world.getBlockIfLoaded(new BlockPos(x, y - 1, z)); // Paper"),),
}
BY_VERSION = {
    "1.14": {**REGION_FILE, **DIMENSION_1_14},
    "1.14.1": REGION_FILE,
}


def fix_level(text):
    text = text.replace("    public CraftServer getServer() {", "    public CraftServer getCraftServer() {")
    return fix_self(text)


def fix_self(text):
    """Level と ServerLevel の中で、受け手を書かずに(または this で)呼ぶところ。"""
    return re.sub(r"(?<![\w$.])(this\.)?getServer\(\)\.(?=(?:" + "|".join(CRAFT_ONLY) + r")\b)",
                  r"\1getCraftServer().", text)


def fix_sgpli(text):
    text = text.replace("    private final org.bukkit.craftbukkit.CraftServer server;",
                        "    private final org.bukkit.craftbukkit.CraftServer cserver;")
    text = text.replace("        this.server = server.server;", "        this.cserver = server.server;")
    return re.sub(r"\bthis\.server\.(?=(?:" + "|".join(SGPLI_CRAFT) + r")\b)", "this.cserver.", text)


def fix_type_use(text):
    """checker framework の注釈(型の注釈)を、完全修飾の型名の前から単純名の前へ移す。

    Mercury は名前が重なる型を完全修飾で書く(adventure の Component と vanilla の Component)。
    型の注釈は `@Nullable net.minecraft.network.chat.Component` の形を取れず、javac が
    「scoping construct cannot be annotated with type-use annotation」で止める(AdventureComponent)。
    宣言の注釈(javax.annotation.Nullable)はその形でよいので、checker framework を import するファイルだけ見る。
    """
    for name in ("MonotonicNonNull", "Nullable", "NonNull"):
        if f"import org.checkerframework.checker.nullness.qual.{name};" in text:
            text = re.sub(r"(?<=[\s(,])@" + name + r" ((?:[a-z_]\w*\.)+)([A-Z]\w*)", r"\1@" + name + r" \2", text)

    return text


REPEATED = re.compile(r"\b(public|protected|private) \1 ")


def fix_repeated_modifiers(text):
    """重なった可視性の修飾子を 1 つにする。

    1.15.2 の ServerChunkCache は `private static final List<ChunkStatus> CHUNK_STATUSES = ...; public public static final
    List<ChunkStatus> getPossibleChunkStatuses() { ... } // Paper - OBFHELPER` の形で写った(1 行にフィールドと別名を並べた行で、
    後ろのメソッドの public が 2 つになり、前のフィールドは private のまま。26 ファイル 56 行)。javac は「repeated modifier」で止める
    """
    return REPEATED.sub(r"\1 ", text)


def fix_all(text):
    text = fix_repeated_modifiers(text)
    text = fix_type_use(text)
    text = LEVEL_CALL.sub(r"\1.getCraftServer().", text)
    text = LEVEL_ASSIGN.sub(r"\1\2\3.getCraftServer();", text)
    return ENTITY_GET.sub(r"CraftEntity.getEntity(\1.getCraftServer(),", text)


def main():
    root = sys.argv[1]
    write = "--write" in sys.argv
    same = {**SAME_FILE, **BY_VERSION.get(os.environ.get("SHIFU_VERSION", ""), {})}
    changed = 0

    for top, _, names in os.walk(root):
        for name in names:
            if not name.endswith(".java"):
                continue

            path = os.path.join(top, name)
            rel = os.path.relpath(path, root).replace(os.sep, "/")
            text = io.open(path, encoding="utf-8", newline="").read()
            new = fix_all(text)

            if rel == "net/minecraft/world/level/Level.java":
                new = fix_level(new)
            elif rel == "net/minecraft/server/level/ServerLevel.java":
                new = fix_self(new)
            elif rel == "net/minecraft/server/network/ServerGamePacketListenerImpl.java":
                new = fix_sgpli(new)

            for old_text, new_text in same.get(rel, ()):
                if old_text not in new and new_text not in new:
                    raise SystemExit(f"{rel}: 替える行が無い: {old_text}")

                new = new.replace(old_text, new_text)

            if new == text:
                continue

            count = sum(1 for a, b in zip(text.split("\n"), new.split("\n")) if a != b)
            changed += count
            print(f"  {rel}: {count} 行")

            if write:
                io.open(path, "w", encoding="utf-8", newline="").write(new)

    print(f"替えた行: {changed}" + ("" if write else "(--write でまだ書いていない)"))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
