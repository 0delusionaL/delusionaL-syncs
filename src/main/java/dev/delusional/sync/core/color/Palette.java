package dev.delusional.sync.core.color;

/** A named colour scheme for the lyrics. */
public record Palette(String id, String name, int sung, int unsung, int inactive, int glow) {
}
