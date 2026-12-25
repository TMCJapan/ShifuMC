import difflib
import os
import subprocess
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
        # 範囲の無いフィールドは versions: の範囲を使う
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
    """当たらない rule を飛ばして最後まで回し、当たった行を前の段まで当てたツリーの行で返す。"""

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


FACTORY = """\
package org.bukkit.craftbukkit.event;

import org.bukkit.craftbukkit.Helper;

public class CraftEventFactory {
    public static HealEvent callHeal(Mob mob) {
        return new HealEvent(mob);
    }

    public static void callDeep(Mob mob) {
        Helper.fire(mob);
    }
}
"""
HELPER = """\
package org.bukkit.craftbukkit;

public class Helper {
    static void fire(Mob mob) {
        new DeepEvent(mob).callEvent();
    }
}
"""
LAYER = """\
package dev.shifu.event;

import org.bukkit.craftbukkit.event.CraftEventFactory;

public final class MobEvents {
    public static void heal(Mob mob) {
        OtherEvents.pass(mob);
    }

    public static void cause(Mob mob) {
        // new HealEvent(mob) は出さない
        reason = HealEvent.Reason.CUSTOM;
    }

    public static void viaField(Mob mob) {
        this.sender.pass(mob);
    }
}
"""
OTHER = """\
package dev.shifu.event;

import org.bukkit.craftbukkit.event.CraftEventFactory;

final class OtherEvents {
    static void pass(Mob mob) {
        CraftEventFactory.callHeal(mob);
    }

    static void deep(Mob mob) {
        CraftEventFactory.callDeep(mob);
    }
}
"""
HEAL = "CraftEventFactory.callHeal(this);"


def mob(*methods):
    """[(メソッドの名前, 中身の行の並び)] から Mob.java。"""
    body = "\n".join("\n".join([f"    void {name}() {{", *(f"        {line}" for line in [*lines, f"{name}Done();"]), "    }\n"])
                     for name, lines in methods)

    return f"class Mob {{\n{body}}}\n"


