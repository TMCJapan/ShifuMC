import os
import subprocess
import sys
import tempfile
import unittest

SCRIPT = os.path.join(os.path.dirname(__file__), "..", "make", "required_members.py")

# 1.19.3 の vanilla-gap.txt から写した 2 件
GAP = """\
main\\java\\net\\minecraft\\world\\level\\levelgen\\structure\\placement\\StructurePlacement.java:188: error: method shouldGenerate in enum FrequencyReductionMethod cannot be applied to given types;
        } else if (!this.frequencyReductionMethod.shouldGenerate(seed, this.salt, chunkX, chunkZ, this.frequency, saltOverride)) { // Paper
                                                  ^
  required: long,int,int,int,float
  found:    long,int,int,int,float,Integer
main\\java\\net\\minecraft\\world\\level\\levelgen\\FlatLevelSource.java:3: error: method does not override or implement a method from a supertype
    @Override
    ^
"""

FLAT = """\
package net.minecraft.world.level.levelgen;

    @Override
    public ChunkGeneratorStructureState createState(HolderLookup<StructureSet> lookup, RandomState state, long seed, org.spigotmc.SpigotWorldConfig conf) { // Spigot
"""


class RequiredMembersTest(unittest.TestCase):
    def run_script(self, adapter):
        with tempfile.TemporaryDirectory() as root:
            gap = os.path.join(root, "vanilla-gap.txt")

            with open(gap, "w", encoding="utf-8") as handle:
                handle.write(GAP)

            argv = [sys.executable, SCRIPT, gap, os.path.join(root, "tree")]

            if adapter:
                source = os.path.join(root, "adapter")
                os.makedirs(os.path.join(source, "net", "minecraft", "world", "level", "levelgen"))

                with open(os.path.join(source, "net", "minecraft", "world", "level", "levelgen", "FlatLevelSource.java"),
                          "w", encoding="utf-8") as handle:
                    handle.write(FLAT)

                argv.append(source)

            return subprocess.run(argv, capture_output=True, text=True, check=True, encoding="utf-8",
                                  env=dict(os.environ, PYTHONIOENCODING="utf-8")).stdout

    def test_enum_member(self):
        out = self.run_script(adapter=False)
        self.assertIn("FrequencyReductionMethod  (1)\n    method    shouldGenerate\n", out)

    def test_override_reads_source(self):
        self.assertIn("FlatLevelSource  (1)\n    method    createState\n", self.run_script(adapter=True))
        # ソースの置き場が無ければ名前が分からないので、何も足さない
        self.assertNotIn("createState", self.run_script(adapter=False))


if __name__ == "__main__":
    unittest.main()
