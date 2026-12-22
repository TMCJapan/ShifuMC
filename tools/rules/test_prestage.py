import os
import shutil
import tempfile
import unittest

import migrate_pre
import prestage
import rulefile

FOO = """\
package a;

public class Foo {
    private int count;
    final String name = "x";

    void tick() {
    }

    static class Inner {
    }
}
"""

ACCESS = """\
# Foo を広げる
file: a/Foo.java
line:
        private int count;

file: a/Foo.java
line @..1.20.6:
        void tick() {
line @1.21..:
        void tick2() {

versions: 1.21..
file: a/Foo.java
unfinal:
        final String name = "x";
"""

HAND = """\
// 自前で書いた追加
// Foo.shifuValue
    public int shifuValue() {
        return this.count;
    }

// Foo.shifuOld @..1.20.6
    public void shifuOld() {
    }
"""

SHIM = """\
// Foo.shifuValue
    public int shifuValue() {
        return 0;
    }

// Foo.paperThing
    public void paperThing() {
    }

// Foo.count
    public int count;
"""


class FormatCTest(unittest.TestCase):
    def test_line_variants_by_range(self):
        rules = rulefile.parse(ACCESS, "access/foo.rules")

        self.assertEqual(rules[1].select("1.20.6").anchor, ["    void tick() {"])
        self.assertEqual(rules[1].select("1.21").anchor, ["    void tick2() {"])
        self.assertFalse(rules[2].applies("1.20.6"))
        self.assertEqual(rules[2].select("1.21").head, "unfinal")

    def test_access_field_is_one_line(self):
        rules = rulefile.parse("file: a/Foo.java\nline:\n    int a;\n    int b;\n", "access/x.rules")

        self.assertEqual(len(rulefile.lint(rules)), 1)


class FormatDTest(unittest.TestCase):
    def test_marks_and_ranges(self):
        blocks = rulefile.parse_add(HAND, "hand/a/Foo.java.add")

        self.assertEqual([b.name for b in blocks], ["shifuValue", "shifuOld"])
        self.assertTrue(blocks[1].covers("1.20.6"))
        self.assertFalse(blocks[1].covers("1.21"))
        self.assertEqual(blocks[0].target, "a/Foo.java")
        self.assertEqual(blocks[0].id, "hand/a/Foo.java.add#Foo.shifuValue")

    def test_repeated_mark_gets_index(self):
        text = "// Foo.x @..1.20\n    int x;\n// Foo.x @1.20.1..\n    long x;\n"
        blocks = rulefile.parse_add(text, "hand/a/Foo.java.add")

        self.assertEqual([b.id[-2:] for b in blocks], ["#1", "#2"])

    def test_column_zero_comment_is_not_body(self):
        blocks = rulefile.parse_add("// Foo.x\n// note\n    int x;\n", "hand/a/Foo.java.add")

        self.assertEqual(blocks[0].lines, ["    int x;", ""])


class Workspace(unittest.TestCase):
    def setUp(self):
        self.root = tempfile.mkdtemp()
        self.patches = os.path.join(self.root, "patches")
        self.tree = os.path.join(self.root, "tree")
        self.put(self.tree, "a/Foo.java", FOO)
        self.put(self.patches, "access/foo.rules", ACCESS)
        self.put(self.patches, "hand/a/Foo.java.add", HAND)
        self.put(self.patches, "shim/a/Foo.java.add", SHIM)
        os.makedirs(os.path.join(self.patches, "narrow"))

    def tearDown(self):
        shutil.rmtree(self.root)

    def put(self, root, rel, text):
        path = os.path.join(root, rel)
        os.makedirs(os.path.dirname(path), exist_ok=True)

        with open(path, "w", encoding="utf-8", newline="\n") as handle:
            handle.write(text)

    def chosen(self, version, sources=()):
        return prestage.selected(prestage.load_rules(self.patches), version, sources)

    def text(self):
        with open(os.path.join(self.tree, "a", "Foo.java"), encoding="utf-8") as handle:
            return handle.read()


