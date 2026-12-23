package com.mopo.essentials.config;

import com.mopo.essentials.MopoEssentials;
import com.mopo.fabriclib.storage.JsonStorage;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.stream.Stream;

/**
 * One-time automatic migration helper from legacy {@code mopoitemeditmod} config/data files
 * to {@code mopoessentials}. Never overwrites existing target files.
 */
public final class LegacyDataMigrator {
	private static final String LEGACY_ID = "mopoitemeditmod";

	private LegacyDataMigrator() {
	}

	/**
	 * Migrates the server config file if the new file does not exist yet.
	 */
	public static void migrateServerConfig() {
		copyFileIfMissing(
				JsonStorage.configFile(LEGACY_ID + "-server.json"),
				JsonStorage.configFile(MopoEssentials.MOD_ID + "-server.json")
		);
	}

	/**
	 * Migrates the client config file and data directory (vault, presets, themes, armor sets).
	 */
	public static void migrateClientData() {
		copyFileIfMissing(
				JsonStorage.configFile(LEGACY_ID + "-client.json"),
				JsonStorage.configFile(MopoEssentials.MOD_ID + "-client.json")
		);
		Path legacyDir = JsonStorage.modDataDir(LEGACY_ID);
		Path newDir = JsonStorage.modDataDir(MopoEssentials.MOD_ID);
		if (!Files.isDirectory(legacyDir)) {
			return;
		}
		if (Files.isDirectory(newDir)) {
			try (Stream<Path> entries = Files.list(newDir)) {
				if (entries.findAny().isPresent()) {
					return;
				}
			} catch (IOException ignored) {
				return;
			}
		}
		try (Stream<Path> walk = Files.walk(legacyDir)) {
			walk.forEach(src -> {
				Path rel = legacyDir.relativize(src);
				Path dst = newDir.resolve(rel);
				try {
					if (Files.isDirectory(src)) {
						Files.createDirectories(dst);
					} else if (!Files.exists(dst)) {
						Files.createDirectories(dst.getParent());
						Files.copy(src, dst, StandardCopyOption.COPY_ATTRIBUTES);
					}
				} catch (IOException e) {
					MopoEssentials.LOGGER.warn("Failed to migrate legacy file {} -> {}", src, dst, e);
				}
			});
			MopoEssentials.LOGGER.info("Migrated legacy {} data directory to {}", LEGACY_ID, MopoEssentials.MOD_ID);
		} catch (IOException e) {
			MopoEssentials.LOGGER.warn("Failed to scan legacy data directory {}", legacyDir, e);
		}
	}

	private static void copyFileIfMissing(Path source, Path target) {
		if (!Files.isRegularFile(source) || Files.exists(target)) {
			return;
		}
		try {
			if (target.getParent() != null) {
				Files.createDirectories(target.getParent());
			}
			Files.copy(source, target, StandardCopyOption.COPY_ATTRIBUTES);
			MopoEssentials.LOGGER.info("Migrated legacy config {} -> {}", source.getFileName(), target.getFileName());
		} catch (IOException e) {
			MopoEssentials.LOGGER.warn("Failed to migrate legacy config {} -> {}", source, target, e);
		}
	}
}
