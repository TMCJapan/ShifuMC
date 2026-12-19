import os
import shutil
import subprocess
import sys
import tempfile
import unittest

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..")
SCRIPT = os.path.join(ROOT, "tools", "make", "fill_spigot_template.py")


class FillSpigotTemplateTest(unittest.TestCase):
    def render(self, version):
        with tempfile.TemporaryDirectory() as root:
            template = os.path.join(root, "paperweight-spigot")
            shutil.copytree(os.path.join(ROOT, "tools", "make", "paperweight-spigot"), template)
            subprocess.run([sys.executable, SCRIPT, os.path.join(ROOT, "versions", version, "version.toml"), template],
                           check=True)

            out = {}

            for name in ("Paper-API", "Paper-Server"):
                with open(os.path.join(template, f"{name}.build.gradle.kts"), encoding="utf-8") as handle:
                    out[name] = handle.read()

            return out

    def test_versions_differ(self):
        old = self.render("1.14")
        new = self.render("1.16.5")
        self.assertNotIn("@DEPENDENCIES@", old["Paper-API"] + old["Paper-Server"])
        # 1.14 の Paper-Server/pom.xml は asm 7.1、1.16.5 は 9.1
        self.assertIn('implementation("org.ow2.asm:asm:7.1")', old["Paper-Server"])
        self.assertIn('implementation("org.ow2.asm:asm:9.1")', new["Paper-Server"])
        self.assertIn('api("net.kyori:adventure-api")', new["Paper-API"])
        self.assertNotIn("adventure", old["Paper-API"])


if __name__ == "__main__":
    unittest.main()
