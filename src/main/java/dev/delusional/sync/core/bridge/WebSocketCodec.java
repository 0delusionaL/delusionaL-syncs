package dev.delusional.sync.core.bridge;

import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;

/** Minimal RFC 6455 framing for a local server: masked client frames in, unmasked server frames out. */
final class WebSocketCodec {
	static final int OP_CONTINUATION = 0x0;
	static final int OP_TEXT = 0x1;
	static final int OP_BINARY = 0x2;
	static final int OP_CLOSE = 0x8;
	static final int OP_PING = 0x9;
	static final int OP_PONG = 0xA;
	static final int MAX_MESSAGE = 4 * 1024 * 1024;
	private static final String GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11";

	private WebSocketCodec() {
	}

	record Frame(boolean fin, int opcode, byte[] payload) {
	}

	static String acceptKey(String clientKey) {
		try {
			MessageDigest sha1 = MessageDigest.getInstance("SHA-1");
			byte[] digest = sha1.digest((clientKey.trim() + GUID).getBytes(StandardCharsets.US_ASCII));
			return Base64.getEncoder().encodeToString(digest);
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

	static Frame readFrame(InputStream in) throws IOException {
		int b0 = in.read();
		if (b0 < 0) {
			throw new EOFException();
		}
		int b1 = readByte(in);
		boolean fin = (b0 & 0x80) != 0;
		int opcode = b0 & 0x0F;
		boolean masked = (b1 & 0x80) != 0;
		long length = b1 & 0x7F;
		if (length == 126) {
			length = ((long) readByte(in) << 8) | readByte(in);
		} else if (length == 127) {
			length = 0;
			for (int i = 0; i < 8; i++) {
				length = (length << 8) | readByte(in);
			}
		}
		if (length < 0 || length > MAX_MESSAGE) {
			throw new IOException("frame too large");
		}
		byte[] mask = new byte[4];
		if (masked) {
			readFully(in, mask);
		}
		byte[] payload = new byte[(int) length];
		readFully(in, payload);
		if (masked) {
			for (int i = 0; i < payload.length; i++) {
				payload[i] ^= mask[i & 3];
			}
		}
		return new Frame(fin, opcode, payload);
	}

	static void writeFrame(OutputStream out, int opcode, byte[] payload) throws IOException {
		ByteArrayOutputStream frame = new ByteArrayOutputStream(payload.length + 10);
		frame.write(0x80 | opcode);
		if (payload.length < 126) {
			frame.write(payload.length);
		} else if (payload.length <= 0xFFFF) {
			frame.write(126);
			frame.write(payload.length >>> 8);
			frame.write(payload.length & 0xFF);
		} else {
			frame.write(127);
			long len = payload.length;
			for (int i = 7; i >= 0; i--) {
				frame.write((int) (len >>> (8 * i)) & 0xFF);
			}
		}
		frame.write(payload);
		out.write(frame.toByteArray());
		out.flush();
	}

	private static int readByte(InputStream in) throws IOException {
		int b = in.read();
		if (b < 0) {
			throw new EOFException();
		}
		return b;
	}

	private static void readFully(InputStream in, byte[] buffer) throws IOException {
		int off = 0;
		while (off < buffer.length) {
			int n = in.read(buffer, off, buffer.length - off);
			if (n < 0) {
				throw new EOFException();
			}
			off += n;
		}
	}
}
