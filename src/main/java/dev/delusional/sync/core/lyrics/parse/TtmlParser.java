package dev.delusional.sync.core.lyrics.parse;

import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

import dev.delusional.sync.core.lyrics.LyricLine;
import dev.delusional.sync.core.lyrics.Lyrics;
import dev.delusional.sync.core.lyrics.Syllable;
import dev.delusional.sync.core.lyrics.SyncType;

/**
 * Parser for Apple-Music-style TTML (AMLL TTML DB, Apple Music, Spicy Lyrics exports).
 * Word boundaries come from whitespace between {@code <span>} elements, background vocals from
 * {@code ttm:role="x-bg"}; translations and romanizations are skipped.
 */
public final class TtmlParser {
	private static final long MAX_OPEN_LINE_MS = 8000;

	private TtmlParser() {
	}

	public static Lyrics parse(String xml) {
		try {
			return parseUnsafe(xml);
		} catch (Exception | StackOverflowError e) {
			return Lyrics.of(SyncType.STATIC, List.of());
		}
	}

	private static Lyrics parseUnsafe(String xml) throws Exception {
		DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
		factory.setNamespaceAware(true);
		factory.setExpandEntityReferences(false);
		factory.setXIncludeAware(false);
		factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
		factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
		factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
		factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
		factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
		DocumentBuilder builder = factory.newDocumentBuilder();
		builder.setErrorHandler(null);
		Document doc = builder.parse(new InputSource(new StringReader(xml)));

		List<Element> paragraphs = new ArrayList<>();
		collectParagraphs(doc.getDocumentElement(), paragraphs);

		boolean anyWord = false;
		boolean anyTimed = false;
		List<LyricLine> lines = new ArrayList<>();
		for (Element p : paragraphs) {
			long begin = TimeParse.parseClock(p.getAttribute("begin"));
			long end = TimeParse.parseClock(p.getAttribute("end"));
			boolean opposite = isOppositeAgent(agentOf(p));

			List<Syllable> lead = new ArrayList<>();
			List<Syllable> background = new ArrayList<>();
			readSpans(p, lead, background);

			if (!lead.isEmpty() || !background.isEmpty()) {
				anyWord = true;
				anyTimed = true;
				// The line spans all of its words even if the <p> times say otherwise, so no word is sung
				// before its line is shown.
				long first = firstStart(lead, background);
				begin = begin < 0 ? first : Math.min(begin, first);
				end = Math.max(end, lastEnd(lead, background));
				lines.add(new LyricLine(begin, end, lead, background, opposite));
			} else {
				String text = collapse(textWithoutRoles(p));
				if (text.isEmpty()) {
					continue;
				}
				if (begin >= 0) {
					anyTimed = true;
				}
				long start = Math.max(begin, 0);
				lines.add(new LyricLine(start, end, List.of(new Syllable(text, start, Math.max(end, start), false)), List.of(), opposite));
			}
		}

		SyncType type = anyWord ? SyncType.WORD : anyTimed ? SyncType.LINE : SyncType.STATIC;
		List<LyricLine> normalized = type == SyncType.STATIC ? lines : Lyrics.normalize(lines, MAX_OPEN_LINE_MS);
		return Lyrics.of(type, normalized);
	}

	private static void collectParagraphs(Element element, List<Element> out) {
		NodeList children = element.getChildNodes();
		for (int i = 0; i < children.getLength(); i++) {
			if (children.item(i) instanceof Element child) {
				String name = localName(child);
				if (name.equals("head") || name.equals("metadata") || name.equals("styling")) {
					continue;
				}
				if (name.equals("p")) {
					out.add(child);
				} else {
					collectParagraphs(child, out);
				}
			}
		}
	}

