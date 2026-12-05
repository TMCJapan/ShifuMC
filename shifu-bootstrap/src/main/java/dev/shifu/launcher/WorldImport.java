// SPDX-License-Identifier: GPL-3.0-only
package dev.shifu.launcher;

import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/**
 * Paper で作った世界フォルダを、起動前に Shifu(vanilla)の並びへ移す。
 * 以下の world は server.properties の level-name。
 *
 * <p>1.21.11 の Paper はネザーを {@code world_nether/DIM-1}、ジ・エンドを {@code world_the_end/DIM1} に置く。
 * Shifu はそこを読まずに {@code world/DIM-1} を新しく作るので、ネザーが作り直しになっていた。
 * {@code world/DIM-1/region} に .mca が無ければ Shifu 側にはまだ地形が無いので、退避して入れ替える
 * (一度起動しただけでは {@code data/*.dat} しかできない)。.mca があれば、どちらを使うか決めずに止める。
 * {@code world_nether} 直下の level.dat、uid.dat、paper-world.yml は、世界ごとの世界データ
 * ({@code world-data = per-world})のために {@code world/DIM-1} の下へ同じ名前で移す。
 *
 * <p>26.2 の Paper は並びが同じだが、world_gen_settings.dat を
 * {@code world/dimensions/minecraft/overworld/data/minecraft/} にしか置かない。
 * Shifu は {@code world/data/minecraft/} に無いと「Overworld settings missing」で起動できなかった。
 * 写すと起動でき、種も同じになる。
 *
 * <p>何をどこへ移したかは {@code .shifu/world-import/<日時>.properties} に、
 * 退避した Shifu 側のフォルダは {@code .shifu/world-import/<日時>/} に置く。
 */
final class WorldImport {
	private static final String RECORD_DIR = "world-import";
	private static final List<PaperDimension> PAPER_DIMENSIONS = List.of(
			new PaperDimension("_nether", "DIM-1"),
			new PaperDimension("_the_end", "DIM1"));
	private static final List<String> PAPER_WORLD_FILES = List.of("level.dat", "uid.dat", "paper-world.yml");

	private WorldImport() {
	}

	/** 持ち込んだら true を返す。そのときは shifu.properties の world-data を per-world に書き換えてある。 */
	static boolean apply(Path serverDir, String minecraftVersion) throws IOException {
		String levelName = levelName(serverDir);
		String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
		Path recordDir = serverDir.resolve(".shifu").resolve(RECORD_DIR);
		Properties record = new Properties();
		// 1.x は DIM-1 / DIM1 の並び(確かめたのは 1.21.11)、26.x は dimensions/ の並び(確かめたのは 26.2)。
		boolean separateFolders = minecraftVersion.startsWith("1.");

		if (separateFolders) {
			moveDimensions(serverDir, levelName, recordDir.resolve(stamp), record);
		} else {
			copyWorldGenSettings(serverDir, serverDir.resolve(levelName), record);

			// 持ち込んだときだけ。world-data = per-world でも、Shifu の主世界の行商人の湧きは vanilla と同じく world/data の
			// wandering_trader.dat を読み書きする(Paper は主世界の次元のフォルダ)ので、Paper の値をそこへ写して続きにする。
			if (!record.isEmpty()) {
				copyWanderingTrader(serverDir, serverDir.resolve(levelName), record);
			}
		}

		if (record.isEmpty()) {
			return false;
		}

		Path file = recordDir.resolve(stamp + ".properties");
		Files.createDirectories(recordDir);

		try (var out = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
			record.store(out, (separateFolders ? "Paths Shifu moved" : "Files Shifu copied")
					+ " from Paper's world layout to the vanilla one (key = from, value = to)"
					+ "; world-data.before is world-data in shifu.properties before the import");
		}

		LauncherConfig.usePerWorldData(serverDir);
		Log.info("imported the Paper world (recorded in %s) - world-data is now per-world",
				relative(serverDir, file));
		return true;
	}

	private static void moveDimensions(Path serverDir, String levelName, Path backupDir, Properties record)
			throws IOException {
		Path world = serverDir.resolve(levelName);
		List<PaperDimension> found = new ArrayList<>();

		// ネザーを移したあとでジ・エンドで止まらないよう、移す前に両方を見る。
		for (PaperDimension dimension : PAPER_DIMENSIONS) {
			Path paper = serverDir.resolve(levelName + dimension.suffix()).resolve(dimension.folder());
			Path shifu = world.resolve(dimension.folder());

			if (!Files.isDirectory(paper)) {
				continue;
			}

			if (hasRegionFiles(shifu)) {
				throw new IOException(relative(serverDir, paper) + " (Paper) and " + relative(serverDir, shifu)
						+ " (Shifu) both have region files; move away the one you do not want to use");
			}

			found.add(dimension);
		}

		if (!found.isEmpty()) {
			usePerWorldData(serverDir, record);
		}

		for (PaperDimension dimension : found) {
			Path paperWorld = serverDir.resolve(levelName + dimension.suffix());
			Path shifu = world.resolve(dimension.folder());

			if (Files.exists(shifu)) {
				move(serverDir, shifu, backupDir.resolve(levelName).resolve(dimension.folder()), record);
			}

			move(serverDir, paperWorld.resolve(dimension.folder()), shifu, record);

			for (String name : PAPER_WORLD_FILES) {
				if (Files.exists(paperWorld.resolve(name))) {
					move(serverDir, paperWorld.resolve(name), shifu.resolve(name), record);
				}
			}
		}
	}

