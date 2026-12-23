import unittest

import migrate
import rulefile


def rule(version, anchor, before=(), after=(), target="a/A.java", source="events/x.rules", index=1):
    one = migrate.Old(version, source, index, target)
    one.anchor = list(anchor)
    one.before = list(before)
    one.after = list(after)

    return one


def per_version(rules):
    return {r.version: {"anon": [], "wire": [], "events": [r]} for r in rules}


V3 = ["1.20.4", "1.20.5", "1.20.6"]


class ChainTest(unittest.TestCase):
    def test_links_through_middle_version(self):
        # 1.20.4 と 1.20.6 は直接は対応がつかない(anchor も本体も違う)が、1.20.5 を挟むとつながる
        rules = [
            rule("1.20.4", ["foo(x, 1);"], ["bar(x);"]),
            rule("1.20.5", ["foo(y, 1);"], ["bar(y);"]),
            rule("1.20.6", ["foo(y, Z.ONE);"], ["bar(y);"]),
        ]
        self.assertEqual(migrate.pair([rules[0]], [rules[2]], {}), {})

        (chain,) = migrate.link(V3, per_version(rules), {})

        self.assertEqual([m.version for m in chain.members], V3)

    def test_ambiguous_is_not_linked(self):
        # 同じ file に同じ形の候補が 2 つあれば対応させない
        a = rule("1.20.4", ["foo(1);"], ["bar(a);"])
        b1 = rule("1.20.5", ["foo(2);"], ["bar(b);"], index=1)
        b2 = rule("1.20.5", ["foo(3);"], ["bar(c);"], index=2)
        both = {"1.20.4": {"anon": [], "wire": [], "events": [a]},
                "1.20.5": {"anon": [], "wire": [], "events": [b1, b2]}}

        self.assertEqual(len(migrate.link(V3[:2], both, {})), 3)


class BodyAcrossAnchorVariantsTest(unittest.TestCase):
    def test_body_is_one_placeholder_variant(self):
        rules = [
            rule("1.20.4", ["this.level().setBlock(blockPos, blockState, 3);"], ["before(blockPos);"]),
            rule("1.20.5", ["this.level().setBlock(blockPos, blockState, Block.UPDATE_ALL);"], ["before(blockPos);"]),
            rule("1.20.6", ["this.level().setBlock(pos, state, Block.UPDATE_ALL);"], ["before(pos);"]),
        ]
        (chain,) = migrate.link(V3, per_version(rules), {})
        one = migrate.Unified(chain, V3, {})

        self.assertEqual(len(one.fields["anchor"]), 2)
        self.assertEqual(one.fields["insert"], [(None, ["before($pos);"])])
        self.assertIn("pos", one.vars)
        # 書いた rule を読み直すと、各バージョンで元の rule に戻る
        (parsed,) = rulefile.parse(migrate.write_file([one], []))
        self.assertEqual(rulefile.lint([parsed]), [])

        for r in rules:
            sel = parsed.select(r.version)
            bind = dict(zip(*_bind(sel.anchor, r.anchor)))
            self.assertEqual(rulefile.substitute(sel.anchor, bind), r.anchor)
            self.assertEqual(rulefile.substitute(sel.before, bind), r.before)

    def test_field_is_not_a_placeholder(self, ):
        rules = [
            rule("1.20.4", ["foo(a);"], ["bar(a);"]),
            rule("1.20.5", ["foo(b);"], ["bar(b);"]),
        ]
        (chain,) = migrate.link(V3[:2], per_version(rules), {})
        migrate.LINES[("x", "a/A.java")] = ["    this.b = 1;"]

        try:
            one = migrate.Unified(chain, V3[:2], {"1.20.5": "x"})
        finally:
            del migrate.LINES[("x", "a/A.java")]

        self.assertEqual(one.vars, [])
        self.assertEqual(len(one.fields["anchor"]), 2)


def _bind(template, lines):
    """雛形と元の行から bind を取り出す(テスト用)。"""
    import re

    names, values = [], []

    for t, line in zip(template, lines):
        pattern = re.escape(t)
        found = re.findall(r"\\\$(\w+)", pattern)
        regex = re.sub(r"\\\$\w+", r"([A-Za-z_][\\w]*)", pattern)
        match = re.fullmatch(regex, line)
        names += found
        values += list(match.groups())

    return names, values


class RangeTest(unittest.TestCase):
    VERSIONS = ["1.20", "1.20.1", "1.20.2", "1.20.4", "1.20.5"]

    def test_ends_are_real_versions(self):
        self.assertEqual(str(migrate.range_of(self.VERSIONS, ["1.20.1", "1.20.2"])), "1.20.1..1.20.2")
        self.assertEqual(str(migrate.range_of(self.VERSIONS, ["1.20", "1.20.1"])), "..1.20.1")
        self.assertEqual(str(migrate.range_of(self.VERSIONS, ["1.20.4", "1.20.5"])), "1.20.4..")

    def test_variant_boundary_between_neighbours(self):
        rules = [rule(v, ["foo(1);" if v < "1.20.4" else "foo(Z.ONE);"], ["bar();"]) for v in self.VERSIONS]
        (chain,) = migrate.link(self.VERSIONS, per_version(rules), {})
        one = migrate.Unified(chain, self.VERSIONS, {})

        self.assertEqual([str(r) for r, _ in one.fields["anchor"]], ["..1.20.2", "1.20.4.."])
        self.assertEqual(one.fields["insert"], [(None, ["bar();"])])

    def test_rule_only_in_middle(self):
        rules = [rule(v, ["foo();"], ["bar();"]) for v in ("1.20.2", "1.20.4")]
        pv = {v: {"anon": [], "wire": [], "events": []} for v in self.VERSIONS}
        pv.update(per_version(rules))
        (chain,) = migrate.link(self.VERSIONS, pv, {})
        one = migrate.Unified(chain, self.VERSIONS, {})

        self.assertEqual(str(one.versions), "1.20.2..1.20.4")


