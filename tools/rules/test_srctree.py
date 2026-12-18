import collections
import os
import tempfile
import unittest

import migrate_src
import prestage
import srctree

FOO = """\
// Foo.java @1.20..
package a;

import a.B;
// @..1.20.4
import a.C;
// @end

// a.Foo @..1.20.4
/** 古い説明。 */
// a.Foo @1.20.5..
/** 新しい説明。 */
public final class Foo {
    static final String VERSION = "$mc";
    static final String NAME = "adventure$mc";

    // Foo.tick @..1.20.4
    /** 1.20.4 まで。 */
    void tick() {
        old();
    }

    // Foo.tick @1.20.5..
    void tick() {
        // 読んだ位置の前
        now();
    }

    // Foo.size @1.21
    int size;

    void rest() {
    }
// @1.21..
    // 1.21 からのメモ
// @end
}
"""


class ParseTest(unittest.TestCase):
    def test_members(self):
        lines = FOO.split("\n")[1:]
        segments = srctree.parse_java(lines)
        members = [s for s in segments if isinstance(s, srctree.Member)]

        self.assertEqual([(m.kind, m.owner, m.name) for m in members],
                         [("header", "a", "Foo"), ("member", "Foo", "VERSION"), ("member", "Foo", "NAME"),
                          ("member", "Foo", "tick"), ("member", "Foo", "tick"), ("member", "Foo", "size"),
                          ("member", "Foo", "rest")])
        self.assertEqual([line for s in segments for line in s.lines], lines)

    def test_blank_before_member_goes_with_member(self):
        lines = ["class A {", "    int a;", "", "    // note", "", "    /** x */", "    int b;", "}"]
        segments = srctree.parse_java(lines)

        self.assertEqual(segments[-2].lines, ["", "    /** x */", "    int b;"])
        self.assertEqual(segments[-3].lines, ["", "    // note"])

    def test_names(self):
        self.assertEqual(srctree.member_name("private static final Map<String, List<Rule>> RULES = Map.of();"),
                         "RULES")
        self.assertEqual(srctree.member_name("@Override public <T> T get(final Class<T> type) {"), "get")
        self.assertEqual(srctree.member_name("@SuppressWarnings(\"x\") private Foo() {"), "Foo")
        self.assertEqual(srctree.member_name("static {"), "static")
        self.assertEqual(srctree.member_name("private record Pair(int a, int b) {"), "Pair")
        self.assertEqual(srctree.member_name("int a, b;"), "a")

    def test_text_block(self):
        lines = ['class A {', '    String s = """', '        { not a brace', '        """;', '}']

        self.assertEqual([s.name for s in srctree.parse_java(lines) if isinstance(s, srctree.Member)], ["s"])


class RenderTest(unittest.TestCase):
    def source(self):
        return srctree.read_source("src/event/java/a/Foo.java", FOO)

    def test_file_range(self):
        self.assertIsNone(srctree.render(self.source(), "1.19.4", "1.19.4"))
        self.assertIsNotNone(srctree.render(self.source(), "1.20", "1.20"))

    def test_variants(self):
        old = srctree.render(self.source(), "1.20.4", "1.20.4")
        new = srctree.render(self.source(), "1.21", "1.21")

        self.assertIn("import a.C;", old)
        self.assertNotIn("import a.C;", new)
        self.assertIn("/** 古い説明。 */\npublic final class Foo {", old)
        self.assertIn("/** 新しい説明。 */\npublic final class Foo {", new)
        self.assertIn("old();", old)
        self.assertNotIn("now();", old)
        self.assertIn("now();", new)
        self.assertNotIn("// Foo.", new)
        self.assertNotIn("// @", new)

    def test_blank_line_goes_with_member(self):
        text = srctree.render(self.source(), "1.21.1", "1.21.1")

        self.assertIn("        now();\n    }\n\n    void rest() {", text)
        self.assertIn("    int size;\n\n    void rest() {", srctree.render(self.source(), "1.21", "1.21"))

    def test_line_range(self):
        self.assertIn("// 1.21 からのメモ", srctree.render(self.source(), "1.21", "1.21"))
        self.assertNotIn("// 1.21 からのメモ", srctree.render(self.source(), "1.20.6", "1.20.6"))

    def test_placeholder(self):
        text = srctree.render(self.source(), "1.21", "1.21")

        self.assertIn('VERSION = "1.21";', text)
        self.assertIn('NAME = "adventure$mc";', text)

    def test_not_java(self):
        source = srctree.read_source("shifu-events/build.gradle.kts", "a\n// @1.21..\nb\n// @end\nc\n")

        self.assertEqual(srctree.render(source, "1.20", "1.20"), "a\nc\n")
        self.assertEqual(srctree.render(source, "1.21", "1.21"), "a\nb\nc\n")


