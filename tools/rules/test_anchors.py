import os
import shutil
import tempfile
import unittest

import anchors

JAVA = """\
class A {
    void a() {
        BlockState blockState = level.getBlockState(blockPos);
        level.setBlock(blockPos, blockState, 3);
    }

    void b() {
        BlockState other = level.getBlockState(pos);
        level.setBlock(pos, other, 3);
    }
}"""


class Workspace(unittest.TestCase):
    def setUp(self):
        self.root = tempfile.mkdtemp()
        self.tree = os.path.join(self.root, "tree")
        self.patches = os.path.join(self.root, "patches")
        self.write(self.tree, "a/A.java", JAVA)

    def tearDown(self):
        shutil.rmtree(self.root)

    def write(self, base, rel, text):
        path = os.path.join(base, rel)
        os.makedirs(os.path.dirname(path), exist_ok=True)

        with open(path, "w", encoding="utf-8", newline="\n") as handle:
            handle.write(text)

    def read(self, rel):
        with open(os.path.join(self.tree, rel), encoding="utf-8") as handle:
            return handle.read()

    def rules(self, **stages):
        for stage, text in stages.items():
            self.write(self.patches, f"{stage}/x.rules", text)

        return anchors.load_rules(self.patches)

    def resolve(self, version="26.2", **stages):
        return anchors.resolve(self.tree, self.rules(**stages), version)


class ResolveTest(Workspace):
    def test_stop_zero(self):
        _, problems = self.resolve(events="file: a/A.java\nanchor:\n    nothing();\ninsert:\n    x();\n")

        self.assertEqual(len(problems), 1)
        self.assertIn("0 か所", problems[0])

    def test_stop_count(self):
        _, problems = self.resolve(events="file: a/A.java\nanchor:\n    }\ninsert:\n    x();\n")

        self.assertIn("か所にある(1 か所のはず)", problems[0])

    def test_stop_different_names_between_hits(self):
        _, problems = self.resolve(events="""\
file: a/A.java
vars: state pos
anchor:
    level.setBlock($pos, $state, 3);
count: 2
insert:
    foo();
""")
        self.assertIn("当たった場所ごとに placeholder の名前が違う", problems[0])

    def test_stop_different_names_in_one_hit(self):
        _, problems = self.resolve(events="""\
file: a/A.java
vars: pos
anchor:
    BlockState blockState = level.getBlockState($pos);
    level.setBlock($pos, blockState, 3);
insert:
    foo();
""".replace("$pos, blockState, 3", "$pos, $pos, 3"))
        self.assertIn("$pos に", problems[0])

    def test_exact_lock(self):
        entries, problems = self.resolve(events="""\
file: a/A.java
vars: state
anchor:
    BlockState $state = level.getBlockState(pos);
insert:
    foo($state);
""")
        self.assertEqual(problems, [])
        (entry,) = entries
        self.assertEqual(entry.lines, [8])
        self.assertEqual(entry.bind, {"state": "other"})
        self.assertEqual(entry.anchor, ["BlockState other = level.getBlockState(pos);"])
        self.assertEqual(entry.sha1, anchors.sha1_of(JAVA))

    def test_later_stage_sees_earlier_inserts(self):
        # wire の anchor は anon を当てた後の木で照合する
        entries, problems = self.resolve(
            anon="file: a/A.java\nanchor:\n    void b() {\ninsert-after:\n    marker();\n",
            wire="file: a/A.java\nanchor:\n    marker();\ninsert:\n    wired();\n")
        self.assertEqual(problems, [])
        self.assertEqual([e.id for e in entries], ["anon/x.rules#1", "wire/x.rules#1"])
        self.assertNotEqual(entries[0].sha1, entries[1].sha1)


RULE = """\
file: a/A.java
vars: state
anchor:
    BlockState $state = level.getBlockState(pos);
insert:
    if (!foo($state)) {
        return;
    }
insert-after:
    bar();
"""


