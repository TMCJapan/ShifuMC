## 何を変えたか

<!-- 1〜3 行。どこに何を足したか。 -->

## なぜ

<!-- 直したい挙動、または動かなかった MOD / プラグイン。 -->

## vanilla の行

- [ ] 触っていない
- [ ] 触った(`patches/access` / `patches/decompile` / `patches/expr` のどれか)
- [ ] 触った(上の 3 つ以外。理由を下に書く)

<!-- 3 つ以外の場合、なぜ追加では届かないかを書く。 -->

## 通したもの

- [ ] `python -m pytest -q tools`
- [ ] `python tools/shifu.py lint` と `python tools/shifu.py fmt --check`
- [ ] 変えたバージョンの `sh tools/make/build.sh <バージョン>`(バージョンを書く: )

## 他の実装を読んだ場合

<!-- 読んだ位置を `repo@tag path/To/File.java:行` の形で残す。推測で書かない。 -->
