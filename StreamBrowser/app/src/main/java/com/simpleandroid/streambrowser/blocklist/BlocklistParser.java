package com.simpleandroid.streambrowser.blocklist;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.simpleandroid.streambrowser.utils.UrlUtils;

/**
 * Reads the host names out of a block list. Three formats are understood, also mixed in one file:
 * <ul>
 *   <li>hosts files: {@code 0.0.0.0 ads.example.com} (also 127.0.0.1, ::, ::1)</li>
 *   <li>AdBlock / uBlock / AdGuard rules that block a whole domain: {@code ||ads.example.com^}
 *   (optionally with {@code $third-party}, {@code $important} or {@code $all})</li>
 *   <li>plain domain lists: one host name per line</li>
 * </ul>
 * Everything else is skipped: comments, exception rules ({@code @@}), rules for a path, a wildcard or a
 * certain type of request, and rules that hide parts of a page. Only host names are kept, so a list can block
 * a server but never "half" of a page.
 * <p>
 * Plain Java (no Android classes) so it can be unit tested on the JVM.
 */
public class BlocklistParser {

    /** Longer lines are skipped (a broken file must not fill the memory). */
    private static final int MAX_LINE_LENGTH = 2048;

    private static final int MAX_TITLE_LENGTH = 60;

    /** The title ("! Title: ...", "# Title: ...") is only looked for in the first lines of a file. */
    private static final int TITLE_LINES = 100;

    private static final Pattern GITHUB_PAGE = Pattern.compile("^https://github\\.com/([^/]+)/([^/]+)/blob/(.+)$");

    private static final Set<String> IGNORED_HOSTS = new HashSet<>(Arrays.asList(
            "localhost.localdomain"
    ));

    /** "co.uk", "com.au", ...: a list that blocks one of these would block thousands of websites. */
    private static final Set<String> GENERIC_SECOND_LEVEL_LABELS = new HashSet<>(Arrays.asList(
            "co", "com", "org", "net", "gov", "edu", "ac", "or", "ne", "go"
    ));

    private static final Set<String> SUPPORTED_RULE_OPTIONS = new HashSet<>(Arrays.asList(
            "third-party", "3p", "important", "all"
    ));

    /** Receives every host name found in a list. May throw to stop the reading. */
    public interface DomainSink {
        void accept(String domain) throws IOException;
    }

    public static class Result {

        /** The title the list gives itself, or null. */
        public String title;

        /** The file is a web page, not a list (a link to the page of a list instead of the file itself). */
        public boolean looksLikeHtml;

        public long lines;
    }

    /** Reads the whole list and passes every host name to {@code sink} (the same name can come more than once). */
    public static Result parse(Reader reader, DomainSink sink) throws IOException {
        BufferedReader buffered = reader instanceof BufferedReader ? (BufferedReader) reader : new BufferedReader(reader);
        StringBuilder buffer = new StringBuilder();
        Result result = new Result();
        int nonEmptyLines = 0;

        String line;
        while ((line = readLine(buffered, buffer)) != null) {
            result.lines++;
            if (result.lines == 1 && !line.isEmpty() && line.charAt(0) == '\uFEFF') line = line.substring(1); //byte order mark

            String text = line.trim();
            if (text.isEmpty()) continue;

            if (nonEmptyLines < 20) {
                nonEmptyLines++;
                String lower = text.toLowerCase(Locale.ROOT);
                if (lower.startsWith("<!doctype") || lower.startsWith("<html")) {
                    result.looksLikeHtml = true;
                    return result;
                }
            }

            if (result.title == null && result.lines <= TITLE_LINES) result.title = extractTitle(text);

            parseLine(text, sink);
        }
        return result;
    }

    /**
     * Reads one line, without the line break. Characters after {@link #MAX_LINE_LENGTH} are dropped and the whole
     * line is then returned empty. Returns null at the end of the input.
     */
    public static String readLine(BufferedReader reader, StringBuilder buffer) throws IOException {
        buffer.setLength(0);
        boolean any = false;
        boolean tooLong = false;
        int c;
        while ((c = reader.read()) != -1) {
            any = true;
            if (c == '\n') break;
            if (c == '\r') continue;
            if (buffer.length() < MAX_LINE_LENGTH) buffer.append((char) c);
            else tooLong = true;
        }
        if (!any) return null;
        return tooLong ? "" : buffer.toString();
    }

    /** "! Title: Name" or "# Title: Name" gives "Name". Null for every other line. */
    static String extractTitle(String text) {
        char first = text.charAt(0);
        if (first != '!' && first != '#') return null;

        int start = 0;
        while (start < text.length() && (text.charAt(start) == '!' || text.charAt(start) == '#' || Character.isWhitespace(text.charAt(start)))) {
            start++;
        }
        String rest = text.substring(start);
        if (!rest.regionMatches(true, 0, "title:", 0, 6)) return null;

        String title = rest.substring(6).trim();
        if (title.isEmpty()) return null;
        return title.length() > MAX_TITLE_LENGTH ? title.substring(0, MAX_TITLE_LENGTH).trim() : title;
    }

