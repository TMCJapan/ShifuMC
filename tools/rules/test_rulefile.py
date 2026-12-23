import unittest

from rulefile import Range, parse, lint, substitute, version_key


class VersionTest(unittest.TestCase):
    def test_order_is_numeric(self):
        order = ["1.14", "1.14.4", "1.20.6", "1.21", "1.21.3", "1.21.10", "1.21.11", "26.1.1", "26.2"]

        self.assertEqual(sorted(order, key=version_key), order)

    def test_bad_version(self):
        with self.assertRaises(ValueError):
            version_key("1.21-pre1")

    def test_range_both_ends_included(self):
        r = Range.parse("1.14..1.21.3")

        self.assertIn("1.14", r)
        self.assertIn("1.21.3", r)
        self.assertIn("1.20.6", r)
        self.assertNotIn("1.21.4", r)
        self.assertNotIn("1.13.2", r)

    def test_open_ends(self):
        self.assertIn("26.2", Range.parse("1.21.11.."))
        self.assertNotIn("1.21.10", Range.parse("1.21.11.."))
        self.assertIn("1.14", Range.parse("..1.20.6"))
        self.assertNotIn("1.21", Range.parse("..1.20.6"))

    def test_single_version(self):
        r = Range.parse("1.20.6")

        self.assertIn("1.20.6", r)
        self.assertNotIn("1.20.5", r)
        self.assertNotIn("1.21", r)
        self.assertEqual(str(r), "1.20.6")
        self.assertEqual(str(Range.parse("1.20.6..1.20.6")), "1.20.6")

    def test_reversed_range(self):
        with self.assertRaises(ValueError):
            Range.parse("1.21..1.20")

    def test_overlaps(self):
        self.assertTrue(Range.parse("..1.20.6").overlaps(Range.parse("1.20.6..")))
        self.assertFalse(Range.parse("..1.20.6").overlaps(Range.parse("1.21..")))

    def test_several_intervals(self):
        r = Range.parse("1.19.4,1.20.4..")

        self.assertIn("1.19.4", r)
        self.assertNotIn("1.20", r)
        self.assertNotIn("1.20.2", r)
        self.assertIn("1.20.4", r)
        self.assertIn("26.2", r)
        self.assertEqual(str(r), "1.19.4,1.20.4..")
        self.assertEqual(str(Range.parse("..1.16.5,1.18..1.19,1.21")), "..1.16.5,1.18..1.19,1.21")

    def test_several_intervals_overlap_with_others(self):
        r = Range.parse("..1.16.5,1.20..1.20.6")

        self.assertTrue(r.overlaps(Range.parse("1.20.4")))
        self.assertTrue(r.overlaps(Range.parse("1.16.5..1.17")))
        self.assertFalse(r.overlaps(Range.parse("1.17..1.19.4,1.21..")))

    def test_intervals_must_not_overlap(self):
        for text in ("..1.20,1.19..", "1.19..1.20.4,1.20.4..", "1.21..,1.21.4", "1.20,1.20", "1.21,1.20",
                     "1.20,,1.21", "1.20,"):
            with self.assertRaises(ValueError, msg=text):
                Range.parse(text)


RULES = """\
# ブロックの破壊
file: a/A.java
anchor:
    BlockState state = foo();
insert:
    if (x) {
        return;
    }

anchor:
    bar();
insert-after:
    baz();
count: 2
"""


