// SPDX-License-Identifier: GPL-3.0-only
package dev.shifu.launcher;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** {@code shifu.properties}。無ければ既定値で作る。 */
record LauncherConfig(String minecraftVersion, String paperBuild, String loaderVersion,
		String serverPaperclip, boolean vanillaParity, String worldData, String loginEvent, String bukkitCommands, String proxyLogin, List<String> jvmArgs) {

	private static final String TEMPLATE = """
			# Shifu launcher configuration.

			# 対象の Minecraft バージョン。Paper が対応しているものだけ指定できる。
			minecraft-version = %s

			# Paper のビルド番号。latest でその時点の最新を取る。
			paper-build = latest

			# Shifu 自身のサーバー(paperclip 形式)。パスか URL。
			# 空なら同じフォルダの shifu-server*.jar から minecraft-version のバージョンのものを使う。
			# それも無ければ Paper 公式ビルドをそのまま組み立てる(イベント発火層は入らない)。
			# Windows のパスはそのまま書く(C:\\server\\shifu-server.jar)。
			server-paperclip =

			# fabric-loader のバージョン。
			fabric-loader-version = %s

			# Paper が vanilla から変えている挙動を、設定で戻せる範囲で戻す。
			# 何を戻しているかは docs/VANILLA-PARITY.md を参照。
			vanilla-parity = true

			# 世界データの持ち方。vanilla はオーバーワールドの世界データを全ての世界で使う。
			# per-world は Paper と同じく世界ごとに持つ。Paper の世界を持ち込むと per-world に書き換える。
			world-data = vanilla

			# PlayerLoginEvent を出す段。vanilla は世界に入れる直前に出す。
			# paper は PlayerLoginEvent に登録があるときだけ、Paper と同じくログインの段で出す。
			login-event = vanilla

			# Bukkit が自分で登録するコマンド(help、reload、version、timings など)の名前。
			# vanilla は bukkit: の付いた名前だけ。プラグインがあるときは vanilla に無い名前を接頭辞なしでも足す。
			# paper は Paper と同じく接頭辞なしでも登録する。
			bukkit-commands = vanilla

			# Paper がプロキシを前提に login へ足している処理(名前の字の検査、同じ名前の人を切る、など)。
			# vanilla は入れない。paper は Paper と同じく入れる。
			proxy-login = vanilla

			# サーバー JVM に渡す引数。空白を含む引数は引用符で囲める
			# (jvm-args = -Xmx2G "-javaagent:C:\\Program Files\\agent.jar")。
			jvm-args = -Xmx2G
			""";

	static LauncherConfig load(Path serverDir, String defaultMinecraftVersion, String defaultLoaderVersion)
			throws IOException {
		Path file = serverDir.resolve("shifu.properties");

		if (!Files.exists(file)) {
			Files.writeString(file,
					String.format(TEMPLATE, defaultMinecraftVersion, defaultLoaderVersion),
					StandardCharsets.UTF_8);
			Log.info("wrote %s", file.getFileName());
		}

		Map<String, String> properties = read(file);
		useDefaultForUnknownValues(properties);

		return new LauncherConfig(
				properties.getOrDefault("minecraft-version", defaultMinecraftVersion),
				properties.getOrDefault("paper-build", "latest"),
				properties.getOrDefault("fabric-loader-version", defaultLoaderVersion),
				properties.getOrDefault("server-paperclip", ""),
				Boolean.parseBoolean(properties.getOrDefault("vanilla-parity", "true")),
				properties.getOrDefault("world-data", "vanilla"),
				properties.getOrDefault("login-event", "vanilla"),
				properties.getOrDefault("bukkit-commands", "vanilla"),
				properties.getOrDefault("proxy-login", "vanilla"),
				parseJvmArgs(properties.getOrDefault("jvm-args", "-Xmx2G")));
	}

	/**
	 * 値を選ぶキーに認めない値が書かれていたら、警告を出して既定の値(並びの最初)にする。
	 * これまでは黙って既定の扱いになり({@code vanilla-parity = yes} は false、{@code world-data = per_world} は vanilla)、
	 * 書いた設定が効いていないことに気づけなかった。vanilla-parity は Boolean.parseBoolean と同じく大文字小文字を見ない。
	 */
	private static void useDefaultForUnknownValues(Map<String, String> properties) {
		useDefaultForUnknownValue(properties, "vanilla-parity", true, "true", "false");
		useDefaultForUnknownValue(properties, "world-data", false, "vanilla", "per-world");
		useDefaultForUnknownValue(properties, "login-event", false, "vanilla", "paper");
		useDefaultForUnknownValue(properties, "bukkit-commands", false, "vanilla", "paper");
		useDefaultForUnknownValue(properties, "proxy-login", false, "vanilla", "paper");
	}

	private static void useDefaultForUnknownValue(Map<String, String> properties, String key, boolean ignoreCase,
			String... allowed) {
		String value = properties.get(key);

		if (value == null) {
			return;
		}

		for (String candidate : allowed) {
			if (ignoreCase ? candidate.equalsIgnoreCase(value) : candidate.equals(value)) {
				return;
			}
		}

		Log.warn("shifu.properties: %s = %s is not %s - using %s", key, value, String.join(" or ", allowed), allowed[0]);
		properties.put(key, allowed[0]);
	}

	/**
	 * Paper の世界を持ち込んだあとで {@code world-data = per-world} にする。
	 * キーがあればその行を書き換え、無ければ末尾に足す(このキーが入る前のランチャが書いた shifu.properties)。
	 * キーの見分け方は {@link #read} と同じ。書き換える前の値を返す(キーが無ければ null)。
	 */
	static String usePerWorldData(Path serverDir) throws IOException {
		Path file = serverDir.resolve("shifu.properties");
		String original = Files.readString(file, StandardCharsets.UTF_8);
		List<String> lines = new ArrayList<>(original.lines().toList());
		boolean replaced = false;
		String before = null;

		for (int i = 0; i < lines.size(); i++) {
			String trimmed = lines.get(i).trim();
			String rest = trimmed.startsWith("world-data") ? trimmed.substring("world-data".length()).trim() : null;

			if (rest != null && (rest.isEmpty() || rest.charAt(0) == '=' || rest.charAt(0) == ':')) {
				before = rest.isEmpty() ? "" : rest.substring(1).trim();
				lines.set(i, "world-data = per-world");
				replaced = true;
			}
		}

		if (!replaced) {
			lines.add("");
			lines.add("world-data = per-world");
		}

		String newline = original.contains("\r\n") ? "\r\n" : "\n";
		Files.writeString(file, String.join(newline, lines) + newline, StandardCharsets.UTF_8);
		return before;
	}

	/**
	 * {@code java.util.Properties} は値の中のバックスラッシュをエスケープとして読む。
	 * {@code server-paperclip = C:\temp\x} は {@code C:<TAB>empx} になり、
	 * {@code C:\Users\me} は Malformed encoding の例外で起動が落ちていた。
	 * Windows のパスを見たままに書けるよう、エスケープを解釈しない読み方にする。
	 *
	 * <p>行の形はこれまで書いてきた shifu.properties と同じで、
	 * {@code #} か {@code !} で始まる行は注記、最初の {@code =} か {@code :} までがキー。
	 * 行をまたぐ値(末尾のバックスラッシュ)は読まない。
	 */
	private static Map<String, String> read(Path file) throws IOException {
		Map<String, String> properties = new LinkedHashMap<>();

		for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
			String trimmed = line.trim();

			if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith("!")) {
				continue;
			}

			int separator = -1;

			for (int i = 0; i < trimmed.length() && separator < 0; i++) {
				if (trimmed.charAt(i) == '=' || trimmed.charAt(i) == ':') {
					separator = i;
				}
			}

			if (separator < 0) {
				properties.put(trimmed, "");
			} else {
				properties.put(trimmed.substring(0, separator).trim(),
						trimmed.substring(separator + 1).trim());
			}
		}

		return properties;
	}

	/** 空白、単一/二重引用符、バックスラッシュによる引用を解釈する。 */
	static List<String> parseJvmArgs(String value) throws IOException {
		List<String> args = new ArrayList<>();
		StringBuilder current = new StringBuilder();
		char quote = 0;
		boolean started = false;

		for (int i = 0; i < value.length(); i++) {
			char c = value.charAt(i);

			if (quote == 0 && Character.isWhitespace(c)) {
				if (started) {
					args.add(current.toString());
					current.setLength(0);
					started = false;
				}
				continue;
			}

			if ((c == '\'' && quote != '"') || (c == '"' && quote != '\'')) {
				quote = quote == 0 ? c : 0;
				started = true;
				continue;
			}

			if (c == '\\' && quote != '\'') {
				if (i + 1 >= value.length()) {
					throw new IOException("jvm-args ends with an escape character");
				}

				char next = value.charAt(i + 1);
				if (next == '\\' || next == '"' || next == '\'' || Character.isWhitespace(next)) {
					current.append(next);
					i++;
					started = true;
					continue;
				}
			}

			current.append(c);
			started = true;
		}

		if (quote != 0) {
			throw new IOException("jvm-args has an unterminated quote");
		}

		if (started) {
			args.add(current.toString());
		}

		return List.copyOf(args);
	}
}
