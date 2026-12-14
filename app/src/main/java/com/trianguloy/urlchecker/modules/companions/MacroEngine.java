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
 * extract-param NAME                the link inside a parameter (?adjust_redirect=https%3A%2F%2F...) becomes the link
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

        /** the address the site redirects this url to (network, blocking), or the same url if it does not redirect */
        default String follow(String url) {
            return url;
        }
    }

    /** true if some step needs the network (it must run in the background) */
    public static boolean needsNetwork(String steps) {
        for (var line : steps.split("\\r?\\n")) if (line.trim().toLowerCase(Locale.ROOT).startsWith("follow-redirect")) return true;
        return false;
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
            case "extract-param": {
                need(arg);
                var value = paramValue(url, arg);
                return value != null && value.contains("://") ? value : url;
            }
            case "decode":
                return UrlCodec.isEncoded(url) ? UrlCodec.decode(url) : url;
            case "encode":
                return hooks == null ? url : UrlCodec.encode(url, hooks.encodeParts());
            case "instance":
                return hooks == null ? url : hooks.instance(url);
            case "follow-redirect":
                return hooks == null ? url : hooks.follow(url);
            default:
                throw new IllegalArgumentException("unknown command");
        }
    }

    /** the decoded value of a query parameter, or null */
    private static String paramValue(String url, String name) {
        var q = url.indexOf('?');
        if (q == -1) return null;
        var end = url.indexOf('#', q);
        var query = url.substring(q + 1, end == -1 ? url.length() : end);
        for (var pair : query.split("&")) {
            var eq = pair.indexOf('=');
            if (eq != -1 && pair.substring(0, eq).equals(name)) {
                try {
                    return java.net.URLDecoder.decode(pair.substring(eq + 1), "UTF-8");
                } catch (java.io.IOException | IllegalArgumentException e) {
                    return null;
                }
            }
        }
        return null;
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

    // ------------------- recording -------------------

    /** Deduces the steps that turn [before] into [after] (used by the macro recorder). Empty if nothing changed */
    private static String guess(String before, String after) {
        if (before == null || after == null || before.equals(after)) return "";
        var steps = new StringBuilder();
        var b = InferParts.of(before);
        var a = InferParts.of(after);
        if (b == null || a == null) {
            // not url-like (probably encoded): only the codec can explain it
            return steps.append(UrlCodecHint.step(before, after)).toString();
        }
        if (!b.scheme.equals(a.scheme)) steps.append("scheme ").append(a.scheme).append('\n');
        if (!b.host.equalsIgnoreCase(a.host)) {
            if (a.host.startsWith("www.") && a.host.substring(4).equalsIgnoreCase(b.host)) steps.append("add-prefix www.\n");
            else if (b.host.startsWith("www.") && b.host.substring(4).equalsIgnoreCase(a.host)) steps.append("remove-prefix www.\n");
            else steps.append("host ").append(a.host).append('\n');
        }
        if (!b.path.equals(a.path)) {
            // replace the differing middle part
            var start = 0;
            while (start < b.path.length() && start < a.path.length() && b.path.charAt(start) == a.path.charAt(start)) start++;
            var endB = b.path.length();
            var endA = a.path.length();
            while (endB > start && endA > start && b.path.charAt(endB - 1) == a.path.charAt(endA - 1)) {
                endB--;
                endA--;
            }
            var from = b.path.substring(start, endB);
            var to = a.path.substring(start, endA);
            if (!from.isEmpty()) steps.append("replace ").append(from).append(" => ").append(to).append('\n');
            else if (start == b.path.length()) steps.append("replace ").append(b.path.isEmpty() ? "" : b.path.substring(Math.max(0, b.path.length() - 1))).append(" => ").append(b.path.isEmpty() ? "" : b.path.substring(Math.max(0, b.path.length() - 1))).append(to).append('\n');
        }
        // query params
        var qb = parseQuery(b.query);
        var qa = parseQuery(a.query);
        if (!b.query.isEmpty() && a.query.isEmpty()) {
            steps.append("strip-query\n");
        } else {
            for (var key : qb.keySet()) if (!qa.containsKey(key)) steps.append("remove-param ").append(key).append('\n');
            for (var e : qa.entrySet()) {
                if (!e.getValue().equals(qb.get(e.getKey()))) steps.append("set-param ").append(e.getKey()).append('=').append(e.getValue()).append('\n');
            }
        }
        if (!b.fragment.isEmpty() && a.fragment.isEmpty()) steps.append("strip-fragment\n");
        return steps.toString().trim();
    }

    /**
     * The steps that turn [before] into [after], checked by running them. "" if nothing changed.
     * null if they can not be reproduced from the link alone (for example, a redirect found on the network)
     */
    public static String infer(String before, String after) {
        if (before == null || after == null || before.equals(after)) return "";
        var candidates = new ArrayList<String>();
        // the new link is inside a parameter of the old one (redirect wrappers like ?adjust_redirect=https%3A%2F%2F...)
        var q = before.indexOf('?');
        if (q != -1) {
            for (var pair : before.substring(q + 1).split("[&#]")) {
                var eq = pair.indexOf('=');
                if (eq > 0) candidates.add("extract-param " + pair.substring(0, eq));
            }
        }
        // a different site AND different contents is a redirect found elsewhere (network), not something a macro can do
        var pb = InferParts.of(before);
        var pa = InferParts.of(after);
        var rewritten = pb != null && pa != null && !pb.host.equalsIgnoreCase(pa.host)
                && !(pa.host.equalsIgnoreCase("www." + pb.host) || pb.host.equalsIgnoreCase("www." + pa.host))
                && !(pb.path.equals(pa.path) && pb.query.equals(pa.query));
        if (!rewritten) candidates.add(guess(before, after));
        for (var steps : candidates) {
            if (!steps.isEmpty() && apply(before, steps, NO_HOOKS).equals(after)) return steps;
        }
        return null;
    }

    private static final Hooks NO_HOOKS = new Hooks() {
        @Override
        public String instance(String url) {
            return url;
        }

        @Override
        public List<String> encodeParts() {
            return new ArrayList<>();
        }
    };

    /**
     * Steps of a whole recording (every link that was shown, in order). A change that the link itself does not
     * explain (the redirect found with "Check") becomes a follow-redirect step.
     * Result: {first link of the recording, steps} or null if nothing could be recorded
     */
    public static String[] inferChain(List<String> urls) {
        String start = null;
        var steps = new StringBuilder();
        for (var i = 1; i < urls.size(); i++) {
            var step = infer(urls.get(i - 1), urls.get(i));
            if (step == null) {
                // not something the link itself explains: it came from the network ("Check" -> the redirected link)
                step = "follow-redirect";
            }
            if (step.isEmpty()) continue;
            if (start == null) start = urls.get(i - 1);
            if (steps.length() > 0) steps.append('\n');
            steps.append(step);
        }
        return start == null ? null : new String[]{start, steps.toString()};
    }

    private static java.util.Map<String, String> parseQuery(String query) {
        var map = new java.util.LinkedHashMap<String, String>();
        if (query.isEmpty()) return map;
        for (var pair : query.split("&")) {
            if (pair.isEmpty()) continue;
            var eq = pair.indexOf('=');
            map.put(eq == -1 ? pair : pair.substring(0, eq), eq == -1 ? "" : pair.substring(eq + 1));
        }
        return map;
    }

    private static class InferParts {
        String scheme, host, path, query, fragment;

        static InferParts of(String url) {
            var m = Pattern.compile("^([a-zA-Z][a-zA-Z0-9+.-]*)://([^/?#]*)([^?#]*)(?:\\?([^#]*))?(?:#(.*))?$", Pattern.DOTALL).matcher(url);
            if (!m.matches()) return null;
            var p = new InferParts();
            p.scheme = m.group(1);
            p.host = m.group(2);
            p.path = m.group(3);
            p.query = m.group(4) == null ? "" : m.group(4);
            p.fragment = m.group(5) == null ? "" : m.group(5);
            return p;
        }
    }

    private static class UrlCodecHint {
        static String step(String before, String after) {
            if (UrlCodec.isEncoded(after) && !UrlCodec.isEncoded(before)) return "encode";
            if (UrlCodec.isEncoded(before) && !UrlCodec.isEncoded(after)) return "decode";
            return "";
        }
    }
}
