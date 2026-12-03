package com.trianguloy.urlchecker.modules.companions;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Pure-java (no android dependencies) logic of the codec module.
 * <p>
 * encode: removes the selected parts, then "/" -> "%2F", and the dot of a file extension (html, php, aspx...) is removed
 * https://www.example.com/folder/file.html -> example.com%2Ffolder%2Ffilehtml
 * <p>
 * decode: the opposite: a final "html"/"php"/"aspx" gets its dot back, and "https://" is added if there is no scheme
 * example.com%2Ffolder%2Ffilehtml -> https://example.com/folder/file.html
 * (the old "(dot)" format is still decoded)
 * <p>
 * To keep decode(encode(x)) lossless, literal "%" is written as "%25".
 */
public class UrlCodec {

    private static final String SLASH = "%2F";
    private static final String DOT = "(dot)";
    private static final String PERCENT = "%25";
    private static final String OPEN = "%28";

    public static final List<String> DEFAULT_EXTENSIONS = java.util.Arrays.asList("html", "php", "aspx");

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
        return encode(url, removals, DEFAULT_EXTENSIONS);
    }

    /** @param extensions file extensions whose dot is removed (only at the end of the path) */
    public static String encode(String url, List<String> removals, List<String> extensions) {
        return encode(url, removals, extensions, new ArrayList<>());
    }

    /**
     * @param keepTlds domain endings (like ".net") that are not removed, only their dot: example.net -> examplenet
     */
    public static String encode(String url, List<String> removals, List<String> extensions, List<String> keepTlds) {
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

        host = dropTldDot(host, keepTlds);
        return escape(scheme + userinfo + host + port + dropExtensionDot(tail, extensions));
    }

    /** "example.net" -> "examplenet" (longest matching ending first) */
    private static String dropTldDot(String host, List<String> keepTlds) {
        String best = null;
        for (var tld : keepTlds) {
            var t = tld.trim();
            if (t.length() < 2 || !t.startsWith(".")) continue;
            if (host.length() > t.length() && endsWithIgnoreCase(host, t) && (best == null || t.length() > best.length())) best = t;
        }
        if (best == null) return host;
        return host.substring(0, host.length() - best.length()) + best.substring(1);
    }

    /** "examplenet" -> "example.net" (the ending must be a known one, and not already have its dot) */
    private static String restoreTldDot(String host, List<String> keepTlds) {
        String best = null;
        for (var tld : keepTlds) {
            var t = tld.trim();
            if (t.length() < 2 || !t.startsWith(".")) continue;
            var ext = t.substring(1);
            if (host.length() > ext.length() && endsWithIgnoreCase(host, ext)
                    && host.charAt(host.length() - ext.length() - 1) != '.'
                    && (best == null || t.length() > best.length())) best = t;
        }
        if (best == null) return host;
        var cut = host.length() - (best.length() - 1);
        return host.substring(0, cut) + "." + host.substring(cut);
    }

    /** "/a/file.html?x=1" -> "/a/filehtml?x=1" */
    private static String dropExtensionDot(String tail, List<String> extensions) {
        var pathEnd = indexOfAny(tail, "?#", 0);
        if (pathEnd == -1) pathEnd = tail.length();
        var path = tail.substring(0, pathEnd);
        var slash = path.lastIndexOf('/');
        var name = path.substring(slash + 1);
        for (var ext : extensions) {
            var e = ext.trim();
            if (e.isEmpty()) continue;
            var dotExt = "." + e;
            if (name.length() > dotExt.length() && endsWithIgnoreCase(name, dotExt)) {
                return path.substring(0, path.length() - dotExt.length()) + path.substring(path.length() - e.length()) + tail.substring(pathEnd);
            }
        }
        return tail;
    }

    /** "/a/filehtml?x=1" -> "/a/file.html?x=1" */
    private static String restoreExtensionDot(String text, List<String> extensions) {
        var pathEnd = indexOfAny(text, "?#", 0);
        if (pathEnd == -1) pathEnd = text.length();
        var path = text.substring(0, pathEnd);
        var name = path.substring(path.lastIndexOf('/') + 1);
        for (var ext : extensions) {
            var e = ext.trim();
            if (e.isEmpty()) continue;
            if (name.length() > e.length() && endsWithIgnoreCase(name, e) && name.charAt(name.length() - e.length() - 1) != '.') {
                return path.substring(0, path.length() - e.length()) + "." + path.substring(path.length() - e.length()) + text.substring(pathEnd);
            }
        }
        return text;
    }

    private static String escape(String text) {
        var sb = new StringBuilder();
        for (var i = 0; i < text.length(); i++) {
            var c = text.charAt(i);
            if (c == '/') sb.append(SLASH);
            else if (c == '%') sb.append(PERCENT);
            else if (c == '(' && text.startsWith(DOT, i)) sb.append(OPEN);
            else sb.append(c);
        }
        return sb.toString();
    }

    // ------------------- decode -------------------

    public static String decode(String text) {
        return decode(text, DEFAULT_EXTENSIONS);
    }

    public static String decode(String text, List<String> extensions) {
        return decode(text, extensions, new ArrayList<>());
    }

    public static String decode(String text, List<String> extensions, List<String> keepTlds) {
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
        // the dot of the extension: only if the text had no old-style "(dot)" markers
        if (!containsIgnoreCase(text, DOT)) {
            var schemeEnd = decoded.indexOf("://");
            var hasScheme = schemeEnd != -1 && HAS_SCHEME.matcher(decoded).matches();
            var head = hasScheme ? decoded.substring(0, schemeEnd + 3) : "";
            var body = hasScheme ? decoded.substring(schemeEnd + 3) : decoded;
            var slash = body.indexOf('/');
            // the host: the dot of its ending
            var hostEnd = indexOfAny(body, "/?#:", 0);
            if (hostEnd == -1) hostEnd = body.length();
            body = restoreTldDot(body.substring(0, hostEnd), keepTlds) + body.substring(hostEnd);
            slash = body.indexOf('/');
            // never inside the host
            if (slash != -1) {
                body = body.substring(0, slash) + restoreExtensionDot(body.substring(slash), extensions);
            }
            decoded = head + body;
        }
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

    private static boolean containsIgnoreCase(String text, String part) {
        return text.toLowerCase(Locale.ROOT).contains(part.toLowerCase(Locale.ROOT));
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
