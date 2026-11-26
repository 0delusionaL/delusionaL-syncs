package dev.delusional.sync.core.lyrics;

import java.util.List;

/** Credits that have to be shown together with the lyrics. */
public record Attribution(String uploader, String uploaderUrl, String maker, String makerUrl, List<String> songwriters) {
	public static final Attribution NONE = new Attribution(null, null, null, null, List.of());

	public Attribution {
		songwriters = songwriters == null ? List.of() : List.copyOf(songwriters);
	}

	public boolean hasPeople() {
		return (uploader != null && !uploader.isBlank()) || (maker != null && !maker.isBlank());
	}
}
