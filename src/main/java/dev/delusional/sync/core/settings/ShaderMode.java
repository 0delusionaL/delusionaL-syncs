package dev.delusional.sync.core.settings;

/** How the mod's own light effects behave when an Iris shader pack is active. */
public enum ShaderMode {
	/** Own effects at full strength without shaders, softened when a shader pack lights the text itself. */
	AUTO("Авто"),
	/** Always apply the mod's glow, sun glint and sky tint. */
	OWN("Мои эффекты всегда"),
	/** With a shader pack active, leave lighting entirely to the shader. */
	SHADER("Только шейдер");

	private final String label;

	ShaderMode(String label) {
		this.label = label;
	}

	public String label() {
		return label;
	}

	public ShaderMode next() {
		ShaderMode[] all = values();
		return all[(ordinal() + 1) % all.length];
	}
}
