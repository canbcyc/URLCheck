package com.trianguloy.urlchecker.modules.companions;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * Pure-java logic of the macros module.
 * <p>
 * A macro has a "match" (recognizes the links) and "steps" (what to do to them), one step per line:
 * <pre>
 * replace /watch?v= =&gt; /embed/      plain text replace
 * regex ^(https?://)m\. =&gt; $1       regex replace (java syntax, $1 groups)
 * remove-param utm_*                 remove query parameters (a trailing * matches any ending)
 * set-param hl=en                    sets (or adds) a query parameter
 * strip-query / strip-fragment       removes the whole query / fragment
 * scheme https                       sets the scheme
 * host nitter.net                    replaces the host
 * add-prefix www. / remove-prefix www.
 * add-suffix .com / remove-suffix .com
 * decode / encode                    the codec (see the Encode/Decode module)
 * instance                           redirects to an imported instance
 * # comment
 * </pre>
 * Match: a host ("youtube.com", also matches its subdomains), or a pattern with "*" wildcards
 * ("youtube.com/watch*", scheme and leading www. are ignored).
 */
public class MacroEngine {

    /** What the engine needs from the rest of the app */
    public interface Hooks {
        /** the url redirected to an instance, or the same url if there is none */
        String instance(String url);

        /** parts removed when encoding */
        List<String> encodeParts();
    }

    private static final Pattern SCHEME = Pattern.compile("^[a-zA-Z][a-zA-Z0-9+.-]*://");

    // ------------------- match -------------------

    public static boolean matches(String match, String url) {
        if (match == null || url == null) return false;
        var m = match.trim().toLowerCase(Locale.ROOT);
        if (m.isEmpty()) return false;

        if (m.contains("/") || m.contains("*")) {
            var pattern = stripSchemeAndWww(m);
            var target = stripSchemeAndWww(url.toLowerCase(Locale.ROOT));
            var regex = new StringBuilder();
            for (var part : pattern.split("\\*", -1)) {
                if (regex.length() > 0) regex.append(".*");
                regex.append(Pattern.quote(part));
            }
            // a pattern matches the start of the link
            return Pattern.compile(regex + ".*", Pattern.DOTALL).matcher(target).matches();
        }

        var host = InstanceFormat.hostOf(url);
        if (host == null) return false;
        host = host.toLowerCase(Locale.ROOT);
        var wanted = stripSchemeAndWww(m);
        return host.equals(wanted) || host.endsWith("." + wanted);
    }

    private static String stripSchemeAndWww(String text) {
        var s = SCHEME.matcher(text).replaceFirst("");
        return s.startsWith("www.") ? s.substring(4) : s;
    }

    // ------------------- steps -------------------

    /** @return null if all the steps are valid, or a description of the first problem: "line N: text" */
    public static String validate(String steps) {
        var lines = steps.split("\\r?\\n");
        for (var i = 0; i < lines.length; i++) {
            try {
                run("https://example.com/a?b=c", lines[i], null);
            } catch (IllegalArgumentException e) {
                return (i + 1) + ": " + lines[i].trim();
            }
        }
        return null;
    }

    /** Applies all the steps */
    public static String apply(String url, String steps, Hooks hooks) {
        var result = url;
        for (var line : steps.split("\\r?\\n")) {
            try {
                result = run(result, line, hooks);
            } catch (IllegalArgumentException ignored) {
                // invalid steps are skipped
            }
        }
        return result;
    }

    /** Runs one line. Throws IllegalArgumentException if it is not valid */
    private static String run(String url, String rawLine, Hooks hooks) {
        var line = rawLine.trim();
        if (line.isEmpty() || line.startsWith("#") || line.startsWith("//")) return url;

        var space = line.indexOf(' ');
        var command = (space == -1 ? line : line.substring(0, space)).toLowerCase(Locale.ROOT);
        var arg = space == -1 ? "" : line.substring(space + 1).trim();

        switch (command) {
            case "replace": {
                var parts = splitArrow(arg);
                return url.replace(parts[0], parts[1]);
            }
            case "regex": {
                var parts = splitArrow(arg);
                try {
                    return Pattern.compile(parts[0]).matcher(url).replaceAll(parts[1]);
                } catch (PatternSyntaxException | IndexOutOfBoundsException e) {
                    throw new IllegalArgumentException(e);
                }
            }
            case "remove-param":
                need(arg);
                return removeParam(url, arg);
            case "set-param": {
                need(arg);
                if (!arg.contains("=")) throw new IllegalArgumentException("name=value");
                return setParam(url, arg.substring(0, arg.indexOf('=')), arg.substring(arg.indexOf('=') + 1));
            }
            case "strip-query": {
                var q = QueryParts.of(url);
                return q.base + q.fragment;
            }
            case "strip-fragment":
                return QueryParts.of(url).withoutFragment();
            case "scheme":
                need(arg);
                return UrlCodec.setScheme(url, arg.endsWith("://") ? arg : arg + "://");
            case "host":
                need(arg);
                return InstanceFormat.redirect(url, arg);
            case "add-prefix":
                need(arg);
                return UrlCodec.hasPart(url, arg) ? url : UrlCodec.togglePrefix(url, arg);
            case "remove-prefix":
                need(arg);
                return UrlCodec.hasPart(url, arg) ? UrlCodec.togglePrefix(url, arg) : url;
            case "add-suffix":
                need(arg);
                return UrlCodec.hasPart(url, arg) ? url : UrlCodec.toggleSuffix(url, arg, List.of(arg));
            case "remove-suffix":
                need(arg);
                return UrlCodec.hasPart(url, arg) ? UrlCodec.toggleSuffix(url, arg, List.of(arg)) : url;
            case "decode":
                return UrlCodec.isEncoded(url) ? UrlCodec.decode(url) : url;
            case "encode":
                return hooks == null ? url : UrlCodec.encode(url, hooks.encodeParts());
            case "instance":
                return hooks == null ? url : hooks.instance(url);
            default:
                throw new IllegalArgumentException("unknown command");
        }
    }

    private static void need(String arg) {
        if (arg.isEmpty()) throw new IllegalArgumentException("missing argument");
    }

    private static String[] splitArrow(String arg) {
        var i = arg.indexOf("=>");
        if (i == -1) throw new IllegalArgumentException("missing =>");
        var from = arg.substring(0, i).trim();
        if (from.isEmpty()) throw new IllegalArgumentException("empty");
        return new String[]{from, arg.substring(i + 2).trim()};
    }

    // ------------------- query -------------------

    private static class QueryParts {
        String base = "", query = "", fragment = "";
        boolean hasQuery;

        static QueryParts of(String url) {
            var q = new QueryParts();
            var rest = url;
            var hash = rest.indexOf('#');
            if (hash != -1) {
                q.fragment = rest.substring(hash);
                rest = rest.substring(0, hash);
            }
            var mark = rest.indexOf('?');
            if (mark != -1) {
                q.hasQuery = true;
                q.query = rest.substring(mark + 1);
                rest = rest.substring(0, mark);
            }
            q.base = rest;
            return q;
        }

        String join(List<String> params) {
            return base + (params.isEmpty() ? "" : "?" + String.join("&", params)) + fragment;
        }

        String withoutFragment() {
            return base + (hasQuery ? "?" + query : "");
        }

        List<String> params() {
            var list = new ArrayList<String>();
            if (!query.isEmpty()) for (var p : query.split("&")) if (!p.isEmpty()) list.add(p);
            return list;
        }
    }

    private static String nameOf(String param) {
        var eq = param.indexOf('=');
        return eq == -1 ? param : param.substring(0, eq);
    }

    private static String removeParam(String url, String name) {
        var q = QueryParts.of(url);
        var wildcard = name.endsWith("*");
        var prefix = wildcard ? name.substring(0, name.length() - 1) : name;
        var kept = new ArrayList<String>();
        for (var p : q.params()) {
            var n = nameOf(p);
            if (!(wildcard ? n.startsWith(prefix) : n.equals(prefix))) kept.add(p);
        }
        return q.join(kept);
    }

    private static String setParam(String url, String name, String value) {
        var q = QueryParts.of(url);
        var params = q.params();
        var found = false;
        for (var i = 0; i < params.size(); i++) {
            if (nameOf(params.get(i)).equals(name)) {
                params.set(i, name + "=" + value);
                found = true;
            }
        }
        if (!found) params.add(name + "=" + value);
        return q.join(params);
    }
}
