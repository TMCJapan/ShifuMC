import os
import sys
import tempfile
import unittest

import fmt

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))

import shifu  # noqa: E402

VERSIONS = ["1.20", "1.20.1", "1.20.2", "1.20.4", "1.21", "1.21.1", "1.21.3"]


class RulesTest(unittest.TestCase):
    def check(self, before, after):
        self.assertEqual(fmt.format_text(before, "events/a.rules", VERSIONS), after)
        self.assertEqual(fmt.format_text(after, "events/a.rules", VERSIONS), after)

    def test_blank_lines(self):
        self.check("""\

# ファイルの説明


# rule の説明
file: a/A.java
anchor:

    foo();  

insert:
    bar();

    baz();


# 次の rule

file: a/B.java
anchor @..1.20.4:
    foo();
anchor @1.21..:
    x();
# 終わりの説明


""", """\
# ファイルの説明

# rule の説明
file: a/A.java
anchor:
    foo();
insert:
    bar();

    baz();

# 次の rule

file: a/B.java
anchor @..1.20.4:
    foo();
anchor @1.21..:
    x();

# 終わりの説明
""")

    def test_blank_line_between_rules(self):
        self.check("file: a/A.java\nanchor:\n    a\ninsert:\n    b\nanchor:\n    c\nversions: 1.21..\nanchor:\n    d\n",
                   "file: a/A.java\nanchor:\n    a\ninsert:\n    b\n\nanchor:\n    c\n\n"
                   "versions: 1.21..\nanchor:\n    d\n")

    def test_indent(self):
        # anchor、replace、with は共通のインデントを落とす。insert のインデントはツリーに入るインデントなので残す
        self.check("""\
file: a/A.java
anchor:
            foo();
              bar();
insert:
        baz();

replace:
        foo();
with:
        if (x) {

            foo();
        }
""", """\
file: a/A.java
anchor:
    foo();
      bar();
insert:
        baz();

replace:
    foo();
with:
    if (x) {

        foo();
    }
""")

    def test_access_indent_stays(self):
        text = "file: a/A.java\nline:\n        private int x;\n\nunfinal:\n        private final int y;\n"
        self.check(text, text)

    def test_field_order(self):
        self.check("""\
# 説明
vars: x
method: a/A b()V
file: a/A.java
versions: 1.20..
replace:
    foo($x);
count: 2
with:
    bar($x);
""", """\
# 説明
versions: 1.20..
file: a/A.java
vars: x
method: a/A b()V
replace:
    foo($x);
with:
    bar($x);
count: 2
""")

    def test_variant_order(self):
        # コメントは付いているフィールドと一緒に動く。rule の頭のコメントは頭に残る
        self.check("""\
# 説明
file @1.21..: a/B.java
file @..1.20.4: a/A.java
anchor @1.20.1..1.20.2,1.21.3:
    b();
anchor @..1.20:
    a();
# c の説明
anchor @1.20.4..1.21.1:
    c();
""", """\
# 説明
file @..1.20.4: a/A.java
file @1.21..: a/B.java
anchor @..1.20:
    a();
anchor @1.20.1..1.20.2,1.21.3:
    b();
# c の説明
anchor @1.20.4..1.21.1:
    c();
""")

    def test_method_order_stays(self):
        text = "file: a/A.java\nmethod @1.21..: a/A b()V\nmethod: a/A a()V\nreplace:\n    a\nwith:\n    b\n"
        self.check(text, text)

    def test_range(self):
        self.check("""\
versions: 1.20..1.20
file: a/A.java
anchor @1.20..1.20.1,1.20.2..1.20.2,1.21.3:
    a();
""", """\
versions: 1.20
file: a/A.java
anchor @1.20..1.20.2,1.21.3:
    a();
""")

    def test_same_variants_are_joined(self):
        self.check("""\
file: a/A.java
anchor @1.20..1.20.1:
    a();
anchor @1.20.2..1.20.4:
    b();
anchor @1.21..:
        a();
insert @..1.20.4:
    x();
insert @1.21..:
    x();
""", """\
file: a/A.java
anchor @1.20..1.20.1,1.21..:
    a();
anchor @1.20.2..1.20.4:
    b();
insert:
    x();
""")

    def test_unsafe(self):
        # vars を挟んだ 2 つめの file は 1 つめを捨てる。並べ直すと 1 つめも残って意味が変わる
        with self.assertRaisesRegex(ValueError, "a.rules#1"):
            fmt.format_text("file @..1.20.4: a/A.java\nvars: x\nfile @1.21..: a/B.java\n"
                            "anchor:\n    $x\n", "events/a.rules", VERSIONS)


class AddTest(unittest.TestCase):
    def test_marks_and_blank_lines(self):
        before = """\

// 説明


    // A.x @1.20.2..1.20.2
    int x;


    // ブロックの中の説明
    int y;


// 次の説明

// A.x @..1.20.1,1.20.2
    String z = \"""
      a  


      \""";
// 続きの説明
// A.y
    int y;


"""
        after = """\
// 説明

// A.x @1.20.2
    int x;


    // ブロックの中の説明
    int y;

// 次の説明

// A.x @..1.20.2
    String z = \"""
      a  


      \""";

// 続きの説明
// A.y
    int y;
"""
        self.assertEqual(fmt.format_text(before, "hand/a/A.java.add", VERSIONS), after)
        self.assertEqual(fmt.format_text(after, "hand/a/A.java.add", VERSIONS), after)


class CommandTest(unittest.TestCase):
    def test_check_and_write(self):
        with tempfile.TemporaryDirectory() as root:
            path = os.path.join(root, "a.rules")
            text = "file: a/A.java\nanchor:\n        a\n"

            with open(path, "w", encoding="utf-8", newline="\n") as handle:
                handle.write(text)

            def read():
                with open(path, encoding="utf-8") as handle:
                    return handle.read()

            self.assertEqual(shifu.cmd_fmt(["--check", path]), 1)
            self.assertEqual(read(), text)
            self.assertEqual(shifu.cmd_fmt([path]), 0)
            self.assertEqual(read(), "file: a/A.java\nanchor:\n    a\n")
            self.assertEqual(shifu.cmd_fmt(["--check", path]), 0)

    def test_patches(self):
        # patches の全部のファイルで、整形しても rule の中身が変わらず、もう一度かけても変わらない
        for path in shifu.rule_files():
            with open(path, encoding="utf-8") as handle:
                once = fmt.format_text(handle.read(), os.path.relpath(path, shifu.PATCHES), shifu.versions())

            self.assertEqual(fmt.format_text(once, path, shifu.versions()), once, path)


if __name__ == "__main__":
    unittest.main()
