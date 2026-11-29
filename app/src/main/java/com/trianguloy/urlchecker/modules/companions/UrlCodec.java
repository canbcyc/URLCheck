package com.trianguloy.urlchecker.modules.companions;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Pure-java (no android dependencies) logic of the codec module.
 * <p>
 * encode: removes the selected parts, then "/" -> "%2F" and "." -> "(dot)"
 * https://www.example.com/folder/file.html -> example%2Ffolder%2Ffile(dot)html
 * <p>
 * decode: the opposite, and adds "https://" if there is no scheme
 * example%2Ffolder%2Ffile(dot)html -> https://example/folder/file.html
 * <p>
 * To keep decode(encode(x)) lossless, literal "%" is written as "%25" and a literal "(dot)" as "%28dot)".
 */
public class UrlCodec {

    private static final String SLASH = "%2F";
    private static final String DOT = "(dot)";
    private static final String PERCENT = "%25";
    private static final String OPEN = "%28";

    private static final Pattern HAS_SCHEME = Pattern.compile("^[a-zA-Z][a-zA-Z0-9+.-]*://.*", Pattern.DOTALL);

    /** Kind of a removable part, deduced from its text */
    public enum Kind {
        /** ends with "://", like "https://" */
        SCHEME,
        /** starts with ".", like ".com". Removed from the end of the host */
        HOST_SUFFIX,
        /** anything else, like "www.". Removed from the start of the host */
        HOST_PREFIX
    }

    public static Kind kindOf(String part) {
        if (part.endsWith("://")) return Kind.SCHEME;
        if (part.startsWith(".")) return Kind.HOST_SUFFIX;
        return Kind.HOST_PREFIX;
    }

    // ------------------- detection -------------------

    /** true if the text looks like an encoded url (no scheme, and contains an encoded marker) */
    public static boolean isEncoded(String text) {
        if (text == null || HAS_SCHEME.matcher(text).matches()) return false;
        var upper = text.toUpperCase(Locale.ROOT);
        return upper.contains(SLASH) || upper.contains("(DOT)");
    }

    // ------------------- encode -------------------

    /** @param removals parts to remove (case-insensitive). Mixed kinds are allowed */
    public static String encode(String url, List<String> removals) {
        var scheme = "";
        var rest = url;
        // scheme
        var schemeEnd = url.indexOf("://");
        if (schemeEnd != -1 && HAS_SCHEME.matcher(url).matches()) {
            scheme = url.substring(0, schemeEnd + 3);
            rest = url.substring(schemeEnd + 3);
        }

        // split host (with userinfo) from the remaining
        var authorityEnd = indexOfAny(rest, "/?#", 0);
        if (authorityEnd == -1) authorityEnd = rest.length();
        var authority = rest.substring(0, authorityEnd);
        var tail = rest.substring(authorityEnd);

        var hostStart = authority.lastIndexOf('@') + 1;
        var userinfo = authority.substring(0, hostStart);
        var hostPort = authority.substring(hostStart);
        var portStart = hostPort.indexOf(':');
        var host = portStart == -1 ? hostPort : hostPort.substring(0, portStart);
        var port = portStart == -1 ? "" : hostPort.substring(portStart);

        // removals
        for (var part : removals) {
            if (part.isEmpty()) continue;
            switch (kindOf(part)) {
                case SCHEME:
                    if (scheme.equalsIgnoreCase(part)) scheme = "";
                    break;
                case HOST_PREFIX:
                    if (startsWithIgnoreCase(host, part) && host.length() > part.length())
                        host = host.substring(part.length());
                    break;
                case HOST_SUFFIX:
                    if (endsWithIgnoreCase(host, part) && host.length() > part.length())
                        host = host.substring(0, host.length() - part.length());
                    break;
            }
        }

        return escape(scheme + userinfo + host + port + tail);
    }

    private static String escape(String text) {
        var sb = new StringBuilder();
        for (var i = 0; i < text.length(); i++) {
            var c = text.charAt(i);
            if (c == '/') sb.append(SLASH);
            else if (c == '.') sb.append(DOT);
            else if (c == '%') sb.append(PERCENT);
            else if (c == '(' && text.startsWith(DOT, i)) sb.append(OPEN);
            else sb.append(c);
        }
        return sb.toString();
    }

    // ------------------- decode -------------------

