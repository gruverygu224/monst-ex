package com.mobcatcher;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;

import net.fabricmc.loader.api.FabricLoader;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * config/mobcatcher.json
 * <pre>
 * { "allowed_mobs": ["minecraft:cow", "minecraft:pig", ...] }
 * </pre>
 * Only the mobs listed in "allowed_mobs" can be captured,
 * plus villagers, pillagers, vindicators, evokers and endermites, which can always be captured.
 */
public final class MobCatcherConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final String KEY = "allowed_mobs";

	/** These can never be captured, even if listed in the config. */
	private static final Set<String> ALWAYS_BLOCKED = Set.of(
			"minecraft:player",
			"minecraft:ender_dragon",
			"minecraft:wither");

	/** These can always be captured, even if they are not listed in the config. */
	private static final Set<String> ALWAYS_ALLOWED = Set.of(
			"minecraft:villager",
			"minecraft:pillager",
			"minecraft:vindicator",
			"minecraft:evoker",
			"minecraft:endermite");

	private static final List<String> DEFAULTS = List.of(
			"minecraft:cow",
			"minecraft:pig",
			"minecraft:sheep",
			"minecraft:chicken",
			"minecraft:horse",
			"minecraft:donkey",
			"minecraft:mule",
			"minecraft:llama",
			"minecraft:cat",
			"minecraft:wolf",
			"minecraft:rabbit",
			"minecraft:fox",
			"minecraft:parrot",
			"minecraft:goat",
			"minecraft:camel");

	private static volatile Set<Identifier> allowed = Set.of();

	private MobCatcherConfig() {
	}

	private static Path path() {
		return FabricLoader.getInstance().getConfigDir().resolve("mobcatcher.json");
	}

	public static void load() {
		Path path = path();
		List<String> ids = new ArrayList<>(DEFAULTS);

		try {
			if (Files.exists(path)) {
				try (Reader reader = Files.newBufferedReader(path)) {
					JsonObject root = GSON.fromJson(reader, JsonObject.class);

					if (root != null && root.has(KEY) && root.get(KEY).isJsonArray()) {
						ids.clear();

						for (JsonElement element : root.getAsJsonArray(KEY)) {
							if (element.isJsonPrimitive()) {
								ids.add(element.getAsString());
							}
						}
					}
				}
			} else {
				writeDefault(path);
			}
		} catch (IOException | JsonParseException | IllegalStateException e) {
			MobCatcherMod.LOGGER.error("Failed to read {}, using the default list", path, e);
			ids = new ArrayList<>(DEFAULTS);
		}

		Set<Identifier> result = new LinkedHashSet<>();

		for (String raw : ids) {
			Identifier id;

			try {
				id = Identifier.parse(raw.trim());
			} catch (RuntimeException e) {
				MobCatcherMod.LOGGER.warn("Invalid entity id in mobcatcher.json: {}", raw);
				continue;
			}

			if (ALWAYS_BLOCKED.contains(id.toString())) {
				MobCatcherMod.LOGGER.warn("{} can never be captured, ignoring it", id);
			} else if (!BuiltInRegistries.ENTITY_TYPE.containsKey(id)) {
				MobCatcherMod.LOGGER.warn("Unknown entity id in mobcatcher.json: {}", id);
			} else {
				result.add(id);
			}
		}

		for (String raw : ALWAYS_ALLOWED) {
			Identifier id = Identifier.parse(raw);

			if (BuiltInRegistries.ENTITY_TYPE.containsKey(id)) {
				result.add(id);
			}
		}

		allowed = Set.copyOf(result);
		MobCatcherMod.LOGGER.info("Mob Catcher: {} mob type(s) can be captured", allowed.size());
	}

	private static void writeDefault(Path path) throws IOException {
		JsonArray array = new JsonArray();
		DEFAULTS.forEach(array::add);

		JsonObject root = new JsonObject();
		root.add(KEY, array);

		Files.createDirectories(path.getParent());

		try (Writer writer = Files.newBufferedWriter(path)) {
			GSON.toJson(root, writer);
		}
	}

	public static boolean isAllowed(EntityType<?> type) {
		Identifier id = BuiltInRegistries.ENTITY_TYPE.getKey(type);
		return ALWAYS_ALLOWED.contains(id.toString()) || allowed.contains(id);
	}
}
