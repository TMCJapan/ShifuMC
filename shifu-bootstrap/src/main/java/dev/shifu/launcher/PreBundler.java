// PreBundler.java @..1.17.1
// SPDX-License-Identifier: GPL-3.0-only
package dev.shifu.launcher;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * 1.17.1 以前の Shifu のサーバーを組み立てる。
 *
 * <p>1.18 からの vanilla の server.jar は bundler で、paperclip 3 は中の
 * {@code META-INF/versions/<バージョン>/server-<バージョン>.jar} に差分を当てる。1.17.1 以前の server.jar は
 * ライブラリを抱えた 1 つの jar で、paperclip 3 が差分を当てる先が無い。
 * Shifu のサーバーは差分の元を「落とした server.jar そのもの」({@code patches.list} の元のパスが {@code *})にして、
 * ここで当てる。並べ方(download-context、versions.list、libraries.list、差分の置き場)は paperclip 3 と同じ。
 * 差分は bsdiff で、当てる処理は同梱の paperclip のもの({@code paperclip.libs.io.sigpipe.jbsdiff.Patch})を使う。
 */
final class PreBundler {
	/** patches.list の元のパスがこれなら、落とした server.jar の全体が元。 */
	static final String WHOLE_JAR = "*";

	private PreBundler() {
	}

	/** この paperclip が 1.17.1 以前の形か。 */
	static boolean applies(Path paperclip) throws IOException {
		try (ZipFile zip = new ZipFile(paperclip.toFile())) {
			for (String[] parts : lines(zip, "META-INF/patches.list")) {
				if (parts.length == 7 && WHOLE_JAR.equals(parts[4])) {
					return true;
				}
			}
		}

		return false;
	}

	static void assemble(Downloader downloader, Path serverDir, Path paperclip) throws IOException, InterruptedException {
		try (ZipFile zip = new ZipFile(paperclip.toFile())) {
			List<String[]> context = lines(zip, "META-INF/download-context");

			if (context.size() != 1 || context.get(0).length != 3) {
				throw new IOException(paperclip + ": META-INF/download-context must be one line of <sha256> <url> <name>");
			}

			Path vanilla = serverDir.resolve("cache").resolve(context.get(0)[2]);
			Log.info("downloading %s", vanilla.getFileName());
			downloader.download(context.get(0)[1], vanilla, context.get(0)[0]);

			extractLibraries(zip, serverDir.resolve("libraries"));

			for (String[] patch : lines(zip, "META-INF/patches.list")) {
				applyPatch(zip, paperclip, patch, vanilla, serverDir);
			}
		}
	}

	private static void extractLibraries(ZipFile zip, Path librariesDir) throws IOException {
		Path root = librariesDir.toAbsolutePath().normalize();

		for (String[] parts : lines(zip, "META-INF/libraries.list")) {
			if (parts.length < 3) {
				throw new IOException("invalid libraries.list entry: " + String.join("\t", parts));
			}

			Path target = root.resolve(parts[2]).normalize();

			if (!target.startsWith(root)) {
				throw new IOException("libraries.list entry escapes its root: " + parts[2]);
			}
			if (Files.isRegularFile(target) && parts[0].equalsIgnoreCase(Downloader.sha256(target))) {
				continue;
			}

			ZipEntry entry = zip.getEntry("META-INF/libraries/" + parts[2]);

			if (entry == null) {
				throw new IOException("library is not bundled: " + parts[2]);
			}

			Files.createDirectories(target.getParent());
			Path temp = target.resolveSibling(target.getFileName() + ".part");

			try (InputStream in = zip.getInputStream(entry)) {
				Files.copy(in, temp, StandardCopyOption.REPLACE_EXISTING);
			}

			if (!parts[0].equalsIgnoreCase(Downloader.sha256(temp))) {
				Files.deleteIfExists(temp);
				throw new IOException("checksum mismatch for bundled library " + parts[2]);
			}

			Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
		}
	}

	private static void applyPatch(ZipFile zip, Path paperclip, String[] parts, Path vanilla, Path serverDir)
			throws IOException {
		// <location> <元の sha256> <差分の sha256> <出来上がりの sha256> <元のパス> <差分のパス> <出来上がりのパス>
		if (parts.length != 7 || !WHOLE_JAR.equals(parts[4])) {
			throw new IOException("unsupported patches.list entry: " + String.join("\t", parts));
		}

		Path output = serverDir.resolve(parts[0]).resolve(parts[6]);

		if (Files.isRegularFile(output) && parts[3].equalsIgnoreCase(Downloader.sha256(output))) {
			return;
		}
		if (!parts[1].equalsIgnoreCase(Downloader.sha256(vanilla))) {
			throw new IOException("checksum mismatch for " + vanilla);
		}

		ZipEntry entry = zip.getEntry("META-INF/" + parts[0] + "/" + parts[5]);

		if (entry == null) {
			throw new IOException("patch is not bundled: " + parts[5]);
		}

		byte[] patch;

		try (InputStream in = zip.getInputStream(entry)) {
			patch = in.readAllBytes();
		}

		if (!parts[2].equalsIgnoreCase(sha256(patch))) {
			throw new IOException("checksum mismatch for patch " + parts[5]);
		}

		Log.info("applying Shifu patches to %s", vanilla.getFileName());
		Files.createDirectories(output.getParent());
		Path temp = output.resolveSibling(output.getFileName() + ".part");

		try (URLClassLoader loader = new URLClassLoader(new URL[] {paperclip.toUri().toURL()},
				ClassLoader.getPlatformClassLoader());
				OutputStream out = Files.newOutputStream(temp)) {
			Method apply = loader.loadClass("paperclip.libs.io.sigpipe.jbsdiff.Patch")
					.getMethod("patch", byte[].class, byte[].class, OutputStream.class);
			apply.invoke(null, Files.readAllBytes(vanilla), patch, out);
		} catch (InvocationTargetException e) {
			Files.deleteIfExists(temp);
			throw new IOException("failed to patch " + vanilla, e.getCause());
		} catch (ReflectiveOperationException e) {
			Files.deleteIfExists(temp);
			throw new IOException(paperclip + " does not bundle paperclip's bsdiff", e);
		}

		if (!parts[3].equalsIgnoreCase(Downloader.sha256(temp))) {
			Files.deleteIfExists(temp);
			throw new IOException("patched jar does not match: " + output);
		}

		Files.move(temp, output, StandardCopyOption.REPLACE_EXISTING);
	}

	private static List<String[]> lines(ZipFile zip, String name) throws IOException {
		List<String[]> out = new ArrayList<>();
		ZipEntry entry = zip.getEntry(name);

		if (entry == null) {
			return out;
		}

		try (BufferedReader reader = new BufferedReader(new InputStreamReader(zip.getInputStream(entry),
				StandardCharsets.UTF_8))) {
			for (String line; (line = reader.readLine()) != null;) {
				if (!line.isBlank() && !line.startsWith("#")) {
					out.add(line.split("\t", -1));
				}
			}
		}

		return out;
	}

	private static String sha256(byte[] data) {
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}
}
