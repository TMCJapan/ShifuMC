// Borrow.java @..1.14.3
// SPDX-License-Identifier: GPL-3.0-only
package dev.shifu.launcher;

import java.io.IOException;
// @..1.14.1
import java.io.InputStream;
import java.nio.ByteBuffer;
// @end
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
// @..1.14.1
import java.util.Collections;
// @end
import java.util.HashMap;
// @..1.14.1
import java.util.HashSet;
// @end
import java.util.List;
import java.util.Map;
// @..1.14.1
import java.util.Set;
// @end
import java.util.TreeMap;
// @..1.14.1
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
// @end

// dev.shifu.launcher.Borrow @..1.14.1
/**
 * Mojang がサーバーの対応表を配っていないバージョン(1.14.3 以前)の proguard を、1.14.4 の公式の対応表から作る。
 *
 * <p>Fabric の intermediary はバージョンをまたいで同じ要素に同じ名前を付けるので、それを軸に 1.14.4 の名前を写す。
 * 1.14.4 に無い要素は intermediary の名前のままにする。サーバーの jar はビルドのときに
 * tools/make/borrow_mappings.py が同じ決め方で作った名前で作られているので、ここも同じ決め方で作る。
 *
 * <p>tools/make/borrow_mappings.py は、intermediary が宣言したクラスにしか書かないメソッドを、上書きした側にも
 * 1 行ずつ足す(paperweight と逆コンパイルの写しは継承をたどらない)。ここは足さない。
 * {@link Bridge} の remap と fabric-loader の tiny-remapper は継承をたどって同じ名前を当てる。
 *
 * <p>総称の上書き(Comparable.compareTo など)の本体は難読化名で、元の名前は synthetic の橋渡しにだけ残る。
 * intermediary がその本体を 1.14.4 の別の要素と結ぶとき(1.14.1 の TickNextTickData の compareTo)は、
 * tools/make/borrow_mappings.py と同じく、vanilla の jar の橋渡しから本体の名前を決める。
 *
 * <p>コンパイルしたものは {@link Namespace} が {@link Bridge} の compose に渡すだけで、配らない。
 */
// dev.shifu.launcher.Borrow @1.14.2..1.14.3
/**
 * Mojang がサーバーの対応表を配っていないバージョン(1.14.3 以前)の proguard を、1.14.4 の公式の対応表から作る。
 *
 * <p>Fabric の intermediary はバージョンをまたいで同じ要素に同じ名前を付けるので、それを軸に 1.14.4 の名前を写す。
 * 1.14.4 に無い要素は intermediary の名前のままにする。サーバーの jar はビルドのときに
 * tools/make/borrow_mappings.py が同じ決め方で作った名前で作られているので、ここも同じ決め方で作る。
 *
 * <p>tools/make/borrow_mappings.py は、intermediary が宣言したクラスにしか書かないメソッドを、上書きした側にも
 * 1 行ずつ足す(paperweight と逆コンパイルの写しは継承をたどらない)。ここは足さない。
 * {@link Bridge} の remap と fabric-loader の tiny-remapper は継承をたどって同じ名前を当てる。
 *
 * <p>コンパイルしたものは {@link Namespace} が {@link Bridge} の compose に渡すだけで、配らない。
 */
final class Borrow {
	static final String BASE = "1.14.4";

// Borrow.WORD @..1.14.1
	private static final Pattern WORD = Pattern.compile("[a-z][a-zA-Z]{3,}");

	private static final Map<Character, String> PRIMITIVES = Map.of('V', "void", 'Z', "boolean", 'B', "byte",
			'C', "char", 'S', "short", 'I', "int", 'J', "long", 'F', "float", 'D', "double");

	private Borrow() {
	}

