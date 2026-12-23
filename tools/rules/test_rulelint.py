import os
import tempfile
import unittest

import rulefile
import rulelint
import srctree

VERSIONS = ["1.20", "1.20.1", "1.20.4", "1.21"]


class RulesTest(unittest.TestCase):
    def problems(self, text):
        return rulelint.rules(rulefile.parse(text, "a.rules"), VERSIONS)

    def one(self, text, *words):
        problems = self.problems(text)
        self.assertEqual(len(problems), 1, problems)

        for word in words:
            self.assertIn(word, problems[0])

    def test_clean(self):
        self.assertEqual(self.problems("versions: 1.20.1..\nfile: a/A.java\nanchor @..1.20.4:\n    a\n"
                                       "anchor @1.21..:\n    b\ninsert:\n    c\n"), [])

    def test_unused(self):
        self.one("versions: 1.20.1\nfile: a/A.java\nanchor @..1.20.1:\n    a\nanchor @1.21:\n    b\n",
                 "a.rules:5", "anchor", "使われない")
        self.assertIn("a.rules#1: どのバージョンにも当たらない",
                      self.problems("versions: 1.20.2..1.20.3\nfile: a/A.java\nanchor:\n    a\n"))

    def test_range_end_is_not_a_version(self):
        self.one("versions: ..1.20.3\nfile: a/A.java\nanchor:\n    a\n", "a.rules#1", "1.20.3")
        self.one("file @..1.20.2: a/A.java\nfile @1.20.4..: a/B.java\nanchor:\n    a\n", "a.rules:1", "1.20.2")

    def test_same_variants(self):
        self.one("file: a/A.java\nanchor @..1.20.1:\n    a\nanchor @1.20.4:\n    b\nanchor @1.21..:\n        a\n",
                 "a.rules:6", "a.rules:2", "同じ中身")

    def test_file_variant_used_by_a_later_rule(self):
        self.assertEqual(self.problems("versions: ..1.20.4\nfile @..1.20.4: a/A.java\nfile @1.21..: a/B.java\n"
                                       "anchor:\n    a\nversions: 1.21..\nanchor:\n    b\n"), [])

    def test_missing_with(self):
        head = "file: a/A.java\nreplace:\n    a\n"
        self.one(head + "with @..1.20.4:\n    b\n", "a.rules:2", "1.21")
        # with を書かない rule と、空の with は削除
        self.assertEqual(self.problems(head), [])
        self.assertEqual(self.problems(head + "with @..1.20.4:\n    b\nwith @1.21..:\n"), [])


class BlocksTest(unittest.TestCase):
    def test_add(self):
        blocks = rulefile.parse_add("// A.x @1.20.2..1.20.3\n    int x;\n// A.y @..1.20.4\n    int y;\n", "hand/A.java.add")
        problems = rulelint.adds(blocks, VERSIONS)

        self.assertEqual(len(problems), 3)
        self.assertTrue(all("hand/A.java.add:1" in one for one in problems))

    def test_src(self):
        text = "// A.java @..1.20.3\npackage a;\nclass A {\n    // A.x @1.20.1..\n    int x;\n}\n"
        problems = rulelint.sources({"src/event/A.java": srctree.read_source("src/event/A.java", text)}, VERSIONS)

        self.assertEqual(len(problems), 1)
        self.assertIn("1.20.3", problems[0])


class PathsTest(unittest.TestCase):
    def test_paths(self):
        with tempfile.TemporaryDirectory() as root:
            for name, text in {
                "tools/rules/fmt.py": "",
                "patches/events/a.rules": "# tools/rules/fmt.py と tools/gone.py が出したもの\n"
                                          "# paper-server/patches/sources/a.patch、patches/sources/a.patch:12、patches/sources\n"
                                          "file: a/A.java\nanchor:\n    foo(); // docs/GONE.md。\n",
                "src/event/A.java": "/** {@code patches/events/a.rules}。{@code patches/events/b.rules}\n"
                                    " * src/main/java/A.java */\nString x = \"tools/none.py\";\n",
            }.items():
                path = os.path.join(root, name)
                os.makedirs(os.path.dirname(path), exist_ok=True)

                with open(path, "w", encoding="utf-8") as handle:
                    handle.write(text)

            self.assertEqual(rulelint.paths(root), [
                "patches/events/a.rules:1: tools/gone.py が無い",
                "patches/events/a.rules:5: docs/GONE.md が無い",
                "src/event/A.java:1: patches/events/b.rules が無い"])


if __name__ == "__main__":
    unittest.main()
