import os
import sys
import tempfile
import unittest
from unittest import mock

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import anchors  # noqa: E402
import port  # noqa: E402
import pretree  # noqa: E402
import rulefile  # noqa: E402

RULES = """\
# 説明 1
versions: 1.20..
file @..1.21: a/Old.java
file @1.21.1..: a/New.java
vars: x
anchor @..1.21:
    foo($x);
anchor @1.21.1..:
    bar($x);

    baz();
insert:
    before($x);
insert-after @1.20..1.21:
    after(1);
insert-after @1.21.1..:
    after(2);

# 説明 2
method: a/New m()V
replace:
    one
with:
    two
count: 2

# 説明 3
line:
    int field;
"""
VERSIONS = ("1.20", "1.21", "1.21.1", "26.3")


def chosen(text, version):
    out = []

    for rule in rulefile.parse(text, "wire/x.rules"):
        one = rule.select(version)
        out.append(one and (one.id, one.target, one.anchor, one.before, one.after, one.count, one.methods, one.head,
                            rule.vars))

    return out


class SplitRangeTest(unittest.TestCase):
    def split(self, text):
        got = port.split_range(rulefile.Range.parse(text) if text else None, "26.3", "26.4.1")

        return got and tuple(str(one) for one in got)

    def test_split(self):
        self.assertEqual(self.split("26.1.1.."), ("26.1.1..26.3", "26.4.1.."))
        self.assertEqual(self.split("26.3.."), ("26.3", "26.4.1.."))
        self.assertEqual(self.split(None), ("..26.3", "26.4.1.."))
        self.assertEqual(self.split("1.19.4,1.20.4.."), ("1.19.4,1.20.4..26.3", "26.4.1.."))
        self.assertEqual(self.split("26.1.1..26.5"), ("26.1.1..26.3", "26.4.1..26.5"))

    def test_nothing_to_split(self):
        self.assertIsNone(self.split("26.4.1.."))
        self.assertIsNone(self.split("..26.3"))


class SplitRulesTest(unittest.TestCase):
    def check(self, number, *fields):
        text = port.split_rules(RULES, "wire/x.rules", f"wire/x.rules#{number}", "26.3", "26.4.1", fields)

        for version in VERSIONS + ("26.4.1", "26.5"):
            self.assertEqual(chosen(text, version), chosen(RULES, version), version)

        self.assertEqual([line for line in text.split("\n") if line.startswith("#")],
                         [line for line in RULES.split("\n") if line.startswith("#")])

        return text

    def test_anchor(self):
        text = self.check(1)
        self.assertIn("""\
anchor @1.21.1..26.3:
    bar($x);

    baz();
anchor @26.4.1..:
    bar($x);

    baz();
insert:
""", text)

    def test_versions_of_the_rule(self):
        # 範囲の無い欄は versions: の範囲を使う
        self.assertIn("insert @1.20..26.3:\n    before($x);\ninsert @26.4.1..:\n    before($x);\n",
                      self.check(1, "insert"))

    def test_all_fields(self):
        text = self.check(1, "file", "anchor", "insert", "insert-after")
        # file は後ろの rule も使う
        self.assertIn("file @1.21.1..26.3: a/New.java\nfile @26.4.1..: a/New.java\n", text)

    def test_replace(self):
        text = self.check(2, "replace", "with", "count", "method")
        self.assertIn("count @..26.3: 2\ncount @26.4.1..: 2\n", text)
        self.assertIn("method @..26.3: a/New m()V\nmethod @26.4.1..: a/New m()V\n", text)

    def test_access(self):
        self.assertIn("line @..26.3:\n    int field;\nline @26.4.1..:\n    int field;\n", self.check(3))

    def test_twice(self):
        text = self.check(1)

        with self.assertRaises(SystemExit):
            port.split_rules(text, "wire/x.rules", "wire/x.rules#1", "26.3", "26.4.1", ())


ADD = """\
// 説明

// Foo.one @1.20..
    // 中の説明
    int one() {

        return 1;
    }

// 次の説明
// Foo.two @26.1.1..
    int two;

// Foo.two @..1.21
    int two = 0;
"""