	/** intermediary(tiny v2)の 1 クラス。 */
	private record TinyClass(String intermediary, Map<String, String> members) {
	}

// Borrow.compose @1.14.2..1.14.3
	/**
	 * @param baseProguard       1.14.4 の Mojang の対応表
	 * @param baseIntermediary   1.14.4 の intermediary(tiny v2)
	 * @param targetIntermediary そのバージョンの intermediary(tiny v2)
	 * @param out                そのバージョンの proguard
	 */
	static void compose(Path baseProguard, Path baseIntermediary, Path targetIntermediary, Path out)
			throws IOException {
		Map<String, TinyClass> base = readIntermediary(baseIntermediary);
		Map<String, String> classNames = new HashMap<>();
		Map<String, String> memberNames = new HashMap<>();
		baseNames(Files.readAllLines(baseProguard, StandardCharsets.UTF_8), base, classNames, memberNames);

		Map<String, TinyClass> target = readIntermediary(targetIntermediary);
		Map<String, String> named = new HashMap<>();

		for (String obf : target.keySet()) {
			className(obf, target, classNames, named);
		}

		List<String> lines = new ArrayList<>();
		lines.add("# Shifu: " + BASE + " の Mojang の対応表を intermediary で写したもの。配らない");

		for (Map.Entry<String, TinyClass> entry : new TreeMap<>(target).entrySet()) {
			String obf = entry.getKey();
			lines.add(named.get(obf).replace('/', '.') + " -> " + obf.replace('/', '.') + ":");

			for (Map.Entry<String, String> member : new TreeMap<>(entry.getValue().members()).entrySet()) {
				String[] key = member.getKey().split("\t");
				String name = memberNames.getOrDefault(member.getValue(), member.getValue());

				if (key[0].equals("f")) {
					lines.add("    " + javaType(key[1], new int[] {0}, named) + " " + name + " -> " + key[2]);
					continue;
				}

				int[] at = {1};
				List<String> args = new ArrayList<>();

				while (key[1].charAt(at[0]) != ')') {
					args.add(javaType(key[1], at, named));
				}

				at[0]++;
				lines.add("    " + javaType(key[1], at, named) + " " + name + "(" + String.join(",", args) + ") -> "
						+ key[2]);
			}
		}

		Files.write(out, lines, StandardCharsets.UTF_8);
	}

// Borrow.compose @..1.14.1
	/**
	 * @param baseProguard       1.14.4 の Mojang の対応表
	 * @param baseIntermediary   1.14.4 の intermediary(tiny v2)
	 * @param targetIntermediary そのバージョンの intermediary(tiny v2)
	 * @param vanillaJar         そのバージョンの Mojang のサーバーの jar(橋渡しを読む)
	 * @param out                そのバージョンの proguard
	 */
	static void compose(Path baseProguard, Path baseIntermediary, Path targetIntermediary, Path vanillaJar, Path out)
			throws IOException {
		Map<String, TinyClass> base = readIntermediary(baseIntermediary);
		Map<String, String> classNames = new HashMap<>();
		Map<String, String> memberNames = new HashMap<>();
		baseNames(Files.readAllLines(baseProguard, StandardCharsets.UTF_8), base, classNames, memberNames);

		Map<String, TinyClass> target = readIntermediary(targetIntermediary);
		Map<String, Map<String, String>> renamed = bridges(vanillaJar);
		Map<String, String> named = new HashMap<>();

		for (String obf : target.keySet()) {
			className(obf, target, classNames, named);
		}

		List<String> lines = new ArrayList<>();
		lines.add("# Shifu: " + BASE + " の Mojang の対応表を intermediary で写したもの。配らない");

		for (Map.Entry<String, TinyClass> entry : new TreeMap<>(target).entrySet()) {
			String obf = entry.getKey();
			lines.add(named.get(obf).replace('/', '.') + " -> " + obf.replace('/', '.') + ":");

			for (Map.Entry<String, String> member : new TreeMap<>(entry.getValue().members()).entrySet()) {
				String[] key = member.getKey().split("\t");
				String name = memberNames.getOrDefault(member.getValue(), member.getValue());

				if (key[0].equals("m")) {
					name = renamed.getOrDefault(obf, Map.of()).getOrDefault(key[2] + "\t" + key[1], name);
				}

				if (key[0].equals("f")) {
					lines.add("    " + javaType(key[1], new int[] {0}, named) + " " + name + " -> " + key[2]);
					continue;
				}

				int[] at = {1};
				List<String> args = new ArrayList<>();

				while (key[1].charAt(at[0]) != ')') {
					args.add(javaType(key[1], at, named));
				}

				at[0]++;
				lines.add("    " + javaType(key[1], at, named) + " " + name + "(" + String.join(",", args) + ") -> "
						+ key[2]);
			}
		}

		Files.write(out, lines, StandardCharsets.UTF_8);
	}

	/**
	 * 1.14.4 に無い入れ子のクラスは、外側の名前の下に intermediary の短い名前で置く
	 * (外側と別の package に出すと、入れ子の関係が崩れる)。
	 */
	private static String className(String obf, Map<String, TinyClass> target, Map<String, String> classNames,
			Map<String, String> named) {
		String done = named.get(obf);

		if (done != null) {
			return done;
		}

		String intermediary = target.get(obf).intermediary();
		String outer = obf.contains("$") ? obf.substring(0, obf.lastIndexOf('$')) : null;
		String name;

		if (classNames.containsKey(intermediary)) {
			name = classNames.get(intermediary);
		} else if (outer != null && target.containsKey(outer)) {
			name = className(outer, target, classNames, named) + "$"
					+ intermediary.substring(intermediary.lastIndexOf('$') + 1);
		} else {
			name = intermediary;
		}

		named.put(obf, name);

		return name;
	}