class ApplyTest(Workspace):
    def lock(self, version="26.2", **stages):
        rules = self.rules(**stages)
        entries, problems = anchors.resolve(self.tree, rules, version)
        self.assertEqual(problems, [])

        return rules, anchors.parse_lock(anchors.format_lock(version, entries))

    def test_output_like_apply_events(self):
        rules, entries = self.lock(events=RULE)
        anchors.apply(self.tree, rules, entries, "26.2")

        self.assertEqual(self.read("a/A.java"), JAVA.replace(
            "        BlockState other = level.getBlockState(pos);\n",
            "        // Shifu - イベント発火\n"
            "        if (!foo(other)) {\n"
            "            return;\n"
            "        }\n"
            "        BlockState other = level.getBlockState(pos);\n"
            "        bar();\n"))

    def test_lock_roundtrip(self):
        rules = self.rules(events=RULE)
        entries, _ = anchors.resolve(self.tree, rules, "26.2")
        text = anchors.format_lock("26.2", entries)

        self.assertEqual(anchors.format_lock("26.2", anchors.parse_lock(text)), text)

    def test_stops_when_file_changed(self):
        rules, entries = self.lock(events=RULE)
        self.write(self.tree, "a/A.java", JAVA.replace("void a()", "void a2()"))

        with self.assertRaises(LookupError) as caught:
            anchors.apply(self.tree, rules, entries, "26.2")

        self.assertIn("lock を作ったときと中身が違う", str(caught.exception))
        # 止まったときは何も書かない
        self.assertIn("void a2()", self.read("a/A.java"))
        self.assertNotIn("Shifu", self.read("a/A.java"))

    def test_stops_when_rule_changed_after_resolve(self):
        rules, entries = self.lock(events=RULE)
        rules = self.rules(events=RULE.replace("getBlockState(pos)", "getBlockState(blockPos)"))

        with self.assertRaises(LookupError) as caught:
            anchors.apply(self.tree, rules, entries, "26.2")

        self.assertIn("lock と違う", str(caught.exception))

    def test_stops_when_lock_line_is_wrong(self):
        rules, entries = self.lock(events=RULE)
        entries[0].lines = [3]

        with self.assertRaises(LookupError):
            anchors.apply(self.tree, rules, entries, "26.2")

    def test_stops_when_lock_has_extra_rule(self):
        rules, entries = self.lock(events=RULE)
        rules = self.rules(events="versions: ..1.20.6\n" + RULE)

        with self.assertRaises(LookupError):
            anchors.apply(self.tree, rules, entries, "26.2")

    def test_version_range_picks_variant(self):
        text = """\
file: a/A.java
anchor @..1.20.6:
    level.setBlock(blockPos, blockState, 3);
anchor @1.21..:
    level.setBlock(pos, other, 3);
insert:
    x();
"""
        for version, line in (("1.20.6", 4), ("26.2", 9)):
            entries, problems = anchors.resolve(self.tree, self.rules(events=text), version)
            self.assertEqual(problems, [])
            self.assertEqual(entries[0].lines, [line])