class RunTest(Workspace):
    def test_resolve_then_apply(self):
        found, tree = prestage.run(self.tree, self.chosen("1.20.6"))
        by_id = {entry.id: entry for entry in found}

        self.assertEqual(by_id["access/foo.rules#1"].lines, [4])
        # shim は hand と access(count)に譲る
        self.assertEqual(by_id["shim/a/Foo.java.add#Foo.shifuValue"].skip, "yield")
        self.assertEqual(by_id["shim/a/Foo.java.add#Foo.count"].skip, "yield")
        self.assertIsNone(by_id["shim/a/Foo.java.add#Foo.paperThing"].skip)
        self.assertIn("hand/a/Foo.java.add#Foo.shifuOld", by_id)

        lock = prestage.format_lock("1.20.6", found)
        entries = prestage.parse_lock(lock)

        self.assertEqual([e.key() for e in entries], [e.key() for e in found])

        _, applied = prestage.run(self.tree, self.chosen("1.20.6"), entries)
        prestage.write(applied)
        out = self.text()

        self.assertIn("    public int count;", out)
        self.assertIn("    public void tick() {", out)
        self.assertIn("    public void paperThing() {", out)
        self.assertIn("return this.count;", out)
        self.assertNotIn("return 0;", out)
        self.assertLess(out.index("paperThing"), out.index("shifuValue"))

    def test_range_picks_variant(self):
        self.put(self.tree, "a/Foo.java", FOO.replace("void tick()", "void tick2()"))
        found, _ = prestage.run(self.tree, self.chosen("1.21"))
        ids = {entry.id for entry in found}

        self.assertIn("access/foo.rules#3", ids)
        self.assertNotIn("hand/a/Foo.java.add#Foo.shifuOld", ids)

    def test_apply_stops_when_tree_differs(self):
        found, _ = prestage.run(self.tree, self.chosen("1.20.6"))
        entries = prestage.parse_lock(prestage.format_lock("1.20.6", found))
        self.put(self.tree, "a/Foo.java", FOO.replace("    }\n}", "    }\n\n    int other;\n}"))

        with self.assertRaises(LookupError):
            prestage.run(self.tree, self.chosen("1.20.6"), entries)

    def test_lenient_skips_narrow_that_misses(self):
        # 2 つ目は shim が写す本体(paperThing)の中を狭める。本体が木にまだ無ければ当たらない
        self.put(self.patches, "narrow/foo.rules", """file: a/Foo.java
replace:
    final String name = "x";
with:
    final String name = "y";

file: a/Foo.java
replace:
    Object paperBody;
with:
    String paperBody;
""")

        with self.assertRaises(LookupError):
            prestage.run(self.tree, self.chosen("1.20.6"))

        found, tree = prestage.run(self.tree, self.chosen("1.20.6"), lenient=True)
        ids = {entry.id for entry in found}

        self.assertIn("narrow/foo.rules#1", ids)
        self.assertNotIn("narrow/foo.rules#2", ids)
        self.assertIn('final String name = "y";', tree.get("a/Foo.java"))

    def test_access_count_mismatch_stops(self):
        self.put(self.tree, "a/Foo.java", FOO.replace("    private int count;\n", ""))

        with self.assertRaises(LookupError):
            prestage.run(self.tree, self.chosen("1.20.6"))

    def test_old_adds_look_at_whole_file(self):
        # 26.1.1 から 26.3 は、塊の宣言の行がファイルのどこか(入れ子の型の中でも)にあれば足さない
        lines = FOO.replace("    static class Inner {\n", "    static class Inner {\n        public void paperThing() {\n").split("\n")
        block = rulefile.parse_add("// Foo.paperThing\n    public void paperThing() {\n    }\n", "shim/a/Foo.java.add")

        self.assertEqual(prestage.place_adds(lines, block, set(), old=True)[0], [(None, "exists")])
        self.assertIsNotNone(prestage.place_adds(lines, block, set())[0][0][0])
        self.assertIn("26.3", prestage.OLD_ADDS)
        self.assertNotIn("26.4.1", prestage.OLD_ADDS)


