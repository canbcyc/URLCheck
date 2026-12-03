package com.trianguloy.urlchecker.modules.companions;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Pure-java (no android dependencies) logic of the instances module.
 * <p>
 * Text format of an instance list file (all of these can be mixed):
 * <pre>
 * [x.com]                  starts the list of a site (also "@x.com" or "# https://www.x.com")
 * nitter.net               one instance per line (with or without scheme)
 * https://xcancel.com
 * ---                      optional separator between lists
 * // comment
 * # a comment             ("# " followed by something that is not a site is a comment)
 * </pre>
 * <p>
 * Each instance line has one of three forms:
 * <pre>
 * nitter.net                       domain swap: only the host is replaced (path/query are kept)
 * +https://web.archive.org/web/    append mode: the whole original url is appended after this text
 * https://r.jina.ai/{url}          template: {url} {url:enc} {host} {path} are replaced (anything with "{" )
 * </pre>
 * Without any header the whole file belongs to a single, caller-provided site.
 */
public class InstanceFormat {

    /** Lowercase host-like name: no scheme, no "www.", no path */
    public static String normalizeSource(String source) {
        var s = source.trim().toLowerCase(Locale.ROOT);
        var schemeEnd = s.indexOf("://");
        if (schemeEnd != -1) s = s.substring(schemeEnd + 3);
        var end = indexOfAny(s, "/?#");
        if (end != -1) s = s.substring(0, end);
        if (s.startsWith("www.")) s = s.substring(4);
        return s;
    }

    /** Parses the text format. Result: site -> instances, in order and without duplicates */
    public static Map<String, List<String>> parseText(String text, String fallbackSource) {
        var result = new LinkedHashMap<String, Set<String>>();
        var current = fallbackSource == null ? "" : normalizeSource(fallbackSource);

        for (var rawLine : text.split("\\r?\\n")) {
            var line = rawLine.trim();
            if (line.isEmpty() || line.startsWith("//")) continue;

            if (line.matches("-{3,}")) {
                // separator: the next list needs its own header
                current = "";
            } else if (line.startsWith("[") && line.endsWith("]")) {
                current = normalizeSource(line.substring(1, line.length() - 1));
            } else if (line.startsWith("#")) {
                var header = line.substring(1).trim();
                // "# site" is a header, any other "# ..." is a comment
                if (looksLikeSite(header)) current = normalizeSource(header);
            } else if (line.startsWith("@")) {
                current = normalizeSource(line.substring(1));
            } else {
                var instance = cleanInstance(line);
                if (instance.isEmpty() || current.isEmpty()) continue;
                var set = result.get(current);
                if (set == null) {
                    set = new LinkedHashSet<>();
                    result.put(current, set);
                }
                set.add(instance);
            }
        }

        var out = new LinkedHashMap<String, List<String>>();
        for (var entry : result.entrySet()) out.put(entry.getKey(), new ArrayList<>(entry.getValue()));
        return out;
    }

    /** a single word with a dot or a scheme, like "x.com" or "https://www.x.com" */
    private static boolean looksLikeSite(String text) {
        return !text.isEmpty() && !text.matches(".*\\s.*") && (text.contains(".") || text.contains("://"));
    }

    /** Trims and removes trailing slashes */
    public static String cleanInstance(String instance) {
        var s = instance.trim();
        // append mode and templates may need their trailing slash
        if (s.startsWith("+") || s.contains("{")) return s;
        while (s.endsWith("/")) s = s.substring(0, s.length() - 1);
        return s;
    }

    /** Returns the registered site that matches the host (exact or as a subdomain), or null */
    public static String findSource(Iterable<String> sources, String host) {
        if (host == null) return null;
        var h = host.toLowerCase(Locale.ROOT);
        String best = null;
        for (var source : sources) {
            if (h.equals(source) || h.endsWith("." + source)) {
                // prefer the most specific one
                if (best == null || source.length() > best.length()) best = source;
            }
        }
        return best;
    }