class NewEventsTest(unittest.TestCase):
    """<旧> と <新> の vanilla と Paper の patch、Shifu の rule から、一覧に残る [(イベント, メソッド)]。"""

    def setUp(self):
        folder = tempfile.TemporaryDirectory(ignore_cleanup_errors=True)
        self.addCleanup(folder.cleanup)
        self.root = folder.name

        for target, name, value in ((port, "ROOT", self.root), (pretree, "ROOT", self.root),
                                    (pretree, "workspace", lambda version: os.path.join(self.root, "pw", version))):
            patch = mock.patch.object(target, name, value)
            patch.start()
            self.addCleanup(patch.stop)

        for path, text in (("adapter/org/bukkit/craftbukkit/event/CraftEventFactory.java", FACTORY),
                           ("adapter/org/bukkit/craftbukkit/Helper.java", HELPER),
                           ("src/event/java/dev/shifu/event/MobEvents.java", LAYER),
                           ("src/event/java/dev/shifu/event/OtherEvents.java", OTHER)):
            self.write(path, text)

    def write(self, path, text):
        path = os.path.join(self.root, *path.split("/"))
        os.makedirs(os.path.dirname(path), exist_ok=True)
        port.write(path, text)

    def fires(self, version, vanilla, paper):
        self.write(f"versions/{version}/version.toml",
                   'tree = "tree"\nsources = "patches/sources"\nbase_subject = "base"\n')
        self.write(f"pw/{version}/tree/Mob.java", vanilla)
        lines = difflib.unified_diff(vanilla.split("\n"), paper.split("\n"), "a/Mob.java", "b/Mob.java", lineterm="")
        self.write(f"pw/{version}/patches/sources/Mob.java.patch", "\n".join(lines) + "\n")
        git = ["git", "-C", os.path.join(self.root, "pw", version, "tree"), "-c", "user.name=t", "-c", "user.email=t@t",
               "-c", "core.autocrlf=false"]

        for args in (["init", "-q"], ["add", "."], ["commit", "-q", "--allow-empty", "-m", "base"]):
            subprocess.run(git + args, check=True, capture_output=True)

        return port.Fires(version, os.path.join(self.root, "adapter"))

    def missing(self, old, new, rules=""):
        """old と new は (vanilla のメソッド, Paper のメソッド)。"""
        old = self.fires("26.3", mob(*old[0]), mob(*old[1]))
        new_ = self.fires("26.4.1", mob(*new[0]), mob(*new[1]))
        adapter = os.path.join(self.root, "adapter")
        chosen_ = {"access": [], "narrow": [], "shim": [], "hand": [], "version": "26.4.1"}
        selected = {stage: [] for stage, _ in anchors.STAGES}

        if rules:
            parsed = rulefile.parse("file: Mob.java\n" + rules, "events/x.rules")
            selected["events"] = [rule.select("26.4.1") for rule in parsed]

        trace = port.run(os.path.join(self.root, "pw", "26.4.1", "tree"), adapter, chosen_, selected, port.Trace())
        self.assertEqual(trace.problems, [])
        shifu = port.shifu_events("26.4.1", chosen_, selected, trace, adapter)
        missing, _, self.covered = port.new_events(old, new_, shifu, adapter)

        return [(event, method) for one in missing for event in one[1] for method in one[2]]

    @staticmethod
    def rule(method, call):
        return f"anchor:\n    {method}Done();\ninsert:\n    {call}\n"

    def test_fire_in_another_method_of_the_file(self):
        old = [("heal", [])], [("heal", [HEAL])]
        rule = self.rule("heal", "dev.shifu.event.MobEvents.heal(this);")

        # 行が同じでも違っても
        for line in (HEAL, "HealEvent event = new HealEvent(this);"):
            new = [("heal", []), ("healNaturally", [])], [("heal", [HEAL]), ("healNaturally", [line])]
            self.assertEqual(self.missing(old, new, rule), [("HealEvent", "healNaturally")])
            self.assertEqual(self.missing(old, new, rule + self.rule("healNaturally", "new HealEvent(this);")), [])
            self.assertEqual(self.covered, 1)

    def test_second_fire_in_the_same_method(self):
        old = [("heal", [])], [("heal", [HEAL])]
        new = [("heal", ["middle();"])], [("heal", [HEAL, "middle();", HEAL])]
        rule = self.rule("heal", "dev.shifu.event.MobEvents.heal(this);")
        self.assertEqual(self.missing(old, new, rule), [("HealEvent", "heal")])

    def test_renamed_or_moved(self):
        old = [("heal", []), ("tick", [])], [("heal", [HEAL]), ("tick", [])]

        # 名前が変わった、別のメソッドへ移った、同じメソッドの行が書き換わった
        for new in (([("regen", []), ("tick", [])], [("regen", [HEAL]), ("tick", [])]),
                    ([("heal", []), ("tick", [])], [("heal", []), ("tick", [HEAL])]),
                    ([("heal", []), ("tick", [])], [("heal", ["new HealEvent(this, 1);"]), ("tick", [])])):
            self.assertEqual(self.missing(old, new), [])
            self.assertEqual(self.covered, 0)

    def test_new_event_of_the_file(self):
        old = [("heal", []), ("tick", [])], [("heal", []), ("tick", ["other();"])]
        one = old[0], [("heal", [HEAL]), ("tick", [])]
        two = old[0], [("heal", [HEAL]), ("tick", [HEAL])]
        self.assertEqual(self.missing(old, one), [("HealEvent", "heal")])
        # Shifu が別のメソッドで出すものは今までと同じく除く。Paper が 2 つのメソッドで出すなら、片方では足りない
        self.assertEqual(self.missing(old, one, self.rule("tick", "new HealEvent(this);")), [])
        self.assertEqual(self.missing(old, two, self.rule("tick", "new HealEvent(this);")), [("HealEvent", "heal")])

    def test_calls(self):
        old = [("heal", [])], [("heal", ["other();"])]
        heal = old[0], [("heal", [HEAL])]
        deep = old[0], [("heal", ["CraftEventFactory.callDeep(this);"])]

        # 発火層のクラスをまたぎ、CraftEventFactory とその先のアダプタ層まで
        self.assertEqual(self.missing(old, heal, self.rule("heal", "dev.shifu.event.MobEvents.heal(this);")), [])
        self.assertEqual(self.missing(old, deep, self.rule("heal", "dev.shifu.event.OtherEvents.deep(this);")), [])

        # 名前を出すだけのもの、変数を通した呼び出し、無いメソッドは、出していると見ない
        for call in ("cause", "viaField", "nothing"):
            self.assertEqual(self.missing(old, heal, self.rule("heal", f"dev.shifu.event.MobEvents.{call}(this);")),
                             [("HealEvent", "heal")], call)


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