	/** Walks the direct children of a {@code <p>} and turns timed spans into syllables. */
	private static void readSpans(Element p, List<Syllable> lead, List<Syllable> background) {
		NodeList children = p.getChildNodes();
		List<Node> nodes = new ArrayList<>();
		for (int i = 0; i < children.getLength(); i++) {
			nodes.add(children.item(i));
		}
		for (int i = 0; i < nodes.size(); i++) {
			if (!(nodes.get(i) instanceof Element span) || !localName(span).equals("span")) {
				continue;
			}
			String role = roleOf(span);
			if (role.equals("x-bg")) {
				List<Syllable> bg = new ArrayList<>();
				readSpans(span, bg, new ArrayList<>());
				background.addAll(stripParentheses(bg));
				continue;
			}
			if (!role.isEmpty()) {
				continue; // x-translation, x-roman, ...
			}
			long start = TimeParse.parseClock(span.getAttribute("begin"));
			long end = TimeParse.parseClock(span.getAttribute("end"));
			String raw = span.getTextContent();
			if (start < 0 || raw == null) {
				continue;
			}
			String text = raw.strip();
			if (text.isEmpty()) {
				continue;
			}
			boolean joinsNext = false;
			Node next = i + 1 < nodes.size() ? nodes.get(i + 1) : null;
			if (next instanceof Element nextSpan && localName(nextSpan).equals("span") && roleOf(nextSpan).isEmpty()) {
				String nextText = nextSpan.getTextContent();
				boolean endsWithSpace = !raw.isEmpty() && Character.isWhitespace(raw.charAt(raw.length() - 1));
				boolean nextStartsWithSpace = nextText != null && !nextText.isEmpty() && Character.isWhitespace(nextText.charAt(0));
				joinsNext = !endsWithSpace && !nextStartsWithSpace && !text.endsWith(",");
			}
			lead.add(new Syllable(text, start, end < 0 ? start : end, joinsNext));
		}
	}

	private static List<Syllable> stripParentheses(List<Syllable> group) {
		if (group.isEmpty()) {
			return group;
		}
		List<Syllable> out = new ArrayList<>(group.size());
		for (int i = 0; i < group.size(); i++) {
			Syllable s = group.get(i);
			String text = s.text();
			if (i == 0 && text.startsWith("(")) {
				text = text.substring(1);
			}
			if (i == group.size() - 1 && text.endsWith(")")) {
				text = text.substring(0, text.length() - 1);
			}
			if (!text.isBlank()) {
				out.add(new Syllable(text, s.startMs(), s.endMs(), s.joinsNext()));
			}
		}
		return out;
	}

	private static String textWithoutRoles(Element element) {
		StringBuilder sb = new StringBuilder();
		NodeList children = element.getChildNodes();
		for (int i = 0; i < children.getLength(); i++) {
			Node node = children.item(i);
			if (node instanceof Element child) {
				if (!roleOf(child).isEmpty()) {
					continue;
				}
				if (localName(child).equals("br")) {
					sb.append(' ');
					continue;
				}
				sb.append(textWithoutRoles(child));
			} else if (node.getNodeType() == Node.TEXT_NODE || node.getNodeType() == Node.CDATA_SECTION_NODE) {
				sb.append(node.getNodeValue());
			}
		}
		return sb.toString();
	}

	private static String collapse(String s) {
		return s.replaceAll("\\s+", " ").strip();
	}

	private static String roleOf(Element element) {
		String role = element.getAttributeNS("http://www.w3.org/ns/ttml#metadata", "role");
		if (role == null || role.isEmpty()) {
			role = element.getAttribute("ttm:role");
		}
		return role == null ? "" : role.trim();
	}

	private static String agentOf(Element element) {
		String agent = element.getAttributeNS("http://www.w3.org/ns/ttml#metadata", "agent");
		if (agent == null || agent.isEmpty()) {
			agent = element.getAttribute("ttm:agent");
		}
		return agent == null ? "" : agent.trim();
	}

	/** Apple/AMLL convention: v1 = main singer, v2 / v2000 = the other side of a duet. */
	private static boolean isOppositeAgent(String agent) {
		return agent.equals("v2") || agent.equals("v2000");
	}

	private static String localName(Element element) {
		String name = element.getLocalName();
		if (name == null) {
			name = element.getNodeName();
			int colon = name.indexOf(':');
			if (colon >= 0) {
				name = name.substring(colon + 1);
			}
		}
		return name;
	}

	private static long firstStart(List<Syllable> a, List<Syllable> b) {
		long min = Long.MAX_VALUE;
		for (Syllable s : a) {
			min = Math.min(min, s.startMs());
		}
		for (Syllable s : b) {
			min = Math.min(min, s.startMs());
		}
		return min == Long.MAX_VALUE ? 0 : min;
	}

	private static long lastEnd(List<Syllable> a, List<Syllable> b) {
		long max = 0;
		for (Syllable s : a) {
			max = Math.max(max, s.endMs());
		}
		for (Syllable s : b) {
			max = Math.max(max, s.endMs());
		}
		return max;
	}
}
