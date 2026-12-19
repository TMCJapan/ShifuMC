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
main\\java\\net\\minecraft\\world\\level\\block\\entity\\LecternBlockEntity.java:8: error: method does not override or implement a method from a supertype
    @Override
    ^
"""

FLAT = """\
package net.minecraft.world.level.levelgen;

    @Override
    public ChunkGeneratorStructureState createState(HolderLookup<StructureSet> lookup, RandomState state, long seed, org.spigotmc.SpigotWorldConfig conf) { // Spigot
"""

# 1.14 の bookAccess(patches/anon が無名クラスに Paper の Container の実装を足したもの)
LECTERN = """\
package net.minecraft.world.level.block.entity;

public class LecternBlockEntity extends BlockEntity implements Clearable, MenuProvider {
    public final Container bookAccess = new Container() {
        public int getContainerSize() {
            return "{".length();
        }
    @Override
    public java.util.List<ItemStack> getContents() {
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

                lectern = os.path.join(source, "net", "minecraft", "world", "level", "block", "entity")
                os.makedirs(lectern)

                with open(os.path.join(lectern, "LecternBlockEntity.java"), "w", encoding="utf-8") as handle:
                    handle.write(LECTERN)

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

    def test_override_in_anonymous_class(self):
        # 無名クラスの中の @Override は、外の型ではなく無名クラスの親の型に要る
        out = self.run_script(adapter=True)
        self.assertIn("Container  (1)\n    method    getContents\n", out)
        self.assertNotIn("LecternBlockEntity", out)


if __name__ == "__main__":
    unittest.main()
