package im.opl.mcme.marker.iris;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * GLSL with its preprocessor already run: the #defines filled in where they
 * are used, the #if/#ifdef/#ifndef branches not taken left out, and no
 * directive left.
 *
 * MCME's code goes into a shader pack's terrain shaders after Iris has
 * preprocessed and transformed them. Iris 1.12 then runs them through its
 * GLSL parser once more, which drops every directive in them: a #define's
 * name would be left undefined, and both sides of an #ifdef kept. So MCME's
 * code is handed over with none.
 *
 * Enough of the preprocessor for the resource packs' includes: object-like
 * and function-like #defines, #undef, #if/#elif with defined(), integers,
 * ! && || and comparisons, #ifdef, #ifndef, #else, #endif and #error.
 * Comments are dropped first.
 */
final class GlslDefines {
	private GlslDefines() {}

	private record Macro(List<String> parameters, String body) {}

	private static final Pattern DIRECTIVE = Pattern.compile("^\\s*#\\s*(\\w+)\\s*(.*)$");
	private static final Pattern DEFINE = Pattern.compile("^(\\w+)(\\(([^)]*)\\))?\\s*(.*)$");
	private static final Pattern IDENTIFIER = Pattern.compile("\\b[A-Za-z_]\\w*\\b");

	/** source run through the preprocessor; IllegalStateException for an #error it reaches or a directive it can't take. */
	static String resolve(String source) {
		Map<String, Macro> macros = new HashMap<>();
		StringBuilder out = new StringBuilder();
		// each open #if: whether its enclosing one is taken, whether a branch of it was, whether this one is
		Deque<boolean[]> conditions = new ArrayDeque<>();
		for (String line : joinContinued(stripComments(source.replace("\r\n", "\n").replace('\r', '\n'))).split("\n", -1)) {
			Matcher directive = DIRECTIVE.matcher(line);
			boolean active = conditions.isEmpty() || conditions.peek()[2];
			if (!directive.matches()) {
				if (active) out.append(expand(line, macros, new HashSet<>())).append('\n');
				else out.append('\n');
				continue;
			}
			String name = directive.group(1);
			String rest = directive.group(2).strip();
			switch (name) {
				case "if", "ifdef", "ifndef" -> {
					boolean taken = active && switch (name) {
						case "ifdef" -> macros.containsKey(rest);
						case "ifndef" -> !macros.containsKey(rest);
						default -> evaluate(rest, macros) != 0;
					};
					conditions.push(new boolean[]{active, taken, taken});
				}
				case "elif" -> {
					boolean[] c = top(conditions, line);
					boolean taken = c[0] && !c[1] && evaluate(rest, macros) != 0;
					c[1] |= taken;
					c[2] = taken;
				}
				case "else" -> {
					boolean[] c = top(conditions, line);
					c[2] = c[0] && !c[1];
					c[1] = true;
				}
				case "endif" -> {
					top(conditions, line);
					conditions.pop();
				}
				case "define" -> {
					if (active) {
						Matcher d = DEFINE.matcher(rest);
						if (!d.matches()) throw new IllegalStateException("can't read " + line.strip());
						List<String> parameters = null;
						if (d.group(2) != null) {
							parameters = new ArrayList<>();
							for (String p : d.group(3).split(",")) if (!p.isBlank()) parameters.add(p.strip());
						}
						macros.put(d.group(1), new Macro(parameters, d.group(4).strip()));
					}
				}
				case "undef" -> {
					if (active) macros.remove(rest);
				}
				case "error" -> {
					if (active) throw new IllegalStateException("#error " + rest);
				}
				default -> throw new IllegalStateException("a directive MCME doesn't take: " + line.strip());
			}
			out.append('\n');
		}
		if (!conditions.isEmpty()) throw new IllegalStateException("an #if without its #endif");
		return out.toString();
	}

	private static boolean[] top(Deque<boolean[]> conditions, String line) {
		if (conditions.isEmpty()) throw new IllegalStateException(line.strip() + " without its #if");
		return conditions.peek();
	}

	// comments as blank space, keeping the lines where they were
	static String stripComments(String text) {
		StringBuilder out = new StringBuilder(text.length());
		int i = 0;
		while (i < text.length()) {
			if (text.startsWith("//", i)) {
				while (i < text.length() && text.charAt(i) != '\n') i++;
			} else if (text.startsWith("/*", i)) {
				int end = text.indexOf("*/", i + 2);
				end = end < 0 ? text.length() : end + 2;
				for (int j = i; j < end; j++) if (text.charAt(j) == '\n') out.append('\n');
				out.append(' ');
				i = end;
			} else {
				out.append(text.charAt(i++));
			}
		}
		return out.toString();
	}

	// a line ending in \ joined to the next
	private static String joinContinued(String text) {
		return text.replaceAll("\\\\\\r?\\n", " ");
	}

