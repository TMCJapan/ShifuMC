package dev.shifu.lvtmatch;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.BasicInterpreter;
import org.objectweb.asm.tree.analysis.BasicValue;

/**
 * クラスファイルが JVM に読めるかを確かめる。
 *
 * <pre>
 * java -cp build/&lt;バージョン&gt;/lvtmatch;&lt;asm.cp&gt; dev.shifu.lvtmatch.ClassCheck <クラスの置き場> <相対パスの一覧>
 * </pre>
 *
 * <p>paperweight が codebook で名前を戻した公式 jar には、{@code javap} では正常に見えるのに
 * JVM が {@code ClassFormatError: Illegal field name} で弾くクラスが混ざる
 * (1.21.11 の {@code BundlerInfo$1$1})。{@code keep_vanilla_classes.py} が公式の
 * バイトコードへ戻したあと、そのクラスを 1 つずつ読ませて落ちるものを並べる。
 *
 * <p>読み込み(parse)のほかに、各メソッドのバイトコードを ASM で解析して、宣言した max_stack /
 * max_locals に収まるかを見る。1.21.10 の codebook(paperweight 2.0.0-beta.19)は定数を
 * {@code getstatic} で読む形に戻したのに max_stack を公式のまま残したクラスを出し
 * ({@code DoubleHighBlockItem.placeBlock})、それは読み込みでは通って、使うときの検証で
 * {@code VerifyError: Operand stack overflow} になる。
 *
 * <p>親クラスがライブラリにあって解決できない {@code NoClassDefFoundError} は parse が
 * 通ったあとに出るので、失敗に数えない。
 */
public final class ClassCheck {
    public static void main(final String[] args) throws IOException {
        final Path classes = Path.of(args[0]);
        final List<String> names = Files.readAllLines(Path.of(args[1]), StandardCharsets.UTF_8);
        int failed = 0;

        try (URLClassLoader loader = new URLClassLoader(new URL[] {classes.toUri().toURL()},
                ClassLoader.getPlatformClassLoader())) {
            for (final String rel : names) {
                if (rel.isBlank() || !rel.endsWith(".class")) {
                    continue;
                }

                final String name = rel.substring(0, rel.length() - ".class".length()).replace('/', '.');

                try {
                    Class.forName(name, false, loader);
                } catch (final ClassFormatError e) {
                    System.out.println("FAIL " + rel + " " + e);
                    failed++;
                    continue;
                } catch (final NoClassDefFoundError | ClassNotFoundException e) {
                    // 親や参照先がここに無いだけ。parse は通っている
                } catch (final Throwable t) {
                    System.out.println("FAIL " + rel + " " + t);
                    failed++;
                    continue;
                }

                final String frames = frames(classes.resolve(rel));

                if (frames != null) {
                    System.out.println("FAIL " + rel + " " + frames);
                    failed++;
                }
            }
        }

        System.out.println("failed " + failed);
    }

    /** バイトコードが宣言した max_stack / max_locals に収まらないメソッドがあれば、その理由。無ければ null。 */
    private static String frames(final Path file) throws IOException {
        final ClassNode node = new ClassNode();
        new ClassReader(Files.readAllBytes(file)).accept(node, 0);

        for (final MethodNode method : node.methods) {
            if (method.instructions.size() == 0) {
                continue;
            }

            try {
                new Analyzer<BasicValue>(new BasicInterpreter()).analyze(node.name, method);
            } catch (final AnalyzerException e) {
                return method.name + method.desc + ": " + e.getMessage();
            }
        }

        return null;
    }
}
