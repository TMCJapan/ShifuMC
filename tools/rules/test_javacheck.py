import os
import tempfile
import unittest
from unittest import mock

import javacheck


def touch(path, text=""):
    os.makedirs(os.path.dirname(path), exist_ok=True)

    with open(path, "w", encoding="utf-8") as handle:
        handle.write(text)


class JdkTest(unittest.TestCase):
    def test_major(self):
        self.assertEqual(javacheck.jdk_major("1.14"), (17, 17))
        self.assertEqual(javacheck.jdk_major("1.20.4"), (17, 17))
        self.assertEqual(javacheck.jdk_major("1.20.5"), (21, 21))
        self.assertEqual(javacheck.jdk_major("1.21.11"), (21, 21))
        self.assertEqual(javacheck.jdk_major("26.1.1"), (25, None))

    def test_find(self):
        with tempfile.TemporaryDirectory() as root:
            for name, version in (("j17", "17.0.2"), ("j21", "21.0.1"), ("j25", "25.0.3")):
                touch(os.path.join(root, name, "release"), f'JAVA_VERSION="{version}"\n')

            home = lambda name: os.path.join(root, name)
            environ = {"SHIFU_JDK17": home("j17"), "SHIFU_JDK21": home("j21"), "JAVA_HOME": home("j25")}
            self.assertEqual(javacheck.find_jdk("1.16.5", {}, environ), home("j17"))
            self.assertEqual(javacheck.find_jdk("1.21", {}, environ), home("j21"))
            # SHIFU_JDK25 が無ければ JAVA_HOME
            self.assertEqual(javacheck.find_jdk("26.3", {}, environ), home("j25"))
            # local.toml の jdk が先
            self.assertEqual(javacheck.find_jdk("1.21", {"jdk": home("j21")}, {}), home("j21"))
            # 合わないものは飛ばす
            with self.assertRaises(SystemExit):
                javacheck.find_jdk("1.21", {"jdk": home("j17")}, {"JAVA_HOME": home("j25")})


class ClasspathTest(unittest.TestCase):
    def make(self, root, mc):
        run = os.path.join(root, "build", mc, "run")
        touch(os.path.join(run, "versions", mc, f"paper-{mc}.jar"))
        touch(os.path.join(run, "libraries", "b", "lib-b.jar"))
        touch(os.path.join(run, "libraries", "a", "lib-a.jar"))
        gradle = os.path.join(root, "gradle")
        base = os.path.join(gradle, "caches", "modules-2", "files-2.1")
        touch(os.path.join(base, "org.jetbrains", "annotations", "26.0.2", "x", "annotations-26.0.2.jar"))
        touch(os.path.join(base, "org.checkerframework", "checker-qual", "3.49.2", "y", "checker-qual-3.49.2.jar"))

        return {"mc": mc}, gradle

    def test_new(self):
        with tempfile.TemporaryDirectory() as root, mock.patch.object(javacheck, "ROOT", root):
            conf, gradle = self.make(root, "1.21.4")
            jars = [os.path.relpath(one, root).replace(os.sep, "/") for one in
                    javacheck.classpath("1.21.4", conf, gradle)]
            self.assertEqual(jars, [
                "build/1.21.4/run/versions/1.21.4/paper-1.21.4.jar",
                "build/1.21.4/run/libraries/a/lib-a.jar",
                "build/1.21.4/run/libraries/b/lib-b.jar",
                "gradle/caches/modules-2/files-2.1/org.jetbrains/annotations/26.0.2/x/annotations-26.0.2.jar",
                "gradle/caches/modules-2/files-2.1/org.checkerframework/checker-qual/3.49.2/y/checker-qual-3.49.2.jar",
            ])

    def test_old_puts_classes_first(self):
        with tempfile.TemporaryDirectory() as root, mock.patch.object(javacheck, "ROOT", root):
            conf, gradle = self.make(root, "1.20.4")
            jars = javacheck.classpath("1.20.4", conf, gradle)
            self.assertTrue(jars[0].endswith("Paper-Server/build/classes/java/main"))
            self.assertTrue(jars[1].endswith("paper-1.20.4.jar"))

    def test_no_jar(self):
        with tempfile.TemporaryDirectory() as root, mock.patch.object(javacheck, "ROOT", root):
            with self.assertRaises(SystemExit):
                javacheck.classpath("1.21.4", {"mc": "1.21.4"}, root)


class ErrorsTest(unittest.TestCase):
    def test_errors(self):
        out = "C:/x/out"
        log = "\n".join([
            "C:\\x\\out\\vanilla\\a\\B.java:12: error: cannot find symbol",
            "        foo();",
            "        ^",
            "  symbol:   method foo()",
            "  location: class B",
            "C:/x/out/src/src/event/C.java:3: error: ';' expected",
            "2 errors",
        ])
        self.assertEqual(javacheck.errors_of(log, out), [
            "vanilla/a/B.java: cannot find symbol | symbol: method foo()",
            "src/src/event/C.java: ';' expected",
        ])


if __name__ == "__main__":
    unittest.main()
