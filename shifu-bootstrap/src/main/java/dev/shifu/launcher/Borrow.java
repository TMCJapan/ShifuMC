// SPDX-License-Identifier: GPL-3.0-only
package dev.shifu.launcher;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Mojang がサーバーの対応表を配っていない版(1.14.3 以前)の proguard を、1.14.4 の公式の対応表から組む。
 *
 * <p>Fabric の intermediary は版をまたいで同じ要素に同じ名前を付けるので、それを軸に 1.14.4 の名前を写す。
 * 1.14.4 に無い要素は intermediary の名前のままにする。サーバーの jar はビルドのときに
 * tools/borrow_mappings.py が同じ規則で組んだ名前で作られているので、ここも同じ規則で組む。
 *
 * <p>tools/borrow_mappings.py は、intermediary が宣言したクラスにしか書かないメソッドを、上書きした側にも
 * 1 行ずつ足す(paperweight と逆コンパイルの写しは継承をたどらない)。ここは足さない。
 * {@link Bridge} の remap と fabric-loader の tiny-remapper は継承をたどって同じ名前を当てる。
 *
 * <p>組んだものは {@link Namespace} が {@link Bridge} の compose に渡すだけで、配らない。
 */
final class Borrow {
	static final String BASE = "1.14.4";

	private static final Map<Character, String> PRIMITIVES = Map.of('V', "void", 'Z', "boolean", 'B', "byte",
			'C', "char", 'S', "short", 'I', "int", 'J', "long", 'F', "float", 'D', "double");

	private Borrow() {
	}

	/** intermediary(tiny v2)の 1 クラス。 */
	private record TinyClass(String intermediary, Map<String, String> members) {
	}

	/**
	 * @param baseProguard       1.14.4 の Mojang の対応表
	 * @param baseIntermediary   1.14.4 の intermediary(tiny v2)
	 * @param targetIntermediary その版の intermediary(tiny v2)
	 * @param out                その版の proguard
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