class PlaceTest(unittest.TestCase):
    def test_case_only_rename_goes_to_one_file(self):
        # Windows では EnderMan-escape.rules と Enderman-escape.rules が同じファイルになる
        old = rule("1.20.4", ["foo();"], ["bar();"], source="events/EnderMan-escape.rules")
        new = rule("1.20.5", ["baz();"], ["qux();"], source="events/Enderman-escape.rules")
        pv = {"1.20.4": {"anon": [], "wire": [], "events": [old]},
              "1.20.5": {"anon": [], "wire": [], "events": [new]}}
        files = {"1.20.4": {old.source: ([old], [])}, "1.20.5": {new.source: ([new], [])}}
        chains = migrate.link(V3[:2], pv, {})
        layout = migrate.place(V3[:2], chains, files)

        self.assertEqual(list(layout), ["events/Enderman-escape.rules"])
        self.assertEqual([c.members[-1].version for c in layout["events/Enderman-escape.rules"]], ["1.20.4", "1.20.5"])


class FormatBTest(unittest.TestCase):
    def test_read_old(self):
        text = """\
# 前のコメント
file: a/A.java
method: a/A foo()V
count: 2
replace:
            int var5 = foo();
with:
            int count = foo();

# 次の rule
replace:
    a(x);
    b(x);
with:
        if (y) {

            z();
# 終わりのコメント
"""
        (one, two), tail = migrate.read_old_b(text, "26.2", "decompile/x.rules")

        self.assertEqual((one.target, one.count, one.methods, one.lead),
                         ("a/A.java", 2, ("a/A foo()V",), ["# 前のコメント"]))
        # 1 行どうしは前後の空白を落とす。空行のある with は字下げを残す
        self.assertEqual((one.anchor, one.before), (["int var5 = foo();"], ["int count = foo();"]))
        self.assertEqual((two.anchor, two.before, two.lead), (["a(x);", "b(x);"], ["        if (y) {", "", "            z();"],
                                                              ["# 次の rule"]))
        self.assertEqual(tail, ["# 終わりのコメント"])

    def test_canonical_with(self):
        self.assertEqual(migrate.canonical_with(["a"], ["    b"]), ["b"])
        self.assertEqual(migrate.canonical_with(["a"], ["    b", "        c"]), ["b", "    c"])
        self.assertEqual(migrate.canonical_with(["a"], ["    b", "", "    c"]), ["    b", "", "    c"])

    def test_comment_inside_block_stops(self):
        with self.assertRaises(ValueError):
            migrate.read_old_b("file: A.java\nreplace:\n    a();\n# x\n    b();\n", "26.2", "expr/x.rules")

    def test_local_names_become_placeholder(self):
        def old(version, name, method):
            (one,), _ = migrate.read_old_b(f"file: a/A.java\nmethod: {method}\nreplace:\n    int {name} = foo();\n"
                                           f"with:\n    int count = foo();\n", version, "decompile/x.rules")
            return one

        rules = [old("1.20.4", "var4", "a/A f()V"), old("1.20.5", "var5", "a/A f()V"), old("1.20.6", "var5", "a/A g()V")]
        pv = {r.version: {"decompile": [r]} for r in rules}
        (chain,) = migrate.link(V3, pv, {}, ("decompile",))
        one = migrate.Unified(chain, V3, {})
        text = migrate.write_file([one], [])

        self.assertEqual(text, """\
file: a/A.java
vars: var5
method @..1.20.5: a/A f()V
method @1.20.6..: a/A g()V
replace:
    int $var5 = foo();
with:
    int count = foo();
""")
        (parsed,) = rulefile.parse(text)
        self.assertEqual(rulefile.lint([parsed]), [])
        self.assertEqual(parsed.select("1.20.4").methods, ["a/A f()V"])


if __name__ == "__main__":
    unittest.main()

    def test_same_body_in_separate_versions_is_one_variant(self):
        # 1.20 と 1.20.4.. で同じ本体、間だけ違う。コメントだけの違いは同じとみなし、新しいほうを書く
        bodies = {"1.20": ["// 古い説明", "bar();"], "1.20.1": ["baz();"], "1.20.2": ["baz();"],
                  "1.20.4": ["bar();"], "1.20.5": ["// 新しい説明", "bar();"]}
        rules = [rule(v, ["foo();"], bodies[v]) for v in self.VERSIONS]
        (chain,) = migrate.link(self.VERSIONS, per_version(rules), {})
        one = migrate.Unified(chain, self.VERSIONS, {})

        self.assertEqual([(str(r), v) for r, v in one.fields["insert"]],
                         [("1.20,1.20.4..", ["// 新しい説明", "bar();"]), ("1.20.1..1.20.2", ["baz();"])])
        (parsed,) = rulefile.parse(migrate.write_file([one], []))

        for r in rules:
            self.assertEqual([x for x in parsed.select(r.version).before if not x.startswith("//")],
                             [x for x in r.before if not x.startswith("//")])