class RestoreTest(unittest.TestCase):
    def test_restore(self):
        sources = {"src/event/java/a/Foo.java": srctree.read_source("src/event/java/a/Foo.java", FOO)}
        entries = [prestage.Source("src/event/java/a/Foo.java#Foo.tick#2", 3, ["x"], ["        // 読んだ位置: x"]),
                   prestage.Source("src/event/java/a/Foo.java#a.Foo#1", 0, ["y"], ["// 読んだ位置: y"])]
        srctree.restore(sources, entries)
        text = srctree.render(sources["src/event/java/a/Foo.java"], "1.21", "1.21")

        self.assertIn("        // 読んだ位置の前\n        // 読んだ位置: x\n        now();", text)
        self.assertNotIn("読んだ位置: y", text)
        self.assertIn("// 読んだ位置: y", srctree.render(sources["src/event/java/a/Foo.java"], "1.20", "1.20"))

    def test_missing(self):
        sources = {"src/event/java/a/Foo.java": srctree.read_source("src/event/java/a/Foo.java", FOO)}

        with self.assertRaises(ValueError):
            srctree.restore(sources, [prestage.Source("src/event/java/a/Foo.java#Foo.nope", 0, [], ["x"])])

        with self.assertRaises(ValueError):
            srctree.restore(sources, [prestage.Source("src/event/java/a/Foo.java#Foo.size", 9, [], ["x"])])

    def test_is_src(self):
        self.assertTrue(srctree.is_src(prestage.Source("src/event/java/a/Foo.java#Foo.a", 0, [], [])))
        self.assertFalse(srctree.is_src(prestage.Source("hand/net/minecraft/A.java.add#A.a", 0, [], [])))


class LintTest(unittest.TestCase):
    def test_wrong_name(self):
        with self.assertRaises(ValueError):
            srctree.read_source("a/Foo.java", "class Foo {\n// Foo.other @1.21..\n    int size;\n}\n")

    def test_mark_not_first(self):
        with self.assertRaises(ValueError):
            srctree.read_source("a/Foo.java", "class Foo {\n    /** x */\n// Foo.size @1.21..\n    int size;\n}\n")

    def test_bad_range(self):
        with self.assertRaises(ValueError):
            srctree.read_source("a/Foo.java", "class Foo {\n// Foo.size @1.21..1.20\n    int size;\n}\n")

    def test_tree(self):
        with tempfile.TemporaryDirectory() as root:
            folder = os.path.join(root, "src", "event", "java", "a")
            os.makedirs(folder)

            with open(os.path.join(folder, "Foo.java"), "w", encoding="utf-8", newline="\n") as handle:
                handle.write(FOO)

            good = prestage.Source("src/event/java/a/Foo.java#Foo.size", 2, [], ["x"])
            bad = prestage.Source("src/event/java/a/Foo.java#Foo.gone", 0, [], ["x"])

            self.assertEqual(srctree.lint(root, {"1.21": [good]}), [])
            self.assertEqual(len(srctree.lint(root, {"1.21": [bad]})), 1)

            out = os.path.join(root, "out")
            self.assertEqual(srctree.write_tree(root, "1.21", "1.21", [good], out), 1)

            with open(os.path.join(out, "src", "event", "java", "a", "Foo.java"), encoding="utf-8") as handle:
                self.assertIn("    int size;\nx\n", handle.read())

            self.assertEqual(srctree.write_tree(root, "1.19", "1.19", [], os.path.join(root, "out2")), 0)