	// line with every macro in it filled in, over and over, but never one inside itself
	static String expand(String line, Map<String, Macro> macros, Set<String> expanding) {
		StringBuilder out = new StringBuilder();
		Matcher m = IDENTIFIER.matcher(line);
		int at = 0;
		while (m.find(at)) {
			out.append(line, at, m.start());
			String name = m.group();
			Macro macro = macros.get(name);
			at = m.end();
			if (macro == null || expanding.contains(name)) {
				out.append(name);
				continue;
			}
			String body = macro.body();
			if (macro.parameters() != null) {
				int open = at;
				while (open < line.length() && Character.isWhitespace(line.charAt(open))) open++;
				if (open >= line.length() || line.charAt(open) != '(') {
					out.append(name);    // the name alone, not a call
					continue;
				}
				List<String> arguments = new ArrayList<>();
				int close = arguments(line, open, arguments);
				if (arguments.size() == 1 && arguments.get(0).isBlank() && macro.parameters().isEmpty()) arguments.clear();
				if (arguments.size() != macro.parameters().size()) throw new IllegalStateException(name + " called with " + arguments.size() + " arguments");
				Map<String, Macro> parameters = new HashMap<>();
				for (int k = 0; k < arguments.size(); k++) {
					parameters.put(macro.parameters().get(k), new Macro(null, expand(arguments.get(k).strip(), macros, expanding)));
				}
				body = expand(body, parameters, new HashSet<>());
				at = close + 1;
			}
			expanding.add(name);
			out.append(expand(body, macros, expanding));
			expanding.remove(name);
		}
		out.append(line, at, line.length());
		return out.toString();
	}

	// the arguments of the call whose ( is at open, into arguments; where its ) is
	private static int arguments(String line, int open, List<String> arguments) {
		int depth = 0;
		int start = open + 1;
		for (int i = open; i < line.length(); i++) {
			char c = line.charAt(i);
			if (c == '(') depth++;
			else if (c == ')' && --depth == 0) {
				arguments.add(line.substring(start, i));
				return i;
			} else if (c == ',' && depth == 1) {
				arguments.add(line.substring(start, i));
				start = i + 1;
			}
		}
		throw new IllegalStateException("a macro call without its )");
	}

	// an #if's expression: defined(), integers, ! && || == != < > <= >=, + - * / and brackets
	static long evaluate(String expression, Map<String, Macro> macros) {
		// defined NAME and defined(NAME) first, before the names are filled in
		Matcher defined = Pattern.compile("\\bdefined\\s*(?:\\(\\s*(\\w+)\\s*\\)|(\\w+))").matcher(expression);
		StringBuilder replaced = new StringBuilder();
		while (defined.find()) {
			String name = defined.group(1) != null ? defined.group(1) : defined.group(2);
			defined.appendReplacement(replaced, macros.containsKey(name) ? "1" : "0");
		}
		defined.appendTail(replaced);
		String expanded = expand(replaced.toString(), macros, new HashSet<>());
		// what's left of a name is a macro that isn't defined: 0
		expanded = IDENTIFIER.matcher(expanded).replaceAll("0");
		return new Expression(expanded).parse();
	}

	private static final class Expression {
		private final String text;
		private int at;

		Expression(String text) {
			this.text = text;
		}

		long parse() {
			long value = or();
			skip();
			if (at != text.length()) throw new IllegalStateException("can't read #if " + text);
			return value;
		}

		private void skip() {
			while (at < text.length() && Character.isWhitespace(text.charAt(at))) at++;
		}

		private boolean eat(String token) {
			skip();
			if (text.startsWith(token, at)) {
				at += token.length();
				return true;
			}
			return false;
		}

		private long or() {
			long value = and();
			while (eat("||")) value = (and() != 0 | value != 0) ? 1 : 0;
			return value;
		}

		private long and() {
			long value = equality();
			while (eat("&&")) value = (equality() != 0 & value != 0) ? 1 : 0;
			return value;
		}

		private long equality() {
			long value = relation();
			while (true) {
				if (eat("==")) value = value == relation() ? 1 : 0;
				else if (eat("!=")) value = value != relation() ? 1 : 0;
				else return value;
			}
		}

		private long relation() {
			long value = sum();
			while (true) {
				if (eat("<=")) value = value <= sum() ? 1 : 0;
				else if (eat(">=")) value = value >= sum() ? 1 : 0;
				else if (eat("<")) value = value < sum() ? 1 : 0;
				else if (eat(">")) value = value > sum() ? 1 : 0;
				else return value;
			}
		}

		private long sum() {
			long value = product();
			while (true) {
				if (eat("+")) value += product();
				else if (eat("-")) value -= product();
				else return value;
			}
		}

		private long product() {
			long value = unary();
			while (true) {
				if (eat("*")) value *= unary();
				else if (eat("/")) {
					long divisor = unary();
					value = divisor == 0 ? 0 : value / divisor;
				} else return value;
			}
		}

		private long unary() {
			if (eat("!")) return unary() == 0 ? 1 : 0;
			if (eat("-")) return -unary();
			if (eat("+")) return unary();
			if (eat("(")) {
				long value = or();
				if (!eat(")")) throw new IllegalStateException("can't read #if " + text);
				return value;
			}
			skip();
			int start = at;
			while (at < text.length() && (Character.isLetterOrDigit(text.charAt(at)) || text.charAt(at) == '.')) at++;
			String number = text.substring(start, at).replaceAll("[uUlL]+$", "");
			if (number.isEmpty()) throw new IllegalStateException("can't read #if " + text);
			try {
				if (number.startsWith("0x") || number.startsWith("0X")) return Long.parseLong(number.substring(2), 16);
				if (number.contains(".")) return (long) Double.parseDouble(number);
				return Long.parseLong(number);
			} catch (NumberFormatException e) {
				throw new IllegalStateException("can't read #if " + text);
			}
		}
	}
}
