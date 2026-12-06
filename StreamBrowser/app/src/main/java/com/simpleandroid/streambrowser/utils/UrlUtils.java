package com.simpleandroid.streambrowser.utils;

import java.io.IOException;
import java.io.UnsupportedEncodingException;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.net.URLDecoder;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * URL helpers. The parsing methods are plain Java (no Android classes) so they can be unit tested on the JVM.
 */
public class UrlUtils {

    /** Second-level labels that form a registrable suffix together with a 2-letter country code (co.uk, com.au, ...). */
    private static final Set<String> SECOND_LEVEL_LABELS = new HashSet<>(Arrays.asList(
            "co", "com", "org", "net", "gov", "edu", "ac", "or", "ne", "go"
    ));

    /** Returns the scheme in lower case ("http", "https", ...) or an empty string. */
    public static String getScheme(String url) {
        if (url == null) return "";
        int index = url.indexOf("://");
        if (index <= 0) {
            int colon = url.indexOf(':');
            if (colon > 0 && url.substring(0, colon).matches("[A-Za-z][A-Za-z0-9+.-]*")) {
                return url.substring(0, colon).toLowerCase(Locale.ROOT);
            }
            return "";
        }
        return url.substring(0, index).toLowerCase(Locale.ROOT);
    }

    public static boolean isWebUrl(String url) {
        String scheme = getScheme(url);
        return scheme.equals("http") || scheme.equals("https");
    }

    /** Host name without user info and port, lower case. Empty string if the URL has no host. */
    public static String getHostFromURL(String url) {
        if (url == null) return "";
        int start = url.indexOf("://");
        if (start < 0) return "";
        start += 3;
        int end = url.length();
        for (int i = start; i < url.length(); i++) {
            char c = url.charAt(i);
            if (c == '/' || c == '?' || c == '#') {
                end = i;
                break;
            }
        }
        String authority = url.substring(start, end);
        int at = authority.lastIndexOf('@');
        if (at >= 0) authority = authority.substring(at + 1);
        if (authority.startsWith("[")) { //ipv6 literal
            int close = authority.indexOf(']');
            return close > 0 ? authority.substring(0, close + 1).toLowerCase(Locale.ROOT) : authority;
        }
        int colon = authority.lastIndexOf(':');
        if (colon >= 0) authority = authority.substring(0, colon);
        return authority.toLowerCase(Locale.ROOT);
    }

    /** Registrable domain, e.g. "video.example.co.uk" -> "example.co.uk". */
    public static String getDomainNameFromURL(String url) {
        String host = getHostFromURL(url);
        if (host.isEmpty() || host.startsWith("[") || host.matches("\\d{1,3}(\\.\\d{1,3}){3}")) {
            return host;
        }
        String[] parts = host.split("\\.");
        int length = parts.length;
        if (length < 2) return host;
        boolean twoPartSuffix = length >= 3
                && parts[length - 1].length() == 2
                && SECOND_LEVEL_LABELS.contains(parts[length - 2]);
        int keep = twoPartSuffix ? 3 : 2;
        StringBuilder builder = new StringBuilder();
        for (int i = length - keep; i < length; i++) {
            if (builder.length() > 0) builder.append('.');
            builder.append(parts[i]);
        }
        return builder.toString();
    }

    private static int pathStart(String url) {
        int start = url.indexOf("://");
        start = start < 0 ? 0 : start + 3;
        int slash = url.indexOf('/', start);
        return slash < 0 ? url.length() : slash;
    }

    private static int pathEnd(String url) {
        int end = url.length();
        int query = url.indexOf('?');
        if (query >= 0) end = Math.min(end, query);
        int fragment = url.indexOf('#');
        if (fragment >= 0) end = Math.min(end, fragment);
        return end;
    }

    /** Last path segment (decoded), without query or fragment. Empty string if there is none. */
    public static String getFileNameFromUrl(String url) {
        if (url == null) return "";
        int pathStart = pathStart(url);
        int pathEnd = pathEnd(url);
        if (pathStart >= pathEnd) return "";
        String path = url.substring(pathStart, pathEnd);
        int slash = path.lastIndexOf('/');
        String name = slash >= 0 ? path.substring(slash + 1) : path;
        if (name.isEmpty() && slash > 0) { //trailing slash: use the previous segment
            String trimmed = path.substring(0, slash);
            int previous = trimmed.lastIndexOf('/');
            name = previous >= 0 ? trimmed.substring(previous + 1) : trimmed;
        }
        try {
            return URLDecoder.decode(name.replace("+", "%2B"), "UTF-8");
        } catch (UnsupportedEncodingException | IllegalArgumentException e) {
            return name;
        }
    }

    /** The URL up to and including the last "/" of its path, e.g. "https://a.com/x/y.m3u8?z" -> "https://a.com/x/". */
    public static String getAddressWithoutFileName(String url) {
        int pathStart = pathStart(url);
        int pathEnd = pathEnd(url);
        int slash = url.lastIndexOf('/', pathEnd - 1);
        if (slash < pathStart) { //no path
            return url.substring(0, pathEnd) + "/";
        }
        return url.substring(0, slash + 1);
    }

    /** The URL without query and fragment. */
    public static String stripQuery(String url) {
        return url.substring(0, pathEnd(url));
    }

    /** Resolves a (possibly relative) reference found in a playlist against the URL of that playlist. */
    public static String resolve(String base, String reference) {
        String ref = reference.trim();
        if (isWebUrl(ref)) return ref;
        if (ref.startsWith("//")) return getScheme(base) + ":" + ref;
        int pathStart = pathStart(base);
        if (ref.startsWith("/")) return base.substring(0, pathStart) + ref;
        String directory = getAddressWithoutFileName(base);
        try {
            return URI.create(directory.replace(" ", "%20")).resolve(ref.replace(" ", "%20")).toString();
        } catch (IllegalArgumentException e) {
            return directory + ref;
        }
    }

    public static HttpURLConnection connectToUrl(String url, Map<String, String> headers) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setConnectTimeout(8000);
        connection.setReadTimeout(15000);
        for (Map.Entry<String, String> entry : headers.entrySet()) {
            connection.setRequestProperty(entry.getKey(), entry.getValue());
        }
        connection.connect();
        return connection;
    }

}