class ParseTest(unittest.TestCase):
    def test_format_a_as_is(self):
        rules = parse(RULES, "events/x.rules")

        self.assertEqual([r.id for r in rules], ["events/x.rules#1", "events/x.rules#2"])
        one = rules[0].select("26.2")
        self.assertEqual(one.target, "a/A.java")
        self.assertEqual(one.anchor, ["BlockState state = foo();"])
        self.assertEqual(one.before, ["if (x) {", "    return;", "}"])
        self.assertEqual(rules[0].lead, ["# ブロックの破壊"])

        two = rules[1].select("1.14")
        # file は次の file まで引き継がれる
        self.assertEqual(two.target, "a/A.java")
        self.assertEqual(two.after, ["baz();"])
        self.assertEqual(two.count, 2)

    def test_variants_by_range(self):
        text = """\
file @..1.20.6: old/A.java
file @1.21..: new/A.java
anchor @..1.20.6:
    world.foo();
anchor @1.21..:
    level.foo();
insert @1.21..:
    bar();
count @..1.20.6: 2
"""
        (rule,) = parse(text)
        old = rule.select("1.20.6")
        new = rule.select("26.2")

        self.assertEqual((old.target, old.anchor, old.before, old.count), ("old/A.java", ["world.foo();"], [], 2))
        self.assertEqual((new.target, new.anchor, new.before, new.count), ("new/A.java", ["level.foo();"], ["bar();"], 1))

    def test_gap_in_anchor_stops(self):
        text = "file: A.java\nanchor @..1.20.6:\n    a();\nanchor @1.21.11..:\n    b();\n"
        (rule,) = parse(text)

        with self.assertRaises(LookupError):
            rule.select("1.21.4")

    def test_overlapping_variants(self):
        text = "file: A.java\nanchor @..1.21:\n    a();\nanchor @1.21..:\n    b();\n"

        with self.assertRaises(ValueError):
            parse(text)

    def test_plain_and_ranged_variant_overlap(self):
        text = "file: A.java\nanchor:\n    a();\nanchor @1.21..:\n    b();\n"

        with self.assertRaises(ValueError):
            parse(text)

    def test_several_intervals_in_every_form(self):
        text = """\
versions: ..1.16.5,1.20..
file @..1.16.5,1.21..: new/A.java
file @1.20..1.20.6: old/A.java
anchor @..1.16.5,1.20.6..:
    a();
anchor @1.20..1.20.5:
    b();
insert @1.16.5,1.21.4:
    c();
count @1.20: 2
"""
        (rule,) = parse(text)

        self.assertIsNone(rule.select("1.18"))
        self.assertEqual((rule.select("1.14").target, rule.select("1.14").anchor, rule.select("1.14").before),
                         ("new/A.java", ["a();"], []))
        self.assertEqual((rule.select("1.16.5").before, rule.select("1.21.4").before), (["c();"], ["c();"]))
        self.assertEqual((rule.select("1.20").target, rule.select("1.20").anchor, rule.select("1.20").count),
                         ("old/A.java", ["b();"], 2))
        self.assertEqual((rule.select("1.20.6").target, rule.select("1.20.6").anchor), ("old/A.java", ["a();"]))

        access = "file: A.java\nline @..1.16.5,1.20..:\n        int a;\nunfinal:\n        final int b;\n"
        self.assertEqual(parse(access)[0].select("1.20.6").anchor, ["    int a;"])
        self.assertIsNone(parse(access)[0].pick("line", "1.18"))

    def test_several_intervals_overlapping_variants(self):
        text = "file: A.java\nanchor @..1.16.5,1.20..:\n    a();\nanchor @1.18..1.20:\n    b();\n"

        with self.assertRaises(ValueError):
            parse(text)

        with self.assertRaises(ValueError):
            parse("file: A.java\nanchor @1.16.5..1.20,1.19..:\n    a();\n")

    def test_versions_whole_rule(self):
        text = "versions: 1.21.11..\nfile: A.java\nanchor:\n    a();\ninsert:\n    b();\n\nanchor:\n    c();\n"
        first, second = parse(text)

        self.assertIsNone(first.select("1.20.6"))
        self.assertIsNotNone(first.select("1.21.11"))
        # versions は直後の rule だけに付く
        self.assertIsNotNone(second.select("1.20.6"))

    def test_unknown_key(self):
        with self.assertRaises(ValueError):
            parse("file: A.java\nanchor:\n    a();\nbefore:\n    b();\n")

    def test_file_first(self):
        with self.assertRaises(ValueError):
            parse("anchor:\n    a();\n")


class PlaceholderTest(unittest.TestCase):
    def test_substitute_declared_only(self):
        lines = ["BlockState $state = $pos.get($x);"]

        self.assertEqual(substitute(lines, {"state": "blockState", "pos": "blockPos"}),
                         ["BlockState blockState = blockPos.get($x);"])

    def test_java_identifier_with_dollar_is_kept(self):
        lines = ["this.adventure$locale = $locale; $locales.add(1);"]

        self.assertEqual(substitute(lines, {"locale": "loc"}),
                         ["this.adventure$locale = loc; $locales.add(1);"])

    def test_vars_parsed(self):
        (rule,) = parse("file: A.java\nvars: state pos\nanchor:\n    $state.at($pos);\n")

        self.assertEqual(rule.vars, ["state", "pos"])


def problems(text):
    return lint(parse(text))