    /** @param text one trimmed, not empty line */
    static void parseLine(String text, DomainSink sink) throws IOException {
        char first = text.charAt(0);
        if (first == '!' || first == '#' || first == '[') return; //comment, or the header "[Adblock Plus 2.0]"
        if (text.startsWith("@@")) return; //exception rules are not supported: they would unblock, never block
        if (text.startsWith("||")) {
            parseAdblockRule(text, sink);
            return;
        }
        if (first == '|' || first == '/' || first == '*') return; //other rule syntax
        if (text.contains("##") || text.contains("#@#") || text.contains("#?#") || text.contains("#$#")) return; //hide parts of a page

        int comment = text.indexOf('#');
        if (comment >= 0) text = text.substring(0, comment).trim();
        if (text.isEmpty()) return;

        String[] tokens = text.split("\\s+");
        if (tokens.length == 1) { //plain domain list
            addHost(tokens[0], sink);
        } else if (isBlockingAddress(tokens[0])) { //hosts file: "0.0.0.0 a.example.com b.example.com"
            for (int i = 1; i < tokens.length; i++) addHost(tokens[i], sink);
        }
    }

    /** {@code ||example.com^} and {@code ||example.com^$third-party}. */
    private static void parseAdblockRule(String text, DomainSink sink) throws IOException {
        String rest = text.substring(2);

        int dollar = rest.indexOf('$');
        if (dollar >= 0) {
            String options = rest.substring(dollar + 1);
            rest = rest.substring(0, dollar);
            for (String option : options.split(",")) {
                if (!SUPPORTED_RULE_OPTIONS.contains(option.trim().toLowerCase(Locale.ROOT))) return;
            }
        }

        if (!rest.endsWith("^")) return; //without the separator the rule would also match longer host names
        addHost(rest.substring(0, rest.length() - 1), sink);
    }

    private static void addHost(String token, DomainSink sink) throws IOException {
        String host = normalizeHost(token);
        if (host != null) sink.accept(host);
    }

    /** The addresses a hosts file uses to say "this host does not exist". */
    private static boolean isBlockingAddress(String token) {
        return token.equals("0.0.0.0") || token.equals("127.0.0.1") || token.equals("::") || token.equals("::1")
                || token.equals("0") || token.startsWith("127.0.0.");
    }

    /**
     * The host name in lower case, or null if the text is not a host name a list may block: letters, digits,
     * "-" and "_" in labels of up to 63 characters, at least two labels, a last label that is not a number
     * (so no IP addresses), and not a bare suffix like "co.uk".
     */
    public static String normalizeHost(String raw) {
        if (raw == null) return null;
        String host = raw.trim().toLowerCase(Locale.ROOT);
        if (host.endsWith(".")) host = host.substring(0, host.length() - 1);

        int length = host.length();
        if (length < 4 || length > 253) return null;

        int labelLength = 0;
        int dots = 0;
        for (int i = 0; i < length; i++) {
            char c = host.charAt(i);
            if (c == '.') {
                if (labelLength == 0 || host.charAt(i - 1) == '-') return null; //empty label, or a label ending with "-"
                dots++;
                labelLength = 0;
            } else {
                boolean allowed = (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '-' || c == '_';
                if (!allowed) return null;
                if (labelLength == 0 && c == '-') return null;
                if (++labelLength > 63) return null;
            }
        }
        if (dots == 0 || host.charAt(length - 1) == '-') return null;

        String suffix = host.substring(host.lastIndexOf('.') + 1);
        if (suffix.length() < 2 || isNumber(suffix)) return null;
        if (IGNORED_HOSTS.contains(host)) return null;
        if (dots == 1 && suffix.length() == 2 && GENERIC_SECOND_LEVEL_LABELS.contains(host.substring(0, host.indexOf('.')))) return null;

        return host;
    }

    private static boolean isNumber(String text) {
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) < '0' || text.charAt(i) > '9') return false;
        }
        return true;
    }

    /**
     * The address of a list as it is downloaded: trimmed, http or https only. The address of the page of a file on
     * GitHub (".../blob/...") becomes the address of the file itself. Null if it is not a usable address.
     */
    public static String normalizeAddress(String input) {
        if (input == null) return null;
        String url = input.trim();
        if (url.length() > 2000 || url.matches(".*\\s.*")) return null;
        if (!UrlUtils.isWebUrl(url) || UrlUtils.getHostFromURL(url).isEmpty()) return null;

        Matcher github = GITHUB_PAGE.matcher(url);
        if (github.matches()) {
            return "https://raw.githubusercontent.com/" + github.group(1) + "/" + github.group(2) + "/" + github.group(3);
        }
        return url;
    }

}