	/** {@code 難読化のクラス -> (intermediary のクラス, {種類\t記述子\t難読化名 -> intermediary の名前})} */
	private static Map<String, TinyClass> readIntermediary(Path tiny) throws IOException {
		List<String> lines = Files.readAllLines(tiny, StandardCharsets.UTF_8);
		String[] header = lines.get(0).split("\t");

		if (header.length < 5 || !header[3].equals("official") || !header[4].equals("intermediary")) {
			throw new IOException("not an official -> intermediary tiny v2: " + tiny);
		}

		Map<String, TinyClass> classes = new HashMap<>();
		TinyClass current = null;

		for (String line : lines.subList(1, lines.size())) {
			String[] parts = line.split("\t", -1);

			if (parts[0].equals("c")) {
				current = new TinyClass(parts[2], new HashMap<>());
				classes.put(parts[1], current);
			} else if (parts.length > 4 && parts[0].isEmpty() && (parts[1].equals("f") || parts[1].equals("m"))) {
				current.members().put(parts[1] + "\t" + parts[2] + "\t" + parts[3], parts[4]);
			}
		}

		return classes;
	}

	/** 1.14.4 の対応表から、intermediary の名前 -> Mojang の名前(クラスとメンバー)を引く。 */
	private static void baseNames(List<String> proguard, Map<String, TinyClass> base,
			Map<String, String> classNames, Map<String, String> memberNames) {
		Map<String, String> toObf = new HashMap<>();

		for (String line : proguard) {
			if (!line.isEmpty() && !line.startsWith("#") && !line.startsWith(" ")) {
				String[] parts = line.substring(0, line.length() - 1).split(" -> ");
				toObf.put(parts[0], parts[1]);
			}
		}

		TinyClass current = null;

		for (String line : proguard) {
			if (line.isEmpty() || line.startsWith("#")) {
				continue;
			}

			if (!line.startsWith(" ")) {
				String[] parts = line.substring(0, line.length() - 1).split(" -> ");
				current = base.get(parts[1].replace('.', '/'));

				if (current != null) {
					classNames.put(current.intermediary(), parts[0].replace('.', '/'));
				}

				continue;
			}

			if (current == null) {
				continue;
			}

			String[] parts = line.strip().split(" -> ");
			String left = parts[0];

			if (Character.isDigit(left.charAt(0))) {
				left = left.substring(left.lastIndexOf(':') + 1);
			}

			int space = left.indexOf(' ');
			String type = left.substring(0, space);
			String name = left.substring(space + 1);
			String key;

			if (name.contains("(")) {
				StringBuilder desc = new StringBuilder("(");
				String args = name.substring(name.indexOf('(') + 1, name.length() - 1);
				name = name.substring(0, name.indexOf('('));

				for (String arg : args.split(",")) {
					if (!arg.isEmpty()) {
						desc.append(descriptor(arg, toObf));
					}
				}

				key = "m\t" + desc.append(')').append(descriptor(type, toObf)) + "\t" + parts[1];
			} else {
				key = "f\t" + descriptor(type, toObf) + "\t" + parts[1];
			}

			String intermediary = current.members().get(key);

			// 難読化されていない名前(<init>、toString、Runnable.run など)は intermediary に無い
			if (intermediary != null) {
				memberNames.put(intermediary, name);
			}
		}
	}

// Borrow.bridges @..1.14.1
	/**
	 * {@code 難読化のクラス -> {本体の難読化名\t記述子 -> 橋渡しの名前}}。名前の付いた synthetic の橋渡しがあり、
	 * 同じ名前の本体が無く、引数の数と戻り値の種類が同じ難読化名の本体が 1 つだけのとき、その本体に橋渡しの名前を付ける。
	 */
	private static Map<String, Map<String, String>> bridges(Path jar) throws IOException {
		Map<String, Map<String, String>> out = new HashMap<>();

		try (ZipFile zip = new ZipFile(jar.toFile())) {
			for (ZipEntry entry : Collections.list(zip.entries())) {
				String path = entry.getName();

				if (!path.endsWith(".class") || (path.contains("/") && !path.startsWith("net/minecraft/"))) {
					continue;
				}

				List<String[]> methods = new ArrayList<>();
				String owner;

				try (InputStream in = zip.getInputStream(entry)) {
					owner = readMethods(ByteBuffer.wrap(in.readAllBytes()), methods);
				}

				Set<String> real = new HashSet<>();

				for (String[] method : methods) {
					if ((Integer.parseInt(method[2]) & 0x1000) == 0) {
						real.add(method[0]);
					}
				}

				for (String[] bridge : methods) {
					int access = Integer.parseInt(bridge[2]);

					if ((access & 0x1000) == 0 || !WORD.matcher(bridge[0]).matches() || bridge[0].startsWith("lambda")
							|| bridge[0].startsWith("access") || real.contains(bridge[0])) {
						continue;
					}

					List<String[]> found = new ArrayList<>();

					for (String[] method : methods) {
						if ((Integer.parseInt(method[2]) & 0x1000) == 0 && !WORD.matcher(method[0]).matches()
								&& !method[0].startsWith("<") && arity(method[1]) == arity(bridge[1])
								&& returns(method[1]) == returns(bridge[1])) {
							found.add(method);
						}
					}

					if (found.size() == 1) {
						out.computeIfAbsent(owner, k -> new HashMap<>())
								.put(found.get(0)[0] + "\t" + found.get(0)[1], bridge[0]);
					}
				}
			}
		}

		return out;
	}

// Borrow.readMethods @..1.14.1
	/** class ファイルのメソッドを {名前, 記述子, access} で並べ、クラスの名前を返す。 */
	private static String readMethods(ByteBuffer data, List<String[]> methods) {
		data.position(8);
		int count = data.getShort() & 0xFFFF;
		String[] utf8 = new String[count];
		int[] classes = new int[count];

		for (int i = 1; i < count; i++) {
			int tag = data.get() & 0xFF;

			switch (tag) {
				case 1 -> {
					byte[] bytes = new byte[data.getShort() & 0xFFFF];
					data.get(bytes);
					utf8[i] = new String(bytes, StandardCharsets.UTF_8);
				}
				case 7 -> classes[i] = data.getShort() & 0xFFFF;
				case 5, 6 -> {
					data.position(data.position() + 8);
					i++;
				}
				case 3, 4, 9, 10, 11, 12, 17, 18 -> data.position(data.position() + 4);
				case 15 -> data.position(data.position() + 3);
				case 8, 16, 19, 20 -> data.position(data.position() + 2);
				default -> throw new IllegalStateException("unknown constant pool tag " + tag);
			}
		}

		data.getShort();
		String owner = utf8[classes[data.getShort() & 0xFFFF]];
		data.getShort();
		int interfaces = data.getShort() & 0xFFFF;
		data.position(data.position() + 2 * interfaces);

		for (int kind = 0; kind < 2; kind++) {
			int members = data.getShort() & 0xFFFF;

			for (int m = 0; m < members; m++) {
				int access = data.getShort() & 0xFFFF;
				String name = utf8[data.getShort() & 0xFFFF];
				String desc = utf8[data.getShort() & 0xFFFF];
				int attributes = data.getShort() & 0xFFFF;

				for (int a = 0; a < attributes; a++) {
					data.getShort();
					int length = data.getInt();
					data.position(data.position() + length);
				}

				if (kind == 1) {
					methods.add(new String[] {name, desc, Integer.toString(access)});
				}
			}
		}

		return owner;
	}

// Borrow.arity @..1.14.1
	private static int arity(String desc) {
		int i = 1;
		int n = 0;

		while (desc.charAt(i) != ')') {
			while (desc.charAt(i) == '[') {
				i++;
			}

			i = desc.charAt(i) == 'L' ? desc.indexOf(';', i) + 1 : i + 1;
			n++;
		}

		return n;
	}

// Borrow.returns @..1.14.1
	private static char returns(String desc) {
		char kind = desc.charAt(desc.indexOf(')') + 1);
		return kind == 'L' || kind == '[' ? 'L' : kind;
	}

