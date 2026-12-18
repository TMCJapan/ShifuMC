import importlib.util
import os
import unittest

PATH = os.path.join(os.path.dirname(__file__), "..", "shim", "make_classic_shim.py")
spec = importlib.util.spec_from_file_location("make_classic_shim", PATH)
shim = importlib.util.module_from_spec(spec)
spec.loader.exec_module(shim)

OLD = """package net.minecraft.world.entity;

import net.minecraft.world.entity.player.Player;

public abstract class LivingEntity {
    Player player;
}""".split("\n")

NEW = """package net.minecraft.world.entity;

import net.minecraft.world.entity.player.Player;
import org.bukkit.craftbukkit.event.CraftEventFactory;
import org.bukkit.event.entity.EntityPotionEffectEvent; // CraftBukkit
import static org.bukkit.Bukkit.getServer;
import org.bukkit.entity.Player;

public abstract class LivingEntity {
}""".split("\n")


class ImportsAskedTest(unittest.TestCase):
    def run_asked(self, asked):
        return shim.imports_asked(OLD, NEW, "net/minecraft/world/entity/LivingEntity.java", asked)

    def test_adds_paper_import_for_name_asked_by_this_file(self):
        asked = {"CraftEventFactory": {"LivingEntity"}, "EntityPotionEffectEvent": {"LivingEntity"}}
        self.assertEqual(self.run_asked(asked), [
            "import org.bukkit.craftbukkit.event.CraftEventFactory;",
            "import org.bukkit.event.entity.EntityPotionEffectEvent; // CraftBukkit",
        ])

    def test_ignores_names_asked_by_other_types(self):
        self.assertEqual(self.run_asked({"CraftEventFactory": {"Mob"}}), [])

    def test_keeps_simple_name_already_in_vanilla(self):
        # vanilla の Player を Bukkit の Player に変えない
        self.assertEqual(self.run_asked({"Player": {"LivingEntity"}}), [])

    def test_skips_static_imports(self):
        self.assertEqual(self.run_asked({"getServer": {"LivingEntity"}}), [])


if __name__ == "__main__":
    unittest.main()