class MigrateTest(unittest.TestCase):
    VERSIONS = ["1.14", "1.14.1", "1.14.2", "1.15"]

    def unify(self, texts, path="src/event/java/a/Foo.java"):
        stats = collections.Counter()
        notes = collections.defaultdict(list)
        text, ids = migrate_src.unify_file(path, texts, self.VERSIONS, None, [], stats, notes)
        source = srctree.read_source(path, text)

        return text, source, stats

    def test_rephrase(self):
        self.assertEqual(migrate_src.rephrase(["    // X は \0 の Paper API に無い"]), ["    // X は Paper API に無い"])
        self.assertEqual(migrate_src.rephrase([" * 読んだ位置(Paper \0): a/B.java"]), [" * 読んだ位置: a/B.java"])
        self.assertEqual(migrate_src.rephrase([" * Paper \0 と同じ"]), [" * Paper と同じ"])
        self.assertIsNone(migrate_src.rephrase([" * 1.16.1、\0)"]))

    def test_round_trip(self):
        texts = {}

        for version in self.VERSIONS:
            extra = "    void added() {\n    }\n\n" if version != "1.14" else ""
            body = "old();" if version.startswith("1.14") else "now();"
            texts[version] = (f"package a;\n\n/** Foo。 */\nclass Foo {{\n{extra}"
                              f"    // Bar は {version} の Paper API に無い\n\n"
                              f"    void tick() {{\n        {body}\n    }}\n}}\n")

        text, source, stats = self.unify(texts)

        for version in self.VERSIONS:
            got = srctree.render(source, version, version)
            want = texts[version].replace(f"は {version} の Paper", "は Paper")
            self.assertEqual(got, want, version)

        self.assertIn("// Foo.added @1.14.1..", text)
        self.assertIn("// Foo.tick @..1.14.2", text)
        self.assertEqual(text.count("Bar は Paper API に無い"), 1)
        self.assertEqual(stats["コメント: バージョンの名前を消して 1 つにした塊"], 1)

    def test_meaning_kept_apart(self):
        texts = {v: f"class Foo {{\n    /** {'古い' if v < '1.15' else '新しい'}。 */\n    void a() {{\n    }}\n}}\n"
                 for v in self.VERSIONS}
        text, source, stats = self.unify(texts)

        self.assertIn("// Foo.a @..1.14.2\n    /** 古い。 */", text)
        self.assertIn("// Foo.a @1.15..\n    /** 新しい。 */", text)
        self.assertEqual(srctree.render(source, "1.14.1", "1.14.1"), texts["1.14.1"])

    def test_placeholder(self):
        texts = {v: f'class Main {{\n    static final String V = "{v}";\n}}\n' for v in self.VERSIONS}
        text, source, _ = self.unify(texts, "shifu-bootstrap/src/main/java/a/Main.java")

        self.assertIn('V = "$mc";', text)
        self.assertEqual(srctree.render(source, "1.15", "1.15"), texts["1.15"])

    def test_file_range(self):
        texts = {v: "class Foo {\n}\n" for v in self.VERSIONS[1:3]}
        text, source, _ = self.unify(texts)

        self.assertTrue(text.startswith("// Foo.java @1.14.1..1.14.2\n"))
        self.assertIsNone(srctree.render(source, "1.15", "1.15"))


if __name__ == "__main__":
    unittest.main()
