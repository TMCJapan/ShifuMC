import os
import shutil
import tempfile
import unittest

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

    def chosen(self, version):
        return prestage.selected(prestage.load_rules(self.patches), version)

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
        # 2 つ目は shim が写す本体(paperThing)の中を狭める。本体がツリーにまだ無ければ当たらない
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
        # 26.1.1 から 26.3 は、ブロックの宣言の行がファイルのどこか(入れ子の型の中でも)にあれば足さない
        lines = FOO.replace("    static class Inner {\n", "    static class Inner {\n        public void paperThing() {\n").split("\n")
        block = rulefile.parse_add("// Foo.paperThing\n    public void paperThing() {\n    }\n", "shim/a/Foo.java.add")

        self.assertEqual(prestage.place_adds(lines, block, set(), old=True)[0], [(None, "exists")])
        self.assertIsNotNone(prestage.place_adds(lines, block, set())[0][0][0])
        self.assertIn("26.3", prestage.OLD_ADDS)
        self.assertNotIn("26.4.1", prestage.OLD_ADDS)


if __name__ == "__main__":
    unittest.main()