	/** 写すだけで、Paper の側は残す。 */
	private static void copyWorldGenSettings(Path serverDir, Path world, Properties record) throws IOException {
		Path shifu = world.resolve("data").resolve("minecraft").resolve("world_gen_settings.dat");
		Path paper = world.resolve("dimensions").resolve("minecraft").resolve("overworld")
				.resolve("data").resolve("minecraft").resolve("world_gen_settings.dat");

		if (Files.exists(shifu) || !Files.isRegularFile(paper)) {
			return;
		}

		Files.createDirectories(shifu.getParent());
		Files.copy(paper, shifu);
		record.setProperty(relative(serverDir, paper), relative(serverDir, shifu));
		Log.info("copied %s to %s", relative(serverDir, paper), relative(serverDir, shifu));
	}

	/**
	 * Paper の主世界の wandering_trader.dat を world/data/minecraft/ へ写す。写すだけで、Paper の側は残す。
	 * (読んだ位置: Paper 26.1.2 の paper-server/patches/sources/net/minecraft/server/MinecraftServer.java.patch:361、
	 * new WanderingTraderSpawner(savedDataStorage) の savedDataStorage は次元のフォルダの data)
	 */
	private static void copyWanderingTrader(Path serverDir, Path world, Properties record) throws IOException {
		Path shifu = world.resolve("data").resolve("minecraft").resolve("wandering_trader.dat");
		Path paper = world.resolve("dimensions").resolve("minecraft").resolve("overworld")
				.resolve("data").resolve("minecraft").resolve("wandering_trader.dat");

		if (Files.exists(shifu) || !Files.isRegularFile(paper)) {
			return;
		}

		Files.createDirectories(shifu.getParent());
		Files.copy(paper, shifu);
		record.setProperty(relative(serverDir, paper), relative(serverDir, shifu));
		Log.info("copied %s to %s", relative(serverDir, paper), relative(serverDir, shifu));
	}

	/**
	 * world-data を per-world に書き換え、書き換える前の値を記録の world-data.before に残す(鍵が無かったときは空)。
	 * 移す前・写す前に呼ぶ。移したあとで書き換えに失敗すると、次の起動では移すものが無いので、
	 * 移したフォルダのまま world-data = vanilla で起動してしまう。
	 */
	private static void usePerWorldData(Path serverDir, Properties record) throws IOException {
		String before = LauncherConfig.usePerWorldData(serverDir);
		record.setProperty("world-data.before", before == null ? "" : before);
	}

	private static void move(Path serverDir, Path from, Path to, Properties record) throws IOException {
		Files.createDirectories(to.getParent());
		Files.move(from, to);
		record.setProperty(relative(serverDir, from), relative(serverDir, to));
		Log.info("moved %s to %s", relative(serverDir, from), relative(serverDir, to));
	}

	private static boolean hasRegionFiles(Path dimension) throws IOException {
		Path region = dimension.resolve("region");

		if (!Files.isDirectory(region)) {
			return false;
		}

		try (DirectoryStream<Path> files = Files.newDirectoryStream(region, "*.mca")) {
			return files.iterator().hasNext();
		}
	}

	/**
	 * vanilla と同じく、UTF-8 で読めなければ ISO-8859-1 で読み直す。無ければ world。
	 * (読んだ位置: 1.21.11 と 26.2 の net/minecraft/server/dedicated/Settings#loadFromFile と
	 * DedicatedServerProperties の levelName)
	 */
	private static String levelName(Path serverDir) throws IOException {
		Path file = serverDir.resolve("server.properties");
		Properties properties = new Properties();

		if (Files.isRegularFile(file)) {
			try (var in = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
				properties.load(in);
			} catch (CharacterCodingException e) {
				try (var in = Files.newBufferedReader(file, StandardCharsets.ISO_8859_1)) {
					properties.load(in);
				}
			}
		}

		return properties.getProperty("level-name", "world");
	}

	private static String relative(Path serverDir, Path file) {
		return serverDir.relativize(file).toString().replace('\\', '/');
	}

	/** Paper が {@code <level-name><suffix>/<folder>} に置く世界。 */
	private record PaperDimension(String suffix, String folder) {
	}
}
