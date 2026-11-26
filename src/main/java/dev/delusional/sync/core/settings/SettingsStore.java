package dev.delusional.sync.core.settings;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.delusional.sync.core.json.Json;

/** Reads/writes {@link ModSettings} as JSON via reflection over its public fields. */
public final class SettingsStore {
	private SettingsStore() {
	}

	public static ModSettings load(Path file) {
		ModSettings settings = new ModSettings();
		try {
			if (Files.exists(file)) {
				Object json = Json.parseOrNull(Files.readString(file, StandardCharsets.UTF_8));
				Map<String, Object> map = Json.obj(json);
				if (map != null) {
					settings.version = 1;
					apply(map, settings);
				}
			}
		} catch (IOException | RuntimeException ignored) {
			// fall back to defaults
		}
		settings.migrate();
		settings.sanitize();
		return settings;
	}

	public static void save(Path file, ModSettings settings) throws IOException {
		Map<String, Object> map = new LinkedHashMap<>();
		for (Field field : fields()) {
			try {
				Object value = field.get(settings);
				map.put(field.getName(), value instanceof Enum<?> e ? e.name() : value);
			} catch (IllegalAccessException ignored) {
				// public fields only
			}
		}
		Files.createDirectories(file.toAbsolutePath().getParent());
		Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
		Files.writeString(tmp, Json.writePretty(map), StandardCharsets.UTF_8);
		try {
			Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		} catch (IOException e) {
			Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
		}
	}

	static void copyFields(ModSettings from, ModSettings to) {
		for (Field field : fields()) {
			try {
				field.set(to, field.get(from));
			} catch (IllegalAccessException ignored) {
				// public fields only
			}
		}
	}

	private static List<Field> fields() {
		List<Field> out = new ArrayList<>();
		for (Field field : ModSettings.class.getFields()) {
			int mod = field.getModifiers();
			if (!Modifier.isStatic(mod) && !Modifier.isFinal(mod)) {
				out.add(field);
			}
		}
		return out;
	}

	@SuppressWarnings({"unchecked", "rawtypes"})
	private static void apply(Map<String, Object> map, ModSettings settings) {
		for (Field field : fields()) {
			Object raw = map.get(field.getName());
			if (raw == null) {
				continue;
			}
			Class<?> type = field.getType();
			try {
				if (type == int.class) {
					field.setInt(settings, (int) Math.round(Json.asDouble(raw, field.getInt(settings))));
				} else if (type == long.class) {
					field.setLong(settings, Math.round(Json.asDouble(raw, field.getLong(settings))));
				} else if (type == float.class) {
					field.setFloat(settings, (float) Json.asDouble(raw, field.getFloat(settings)));
				} else if (type == double.class) {
					field.setDouble(settings, Json.asDouble(raw, field.getDouble(settings)));
				} else if (type == boolean.class) {
					if (raw instanceof Boolean b) {
						field.setBoolean(settings, b);
					}
				} else if (type == String.class) {
					field.set(settings, raw.toString());
				} else if (type.isEnum()) {
					for (Object constant : type.getEnumConstants()) {
						if (((Enum) constant).name().equalsIgnoreCase(raw.toString())) {
							field.set(settings, constant);
						}
					}
				} else if (List.class.isAssignableFrom(type) && field.getGenericType() instanceof ParameterizedType) {
					List<String> list = new ArrayList<>();
					for (Object item : Json.arr(raw)) {
						if (item != null) {
							list.add(item.toString());
						}
					}
					field.set(settings, list);
				}
			} catch (IllegalAccessException | IllegalArgumentException ignored) {
				// keep default
			}
		}
	}
}