    /** The host of an url (no userinfo, no port), or null */
    public static String hostOf(String url) {
        var schemeEnd = url.indexOf("://");
        if (schemeEnd == -1) return null;
        var rest = url.substring(schemeEnd + 3);
        var end = indexOfAny(rest, "/?#");
        var authority = end == -1 ? rest : rest.substring(0, end);
        authority = authority.substring(authority.lastIndexOf('@') + 1);
        var port = authority.indexOf(':');
        if (port != -1) authority = authority.substring(0, port);
        return authority.isEmpty() ? null : authority;
    }

    /**
     * Replaces the host of the url with the instance, keeping path, query and fragment.
     * The instance may include a scheme ("https://nitter.net") or a path prefix ("example.com/nitter").
     */
    public static String redirect(String url, String instance) {
        var schemeEnd = url.indexOf("://");
        if (schemeEnd == -1) return url;
        var spec = instance.trim();
        if (spec.startsWith("+")) return append(url, spec.substring(1).trim());
        if (spec.contains("{")) return template(url, spec);
        var scheme = url.substring(0, schemeEnd + 3);
        var rest = url.substring(schemeEnd + 3);
        var end = indexOfAny(rest, "/?#");
        var tail = end == -1 ? "" : rest.substring(end);

        var inst = cleanInstance(instance);
        var instScheme = inst.indexOf("://");
        if (instScheme != -1) {
            scheme = inst.substring(0, instScheme + 3);
            inst = inst.substring(instScheme + 3);
        }
        return scheme + inst + tail;
    }

    /**
     * The link before being redirected to this instance, or null if [url] is not what this instance gives
     * for a link of [source]. Works for domain swap and append mode (templates can not be reversed)
     */
    public static String original(String url, String source, String instance) {
        var spec = instance.trim();
        String candidate;
        if (spec.startsWith("+")) {
            var prefix = spec.substring(1).trim();
            if (!prefix.contains("://")) prefix = "https://" + prefix;
            if (!url.startsWith(prefix) || url.length() == prefix.length()) return null;
            candidate = url.substring(prefix.length());
        } else if (spec.contains("{")) {
            return null;
        } else {
            candidate = redirect(url, source);
        }
        if (candidate == null || hostOf(candidate) == null) return null;
        var again = redirect(candidate, instance);
        return again != null && again.equals(url) && !candidate.equals(url) ? candidate : null;
    }

    /** Append mode: prefix + the original url (the prefix gets "https://" if it has no scheme) */
    public static String append(String url, String prefix) {
        if (!prefix.contains("://")) prefix = "https://" + prefix;
        return prefix + url;
    }

    /** Template mode: {url}, {url:enc} (percent-encoded), {host}, {path} (path+query+fragment, no leading "/") */
    public static String template(String url, String template) {
        var host = hostOf(url);
        var rest = url.substring(url.indexOf("://") + 3);
        var end = indexOfAny(rest, "/?#");
        var path = end == -1 ? "" : rest.substring(end);
        if (path.startsWith("/")) path = path.substring(1);
        var result = template
                .replace("{url:enc}", percentEncode(url))
                .replace("{url}", url)
                .replace("{host}", host == null ? "" : host)
                .replace("{path}", path);
        return result.contains("://") ? result : "https://" + result;
    }

    private static String percentEncode(String text) {
        var sb = new StringBuilder();
        for (var b : text.getBytes(java.nio.charset.StandardCharsets.UTF_8)) {
            var c = (char) (b & 0xFF);
            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || "-_.~".indexOf(c) != -1)
                sb.append(c);
            else sb.append('%').append(String.format(Locale.ROOT, "%02X", (int) c));
        }
        return sb.toString();
    }

    private static int indexOfAny(String text, String chars) {
        for (var i = 0; i < text.length(); i++) {
            if (chars.indexOf(text.charAt(i)) != -1) return i;
        }
        return -1;
    }
}