class SourcesTest(Workspace):
    def test_round_trip_and_restore(self):
        text = ["    // 読んだ位置: Paper-Server HEAD abc1234 src/main/java/a/Foo.java:10"]
        one = prestage.Source("hand/a/Foo.java.add#Foo.shifuValue", 1, ["abc1234def Paper-Server/src/main/java/a/Foo.java:10"],
                              text)
        lock = prestage.format_sources("1.20.6", [one])
        back = prestage.parse_sources(lock)

        self.assertEqual((back[0].id, back[0].at, back[0].reads, back[0].text), (one.id, one.at, one.reads, one.text))

        hand = self.chosen("1.20.6", back)["hand"][0]

        self.assertEqual(hand.lines[1], text[0])
        self.assertEqual(hand.lines[0], "    public int shifuValue() {")

    def test_unknown_block_is_an_error(self):
        one = prestage.Source("hand/a/Foo.java.add#Foo.gone", 0, [], ["    // 読んだ位置: x"])

        with self.assertRaises(ValueError):
            self.chosen("1.20.6", [one])


class MigrateTest(unittest.TestCase):
    VERSIONS = ["1.20.5", "1.20.6", "1.21", "1.21.1"]

    def test_merge_keeps_each_order(self):
        sequences = [("b", [("x", 1), ("z", 2)]), ("a", [("x", 3), ("y", 4), ("z", 5)])]
        merged = migrate_pre.merge(sequences)

        self.assertEqual([key for key, _ in merged], ["x", "y", "z"])
        self.assertEqual(merged[1][1], {"a": 4})

    def test_range_ends_open(self):
        self.assertIsNone(rulefile.covering(self.VERSIONS, self.VERSIONS))
        self.assertEqual(str(rulefile.covering(["1.20.6", "1.21"], self.VERSIONS)), "1.20.6..1.21")
        self.assertEqual(str(rulefile.covering(["1.21", "1.21.1"], self.VERSIONS)), "1.21..")
        self.assertEqual(str(rulefile.covering(["1.20.6"], self.VERSIONS)), "1.20.6")
        self.assertEqual(migrate_pre.runs({"1.20.5", "1.21"}, self.VERSIONS), [["1.20.5"], ["1.21"]])

    def test_range_with_gap(self):
        self.assertEqual(str(rulefile.covering(["1.20.5", "1.21"], self.VERSIONS)), "..1.20.5,1.21")
        self.assertEqual(str(rulefile.covering(["1.20.5", "1.21", "1.21.1"], self.VERSIONS)), "..1.20.5,1.21..")

    def test_access_merges_variants(self):
        old = "# head\nfile: a/Foo.java\nline:\n    private int count;\n"
        new = "# head\nfile: a/Foo.java\nline:\n    private long count;\n"
        per = {v: {"access/foo.rules": migrate_pre.read_access(old if v < "1.21" else new)} for v in self.VERSIONS}
        head, rules, tail = migrate_pre.unify_access(per, self.VERSIONS)["access/foo.rules"]
        text = migrate_pre.write_access(head, rules, tail, self.VERSIONS)
        parsed = rulefile.parse(text, "access/foo.rules")

        self.assertEqual(len(parsed), 1)
        self.assertEqual(parsed[0].select("1.20.6").anchor, ["    private int count;"])
        self.assertEqual(parsed[0].select("1.21.1").anchor, ["    private long count;"])

    def test_access_variant_in_separate_versions(self):
        # 1.20.5 と 1.21.. は同じ宣言で、間の 1.20.6 だけ違う。line は 1 つの variant にまとめる
        one = "file: a/Foo.java\nline:\n    private int count;\n"
        two = "file: a/Foo.java\nline:\n    private long count;\n"
        per = {v: {"access/foo.rules": migrate_pre.read_access(two if v == "1.20.6" else one)} for v in self.VERSIONS}
        head, rules, tail = migrate_pre.unify_access(per, self.VERSIONS)["access/foo.rules"]
        text = migrate_pre.write_access(head, rules, tail, self.VERSIONS)
        parsed = rulefile.parse(text, "access/foo.rules")

        self.assertEqual(len(parsed), 1)
        self.assertIn("line @..1.20.5,1.21..:", text)
        self.assertEqual([parsed[0].select(v).anchor for v in self.VERSIONS],
                         [["    private int count;"], ["    private long count;"],
                          ["    private int count;"], ["    private int count;"]])

    def test_add_blocks_in_separate_versions(self):
        # 1.20.6 だけ本体が違う塊は前後のバージョンの塊と分け、前後は 1 つの塊にまとめる。説明のコメントは
        # 一番新しいバージョンのものにそろえる
        texts = {v: "// A.x\n    // 説明 " + v + "\n    int x;\n" for v in self.VERSIONS}
        texts["1.20.6"] = "// A.x\n    long x;\n"
        per = {v: {"shim/a/A.java.add": t} for v, t in texts.items()}
        unified, _, _ = migrate_pre.unify_adds("shim", per, self.VERSIONS, {})
        head, entries = unified["shim/a/A.java.add"]
        text = migrate_pre.write_add(head, entries, self.VERSIONS)
        blocks = rulefile.parse_add(text, "shim/a/A.java.add")

        self.assertEqual(text, "// A.x @..1.20.5,1.21..\n    // 説明 1.21.1\n    int x;\n\n"
                               "// A.x @1.20.6\n    long x;\n")

        for v in self.VERSIONS:
            (block,) = [b for b in blocks if b.covers(v)]
            self.assertEqual(migrate_pre.code_of(block.lines), ("    long x;",) if v == "1.20.6" else ("    int x;",))

    def test_mentioned_versions(self):
        self.assertEqual(migrate_pre.mentioned("1.20.6〜1.21 で同じ", self.VERSIONS), {"1.20.6", "1.21"})
        self.assertEqual(migrate_pre.mentioned("1.21 から", self.VERSIONS), {"1.21", "1.21.1"})
        self.assertEqual(migrate_pre.mentioned("1.21 より前", self.VERSIONS), {"1.20.5", "1.20.6"})
        self.assertEqual(migrate_pre.mentioned("1.20.6 の vanilla", self.VERSIONS), {"1.20.6"})

    def test_read_position_unit(self):
        span = ["    public void a() {",
                "    // 読んだ位置: Paper-Server HEAD abc1234 src/main/java/a/Foo.java:10-12",
                "    //           vanilla-src/minecraft/java def5678 a/Foo.java:3、5",
                "    // 説明のコメント",
                "    }"]
        units = migrate_pre.units_in(span)

        self.assertEqual(units, [(1, 3)])
        self.assertEqual(migrate_pre.parse_unit(span[1:3]),
                         [("Paper-Server", "abc1234", "src/main/java/a/Foo.java", "10-12", None),
                          (None, "def5678", "vanilla-src/minecraft/java/a/Foo.java", "3、5", None)])

    def test_unreadable_position_is_none(self):
        self.assertIsNone(migrate_pre.parse_unit(["    // 読んだ位置: brigadier 1.2.9 を javap で読んだ"]))

    def test_skip_lines_get_ranges(self):
        per = {v: {"shim-skip.txt": "a/Foo.java Foo.x\n" + ("a/Foo.java Foo.y\n" if v >= "1.21" else "")}
               for v in self.VERSIONS}
        text = migrate_pre.unify_skips(per, self.VERSIONS)

        self.assertEqual(text, "a/Foo.java Foo.x\na/Foo.java Foo.y @1.21..\n")


if __name__ == "__main__":
    unittest.main()
