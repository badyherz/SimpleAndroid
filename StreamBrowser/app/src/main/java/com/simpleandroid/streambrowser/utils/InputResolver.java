package com.simpleandroid.streambrowser.utils;

import java.util.regex.Pattern;

/**
 * Decides what the text typed into the address bar means: an address or a search.
 * Plain Java so it can be unit tested on the JVM.
 */
public class InputResolver {

    private static final Pattern HOST_LIKE = Pattern.compile(
            "^(localhost|(\\d{1,3}\\.){3}\\d{1,3}|([A-Za-z0-9-]+\\.)+[A-Za-z]{2,})(:\\d{1,5})?([/?#].*)?$"
    );

    private static final Pattern LOCAL_HOST = Pattern.compile(
            "^(localhost|(\\d{1,3}\\.){3}\\d{1,3})(:\\d{1,5})?([/?#].*)?$"
    );

    /** @return the URL to load, or null if the input is empty. */
    public static String resolve(String input, String searchUrlPrefix) {
        if (input == null) return null;
        String text = input.trim();
        if (text.isEmpty()) return null;

        if (UrlUtils.isWebUrl(text)) {
            return text;
        }

        boolean hasWhitespace = text.matches(".*\\s.*");
        if (!hasWhitespace && HOST_LIKE.matcher(text).matches()) {
            return (LOCAL_HOST.matcher(text).matches() ? "http://" : "https://") + text;
        }

        return searchUrlPrefix + encode(text);
    }

    private static String encode(String text) {
        try {
            return java.net.URLEncoder.encode(text, "UTF-8");
        } catch (java.io.UnsupportedEncodingException e) {
            return text.replace(" ", "+");
        }
    }

}