class ReplaceTest(Workspace):
    def lock(self, version="26.2", adapter_root=None, **stages):
        rules = self.rules(**stages)
        entries, problems = anchors.resolve(self.tree, rules, version, adapter_root)
        self.assertEqual(problems, [])

        return rules, anchors.parse_lock(anchors.format_lock(version, entries))

    def test_stop_zero(self):
        _, problems = self.resolve(decompile="file: a/A.java\nreplace:\n    nothing();\nwith:\n    x();\n")

        self.assertIn("replace が0 か所", problems[0])

    def test_stop_count(self):
        # 1 行の replace は行の一部として照合し、当たった行を数える
        _, problems = self.resolve(decompile="file: a/A.java\nreplace:\n    level.\nwith:\n    world.\n")

        self.assertIn("4 か所にある(1 か所のはず)", problems[0])

    def test_stop_different_names_between_hits(self):
        _, problems = self.resolve(decompile="""\
file: a/A.java
vars: state
replace:
    BlockState $state = level
with:
    BlockState $state = this.level
count: 2
""")
        self.assertIn("当たった場所ごとに placeholder の名前が違う", problems[0])

    def test_stop_different_names_in_one_hit(self):
        _, problems = self.resolve(decompile="""\
file: a/A.java
vars: pos
replace:
    level.setBlock($pos, $pos, 3);
""")
        self.assertIn("$pos に", problems[0])
        _, problems = self.resolve(decompile="""\
file: a/A.java
vars: pos
replace:
    BlockState blockState = level.getBlockState($pos);
    level.setBlock($pos, $pos, 3);
""")
        self.assertIn("$pos に", problems[0])

    def test_partial_placeholder(self):
        entries, problems = self.resolve(decompile="""\
file: a/A.java
vars: other
replace:
    level.setBlock(pos, $other,
with:
    level.setBlock(pos, (BlockState) $other,
""")
        self.assertEqual(problems, [])
        (entry,) = entries
        self.assertEqual((entry.lines, entry.bind, entry.anchor, entry.head),
                         ([9], {"other": "other"}, ["level.setBlock(pos, other,"], "replace"))

    def test_partial_placeholder_is_whole_identifier(self):
        # $x には識別子の全体だけが入る(ther に当てない)
        _, problems = self.resolve(decompile="file: a/A.java\nvars: x\nreplace:\n    o$x, 3);\n")

        self.assertIn("0 か所", problems[0])

    def test_rules_in_one_file_apply_in_order(self):
        # 後の規則は前の規則を当てた後の中身で照合する
        rules, entries = self.lock(decompile="""\
file: a/A.java
replace:
    level.setBlock(pos, other, 3);
with:
    level.setBlock(pos, other, 2);

replace:
    level.setBlock(pos, other, 2);
with:
    level.setBlock(pos, other, 1);
""")
        self.assertEqual([e.lines for e in entries], [[9], [9]])
        anchors.apply(self.tree, rules, entries, "26.2")

        self.assertIn("        level.setBlock(pos, other, 1);\n", self.read("a/A.java"))

    def test_output_like_patch_adapter(self):
        rules, entries = self.lock(decompile="""\
file: a/A.java
replace:
    level.setBlock(blockPos, blockState, 3);
with:
    if (x) {
        level.setBlock(blockPos, blockState, 3);
    }

replace:
    void b() {
    BlockState other = level.getBlockState(pos);
with:
        void b() {
            BlockState other = level.getBlockState(pos);

            foo();
""")
        anchors.apply(self.tree, rules, entries, "26.2")

        # 空行のある with は字下げを落とさない(patch_adapter.py と同じ)
        self.assertEqual(self.read("a/A.java"), JAVA.replace(
            "        level.setBlock(blockPos, blockState, 3);\n",
            "        if (x) {\n            level.setBlock(blockPos, blockState, 3);\n        }\n").replace(
            "    void b() {\n        BlockState other = level.getBlockState(pos);\n",
            "        void b() {\n            BlockState other = level.getBlockState(pos);\n\n            foo();\n"))

    def test_adapter_tree(self):
        adapter = os.path.join(self.root, "adapter")
        self.write(adapter, "b/B.java", "class B {\n    int x = A.SLOT;\n}")
        text = "file: b/B.java\nreplace:\n    A.SLOT\nwith:\n    A.SHIFU_SLOT\n"

        _, problems = self.resolve(adapter=text)
        self.assertIn("アダプタ層の木が無い", problems[0])

        rules, entries = self.lock(adapter_root=adapter, adapter=text)
        anchors.apply(self.tree, rules, entries, "26.2", adapter)

        with open(os.path.join(adapter, "b", "B.java"), encoding="utf-8") as handle:
            self.assertEqual(handle.read(), "class B {\n    int x = A.SHIFU_SLOT;\n}")

    def test_stops_when_replace_changed_after_resolve(self):
        text = "file: a/A.java\nreplace:\n    void b() {\nwith:\n    void c() {\n"
        rules, entries = self.lock(decompile=text)
        rules = self.rules(decompile=text.replace("void b()", "void a()"))

        with self.assertRaises(LookupError):
            anchors.apply(self.tree, rules, entries, "26.2")

    def test_lock_roundtrip(self):
        rules = self.rules(decompile="file: a/A.java\nvars: s\nreplace:\n    BlockState $s = level.getBlockState(pos);\n")
        entries, _ = anchors.resolve(self.tree, rules, "26.2")
        text = anchors.format_lock("26.2", entries)

        self.assertIn("\nreplace:\n    BlockState other = level.getBlockState(pos);\n", text)
        self.assertEqual(anchors.format_lock("26.2", anchors.parse_lock(text)), text)


if __name__ == "__main__":
    unittest.main()