class SplitAddTest(unittest.TestCase):
    def blocks(self, text, version):
        return [(block.owner, block.name, [line for line in block.lines if line])
                for block in rulefile.parse_add(text, "hand/Foo.java.add") if block.covers(version)]

    def check(self, id_):
        text, alone = port.split_add(ADD, "hand/Foo.java.add", id_, "26.3", "26.4.1")

        for version in VERSIONS + ("26.4.1",):
            self.assertCountEqual(self.blocks(text, version), self.blocks(ADD, version), version)

        return text, alone

    def test_alone(self):
        text, alone = self.check("hand/Foo.java.add#Foo.one")
        self.assertEqual(alone, "hand/Foo.java.add#Foo.one")
        self.assertIn("""\
        return 1;
    }

// Foo.one @26.4.1..
    // 中の説明
    int one() {

        return 1;
    }

// 次の説明
""", text)

    def test_numbers_stay(self):
        text, alone = self.check("hand/Foo.java.add#Foo.two#1")
        self.assertIsNone(alone)
        ranges = [str(block.range) for block in rulefile.parse_add(text, "hand/Foo.java.add")]
        self.assertEqual(ranges, ["1.20..", "26.1.1..26.3", "..1.21", "26.4.1.."])


OLD = """\
class Foo {
    void one(Level level) {
        level.setBlock(pos, state, 3);
        done();
    }

    void two(Level level) {
        level.setBlock(pos, state, 3);
        done();
    }

    class Inner {
        int field;

        void three() {
            call();
        }
    }
}"""


class CandidatesTest(unittest.TestCase):
    def test_members(self):
        self.assertEqual([one.name for one in port.members(OLD.split("\n"))],
                         ["Foo.one", "Foo.two", "Foo.Inner.field", "Foo.Inner.three"])

    def test_same_line_in_two_methods(self):
        new = OLD.replace("setBlock(pos, state, 3)", "setBlockAndUpdate(pos, state)")
        old, new = port.File(OLD.split("\n")), port.File(new.split("\n"))

        for at in (2, 7):
            found = port.candidates([old.lines[at]], new, old, at)
            self.assertEqual(found[0].at, at)


class RunTest(unittest.TestCase):
    """当たらない rule を飛ばして最後まで回し、当たった行を前の段まで当てた木の行で返す。"""

    def test_run(self):
        rules = rulefile.parse("""\
file: Foo.java
replace:
    gone();
with:
    x();
replace:
    call();
with:
    call(1);
    call(2);
""", "expr/x.rules")
        wire = rulefile.parse("""\
file: Foo.java
anchor:
    void two(Level level) {
insert-after:
    added();
    added();
anchor:
    nowhere();
insert:
    x();
""", "wire/x.rules")
        block = rulefile.parse_add("// Foo.more\n    int more;\n", "hand/Foo.java.add")
        chosen_ = {"access": [], "narrow": [], "shim": [], "hand": block, "version": "26.3"}
        selected = {stage: [] for stage, _ in anchors.STAGES}
        selected["wire"] = [rule.select("26.3") for rule in wire]
        selected["expr"] = [rule.select("26.3") for rule in rules]

        with tempfile.TemporaryDirectory() as root:
            with open(os.path.join(root, "Foo.java"), "w", encoding="utf-8") as handle:
                handle.write(OLD)

            trace = port.run(root, root, chosen_, selected, port.Trace())

        self.assertEqual([id_ for _, id_, _, _ in trace.problems], ["wire/x.rules#2", "expr/x.rules#1"])
        self.assertEqual(trace.hits["wire/x.rules#1"].at, [6])
        self.assertEqual(trace.hits["expr/x.rules#2"].at, [15])
        self.assertIsNone(trace.adds["hand/Foo.java.add#Foo.more"][1])


class NewTest(unittest.TestCase):
    def test_new(self):
        with tempfile.TemporaryDirectory() as root, mock.patch.object(pretree, "ROOT", root):
            os.makedirs(os.path.join(root, "versions", "26.3"))
            port.write(os.path.join(root, "versions", "26.3", "version.toml"),
                       f'# Minecraft 26.3。説明\nmc = "26.3"\npaper_commit = "{"a" * 40}"\nlayout = "mache"\n')
            port.new("26.4.1", "26.3", "b" * 40)
            self.assertEqual(port.read(os.path.join(root, "versions", "26.4.1", "version.toml")),
                             f'# Minecraft 26.4.1。説明\nmc = "26.4.1"\npaper_commit = "{"b" * 40}"\nlayout = "mache"\n')

            with self.assertRaises(SystemExit):
                port.new("26.4.1", "26.3", "c" * 40)


if __name__ == "__main__":
    unittest.main()