    public static String decode(String text) {
        var sb = new StringBuilder();
        var i = 0;
        while (i < text.length()) {
            if (text.regionMatches(true, i, SLASH, 0, 3)) {
                sb.append('/');
                i += 3;
            } else if (text.regionMatches(true, i, PERCENT, 0, 3)) {
                sb.append('%');
                i += 3;
            } else if (text.regionMatches(true, i, OPEN, 0, 3)) {
                sb.append('(');
                i += 3;
            } else if (text.regionMatches(true, i, DOT, 0, 5)) {
                sb.append('.');
                i += 5;
            } else {
                sb.append(text.charAt(i));
                i++;
            }
        }
        var decoded = sb.toString();
        return HAS_SCHEME.matcher(decoded).matches() ? decoded : "https://" + decoded;
    }

    // ------------------- editing (insert parts in place) -------------------

    /** Sets the scheme (replacing the existing one, if any) */
    public static String setScheme(String url, String scheme) {
        var end = url.indexOf("://");
        if (end != -1 && HAS_SCHEME.matcher(url).matches()) return scheme + url.substring(end + 3);
        return scheme + url;
    }

    /** Adds the prefix at the start of the host, or removes it if already there */
    public static String togglePrefix(String url, String prefix) {
        var p = split(url);
        if (startsWithIgnoreCase(p.host, prefix)) p.host = p.host.substring(prefix.length());
        else p.host = prefix + p.host;
        return p.join();
    }

    /**
     * Adds the suffix at the end of the host (just before the first "/", "?", "#" or port), or removes it if already there.
     * If the host already ends with another one of [all], that one is replaced.
     */
    public static String toggleSuffix(String url, String suffix, List<String> all) {
        var p = split(url);
        if (endsWithIgnoreCase(p.host, suffix)) {
            p.host = p.host.substring(0, p.host.length() - suffix.length());
        } else {
            for (var other : all) {
                if (!other.isEmpty() && endsWithIgnoreCase(p.host, other)) {
                    p.host = p.host.substring(0, p.host.length() - other.length());
                    break;
                }
            }
            p.host += suffix;
        }
        return p.join();
    }

    /** true if the url currently has this part (scheme at the start, prefix/suffix on the host) */
    public static boolean hasPart(String url, String part) {
        var p = split(url);
        switch (kindOf(part)) {
            case SCHEME:
                return p.scheme.equalsIgnoreCase(part);
            case HOST_SUFFIX:
                return endsWithIgnoreCase(p.host, part);
            default:
                return startsWithIgnoreCase(p.host, part);
        }
    }

    // ------------------- helpers -------------------

    private static class Parts {
        String scheme, userinfo, host, port, tail;

        String join() {
            return scheme + userinfo + host + port + tail;
        }
    }

    private static Parts split(String url) {
        var p = new Parts();
        p.scheme = "";
        var rest = url;
        var schemeEnd = url.indexOf("://");
        if (schemeEnd != -1 && HAS_SCHEME.matcher(url).matches()) {
            p.scheme = url.substring(0, schemeEnd + 3);
            rest = url.substring(schemeEnd + 3);
        }
        var authorityEnd = indexOfAny(rest, "/?#", 0);
        if (authorityEnd == -1) authorityEnd = rest.length();
        var authority = rest.substring(0, authorityEnd);
        p.tail = rest.substring(authorityEnd);
        var hostStart = authority.lastIndexOf('@') + 1;
        p.userinfo = authority.substring(0, hostStart);
        var hostPort = authority.substring(hostStart);
        var portStart = hostPort.indexOf(':');
        p.host = portStart == -1 ? hostPort : hostPort.substring(0, portStart);
        p.port = portStart == -1 ? "" : hostPort.substring(portStart);
        return p;
    }

    private static int indexOfAny(String text, String chars, int from) {
        for (var i = from; i < text.length(); i++) {
            if (chars.indexOf(text.charAt(i)) != -1) return i;
        }
        return -1;
    }

    private static boolean startsWithIgnoreCase(String text, String prefix) {
        return text.regionMatches(true, 0, prefix, 0, prefix.length());
    }

    private static boolean endsWithIgnoreCase(String text, String suffix) {
        return text.length() >= suffix.length() && text.regionMatches(true, text.length() - suffix.length(), suffix, 0, suffix.length());
    }

    /** Splits a stored list pref into non-empty entries */
    public static List<String> clean(List<String> list) {
        var result = new ArrayList<String>();
        for (var s : list) if (s != null && !s.trim().isEmpty()) result.add(s.trim());
        return result;
    }
}