class LintTest(unittest.TestCase):
    def test_clean(self):
        self.assertEqual(problems("file: A.java\nvars: s\nanchor:\n    foo($s);\ninsert:\n    bar($s);\n"), [])

    def test_declared_but_unused(self):
        (one,) = problems("file: A.java\nvars: s t\nanchor:\n    foo($s);\n")

        self.assertIn("$t を使っていない", one)

    def test_used_but_not_declared(self):
        (one,) = problems("file: A.java\nvars: s\nanchor:\n    foo($s, $t);\n")

        self.assertIn("$t を使っているが vars に宣言が無い", one)

    def test_body_name_must_come_from_anchor(self):
        (one,) = problems("file: A.java\nvars: s t\nanchor:\n    foo($s);\ninsert:\n    bar($t);\n")

        self.assertIn("$t", one)
        self.assertIn("anchor", one)

    def test_body_name_checked_per_version(self):
        text = """\
file: A.java
vars: pos
anchor @..1.20.6:
    foo(blockPos);
anchor @1.21..:
    foo($pos);
insert @..1.20.6:
    bar(blockPos);
insert @1.21..:
    bar($pos);
"""
        self.assertEqual(problems(text), [])
        (one,) = problems(text.replace("insert @1.21..:\n    bar($pos);\n", "").replace(
            "insert @..1.20.6:\n    bar(blockPos);", "insert:\n    bar($pos);"))
        self.assertIn("$pos", one)

    def test_dollar_inside_java_identifier_is_not_a_placeholder(self):
        self.assertEqual(problems("file: A.java\nanchor:\n    this.adventure$locale = x;\n"), [])


FORMAT_B = """\
# 鞍の位置は vanilla ではインスタンスの定数
file: a/A.java
method: a/A foo()V
method @1.21..: a/A bar()V
replace:
    AbstractMountInventoryMenu.SLOT_SADDLE
with:
    AbstractMountInventoryMenu.SHIFU_SLOT_SADDLE
count: 2

replace:
    if (x) {
        y();
"""


class FormatBTest(unittest.TestCase):
    def test_parse(self):
        first, second = parse(FORMAT_B, "adapter/x.rules")

        self.assertEqual(first.head, "replace")
        one = first.select("1.20.6")
        self.assertEqual((one.target, one.anchor, one.before, one.after, one.count),
                         ("a/A.java", ["AbstractMountInventoryMenu.SLOT_SADDLE"],
                          ["AbstractMountInventoryMenu.SHIFU_SLOT_SADDLE"], [], 2))
        self.assertEqual(one.methods, ["a/A foo()V"])
        self.assertEqual(first.select("26.2").methods, ["a/A foo()V", "a/A bar()V"])
        self.assertEqual(first.lead, ["# 鞍の位置は vanilla ではインスタンスの定数"])

        # file は引き継ぐ。method は直後の rule だけ。with が無ければ空、count は 1
        two = second.select("26.2")
        self.assertEqual((two.target, two.anchor, two.before, two.count, two.methods),
                         ("a/A.java", ["if (x) {", "    y();"], [], 1, []))

    def test_with_variants(self):
        text = "file: A.java\nreplace @..1.20.6:\n    a(x);\nreplace @1.21..:\n    a(y);\nwith @1.21..:\n    b(y);\n"
        (rule,) = parse(text)

        self.assertEqual((rule.select("1.20.6").anchor, rule.select("1.20.6").before), (["a(x);"], []))
        self.assertEqual((rule.select("26.2").anchor, rule.select("26.2").before), (["a(y);"], ["b(y);"]))

    def test_forms_do_not_mix(self):
        with self.assertRaises(ValueError):
            parse("file: A.java\nreplace:\n    a();\ninsert:\n    b();\n")

        with self.assertRaises(ValueError):
            parse("file: A.java\nanchor:\n    a();\nwith:\n    b();\n")

    def test_method_needs_rule(self):
        with self.assertRaises(ValueError):
            parse("file: A.java\nreplace:\n    a();\nmethod: a/A foo()V\n")

    def test_lint_with_name_from_replace(self):
        self.assertEqual(problems("file: A.java\nvars: v\nreplace:\n    int $v = 1;\nwith:\n    int $v = 2;\n"), [])
        (one,) = problems("file: A.java\nvars: v w\nreplace:\n    int $v = 1;\nwith:\n    int $w = 2;\n")
        self.assertIn("replace", one)

    def test_this_is_java(self):
        # Paper のコードに $this という名前の引数がある
        self.assertEqual(problems("file: A.java\nreplace:\n    vanilla.setPercent($this.progress());\n"), [])
        self.assertEqual(substitute(["$this.a();"], {}), ["$this.a();"])
        # 宣言すれば placeholder(patches/events/item-menu.rules で使う)
        self.assertEqual(problems("file: A.java\nvars: this\nreplace:\n    $this.a();\n"), [])


if __name__ == "__main__":
    unittest.main()
