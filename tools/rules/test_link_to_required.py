import os
import subprocess
import sys
import tempfile
import unittest

SCRIPT = os.path.join(os.path.dirname(__file__), "..", "make", "link_to_required.py")


class LinkToRequiredTest(unittest.TestCase):
    def run_script(self, missing, required):
        with tempfile.TemporaryDirectory() as root:
            tree = os.path.join(root, "tree")
            os.makedirs(os.path.join(tree, "net", "minecraft", "core"))
            open(os.path.join(tree, "net", "minecraft", "core", "BlockPos.java"), "w").close()
            missing_path = os.path.join(root, "link-missing.txt")
            required_path = os.path.join(root, "required-members.txt")

            with open(missing_path, "w", encoding="utf-8") as handle:
                handle.write(missing)

            with open(required_path, "w", encoding="utf-8") as handle:
                handle.write(required)

            out = subprocess.run([sys.executable, SCRIPT, missing_path, required_path, tree],
                                 capture_output=True, text=True, check=True, encoding="utf-8",
                                 env=dict(os.environ, PYTHONIOENCODING="utf-8")).stdout

            with open(required_path, encoding="utf-8") as handle:
                return out.strip().splitlines()[-1], handle.read()

    def test_adds_tree_members_only(self):
        missing = (
            "net/minecraft/core/BlockPos add (III)Lnet/minecraft/core/BlockPos; a/B.c missing\n"
            "net/minecraft/core/BlockPos$MutableBlockPos setValues (III)Lnet/minecraft/core/BlockPos$MutableBlockPos; a/B.c missing\n"
            "net/minecraft/core/BlockPos <init> (I)V a/B.c missing\n"
            "net/minecraft/core/BlockPos ZERO Lnet/minecraft/core/BlockPos; a/B.c missing\n"
            "com/mojang/serialization/DataResult error (Ljava/lang/String;)Lcom/mojang/serialization/DataResult; a/B.c missing\n"
            "net/minecraft/core/BlockPos x I a/B.c access\n"
        )
        added, text = self.run_script(missing, "")

        self.assertEqual(added, "4")
        self.assertIn("BlockPos  (3)\n    method    BlockPos\n    variable  ZERO\n    method    add\n", text)
        self.assertIn("MutableBlockPos  (1)\n    method    setValues\n", text)
        self.assertNotIn("error", text)
        self.assertNotIn(" x\n", text)

    def test_skips_what_is_already_required(self):
        missing = "net/minecraft/core/BlockPos add (III)Lnet/minecraft/core/BlockPos; a/B.c missing\n"
        required = "BlockPos  (1)\n    method    add\n"
        added, text = self.run_script(missing, required)

        self.assertEqual(added, "0")
        self.assertEqual(text, required)


if __name__ == "__main__":
    unittest.main()