	/** proguard の型の書き方を、難読化名の記述子にする。 */
	private static String descriptor(String type, Map<String, String> toObf) {
		int dims = 0;

		while (type.endsWith("[]")) {
			type = type.substring(0, type.length() - 2);
			dims++;
		}

		String code = null;

		for (Map.Entry<Character, String> primitive : PRIMITIVES.entrySet()) {
			if (primitive.getValue().equals(type)) {
				code = String.valueOf(primitive.getKey());
			}
		}

		if (code == null) {
			code = "L" + toObf.getOrDefault(type, type).replace('.', '/') + ";";
		}

		return "[".repeat(dims) + code;
	}

	/** 難読化名の記述子の at[0] から 1 つの型を読み、proguard の型の書き方で返す。 */
	private static String javaType(String desc, int[] at, Map<String, String> named) {
		int dims = 0;

		while (desc.charAt(at[0]) == '[') {
			dims++;
			at[0]++;
		}

		String type;

		if (desc.charAt(at[0]) == 'L') {
			int end = desc.indexOf(';', at[0]);
			String name = desc.substring(at[0] + 1, end);
			type = named.getOrDefault(name, name).replace('/', '.');
			at[0] = end + 1;
		} else {
			type = PRIMITIVES.get(desc.charAt(at[0]));
			at[0]++;
		}

		return type + "[]".repeat(dims);
	}
}
