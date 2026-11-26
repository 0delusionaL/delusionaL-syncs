package dev.delusional.sync.core.place;

/** What the placement code needs to know about the world: whether a block cell is in the way. */
@FunctionalInterface
public interface BlockView {
	/** {@code true} if the block at these coordinates has a collision shape (text must not overlap it). */
	boolean blocks(int x, int y, int z);
}
