import contextlib
import io
import os
import sys
import tempfile
import unittest

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))

import shifu  # noqa: E402


def run(command, args):
    out = io.StringIO()

    with contextlib.redirect_stdout(out):
        code = command(args)

    return code, out.getvalue()


class EnvTest(unittest.TestCase):
    """tools/make/env.sh が eval する代入。"""

    def values(self, version):
        code, text = run(shifu.cmd_env, [version])
        self.assertEqual(code, 0)

        return dict(line.split("=", 1) for line in text.splitlines())

    def test_mache(self):
        values = self.values("26.3")
        self.assertEqual(values["MC_VERSION"], "'26.3'")
        self.assertEqual(values["LAYOUT"], "'mache'")
        self.assertEqual(values["SETUP"], "'setup.sh'")
        self.assertEqual(values["MOONRISE"], "''")
        self.assertEqual((values["JDK_MIN"], values["JDK_MAX"]), ("'25'", "'99'"))
        self.assertRegex(values["PAPER_COMMIT"], r"^'[0-9a-f]{40}'$")
        self.assertEqual(values["PAPERWEIGHT"], "''")

    def test_paperweight_pin(self):
        self.assertEqual(self.values("26.1.1")["PAPERWEIGHT"], "'2.0.0-beta.21'")

    def test_classic(self):
        values = self.values("1.21.1")
        self.assertEqual(values["SETUP"], "'setup-classic.sh'")
        self.assertEqual(values["MOONRISE"], "'1'")
        self.assertEqual(values["PLUGIN_MAPPINGS"], "''")
        self.assertEqual(values["TOUCHED_ONLY"], "''")
        self.assertEqual((values["JDK_MIN"], values["JDK_MAX"]), ("'21'", "'21'"))

    def test_vanilla_tree(self):
        # paper の作業ディレクトリのツリーと同じ作り方(tools/make/vanilla-tree.ps1)
        self.assertEqual(self.values("1.17")["VANILLA_TREE"], "'codebook'")
        self.assertEqual(self.values("1.20.2")["VANILLA_TREE"], "'vineflower'")
        self.assertEqual(self.values("1.20.4")["VANILLA_TREE"], "''")

    def test_paper_apply(self):
        # paper の作業ディレクトリが git am の結果だったバージョン(tools/make/setup-classic.sh)
        self.assertEqual(self.values("1.18")["PAPER_APPLY"], "'am'")
        self.assertEqual(self.values("1.18.1")["PAPER_APPLY"], "''")

    def test_spigot(self):
        values = self.values("1.16.5")
        self.assertEqual(values["LAYOUT"], "'classic'")
        self.assertEqual(values["SETUP"], "'setup-spigot.sh'")
        self.assertEqual(values["PLUGIN_MAPPINGS"], "'1'")
        self.assertEqual(values["TOUCHED_ONLY"], "'1'")
        self.assertEqual((values["JDK_MIN"], values["JDK_MAX"]), ("'17'", "'17'"))


class MethodsTest(unittest.TestCase):
    """postcompile.sh の SemDiff に渡す method: は、exprs.rules のうちそのバージョンに当たる rule の分だけ。"""

    def methods(self, version):
        with tempfile.TemporaryDirectory() as root:
            out = os.path.join(root, "semdiff.rules")
            code, _ = run(shifu.cmd_methods, [version, out])
            self.assertEqual(code, 0)

            with open(out, encoding="utf-8") as handle:
                return handle.read().splitlines()

    def test_version_range(self):
        old = self.methods("1.16.5")
        new = self.methods("26.3")
        horse = ("method: net/minecraft/world/entity/animal/horse/AbstractHorse getDismountLocationInDirection"
                 "(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/entity/LivingEntity;)"
                 "Lnet/minecraft/world/phys/Vec3;")
        # versions: 1.16.1..1.19.4 の rule
        self.assertIn(horse, old)
        self.assertNotIn(horse, new)
        self.assertTrue(all(line.startswith("method: ") for line in old + new))
        # 26.3 の patches/decompile/exprs.rules の method: と同じ数
        self.assertEqual(len(new), 8)


if __name__ == "__main__":
    unittest.main()
