import os
import tempfile
import unittest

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

            out = os.path.join(root, "out")
            self.assertEqual(srctree.write_tree(root, "1.21", "1.21", out), 1)

            with open(os.path.join(out, "src", "event", "java", "a", "Foo.java"), encoding="utf-8") as handle:
                self.assertIn("    int size;\n", handle.read())

            self.assertEqual(srctree.write_tree(root, "1.19", "1.19", os.path.join(root, "out2")), 0)


if __name__ == "__main__":
    unittest.main()
