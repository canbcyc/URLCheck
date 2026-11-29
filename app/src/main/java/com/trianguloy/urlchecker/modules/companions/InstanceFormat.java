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
 * Text format of an instance list file:
 * <pre>
 * [x.com]            (or @x.com) starts the list of a site
 * nitter.net
 * https://xcancel.com
 * // comment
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

            if (line.startsWith("[") && line.endsWith("]")) {
                current = normalizeSource(line.substring(1, line.length() - 1));
            } else if (line.startsWith("@")) {
                current = normalizeSource(line.substring(1));
            } else {
                var instance = cleanInstance(line);
                if (instance.isEmpty() || current.isEmpty()) continue;
                result.computeIfAbsent(current, k -> new LinkedHashSet<>()).add(instance);
            }
        }

        var out = new LinkedHashMap<String, List<String>>();
        for (var entry : result.entrySet()) out.put(entry.getKey(), new ArrayList<>(entry.getValue()));
        return out;
    }

    /** Trims and removes trailing slashes */
    public static String cleanInstance(String instance) {
        var s = instance.trim();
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

    private static int indexOfAny(String text, String chars) {
        for (var i = 0; i < text.length(); i++) {
            if (chars.indexOf(text.charAt(i)) != -1) return i;
        }
        return -1;
    }
}
