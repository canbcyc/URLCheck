package com.trianguloy.urlchecker.modules.companions;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Pure-java logic of the templates module.
 * A template is a link with variable parts: https://www.youtube.com/watch?v={id}
 * "{name}" is replaced as typed, "{name:enc}" is percent-encoded.
 */
public class TemplateUtil {

    private static final Pattern VARIABLE = Pattern.compile("\\{([A-Za-z0-9_\\-]+)(:enc)?\\}");

    /** variable names, in order of appearance and without duplicates */
    public static List<String> variables(String pattern) {
        var names = new LinkedHashSet<String>();
        var m = VARIABLE.matcher(pattern);
        while (m.find()) names.add(m.group(1));
        return new ArrayList<>(names);
    }

    /** replaces the variables; missing ones become empty */
    public static String fill(String pattern, Map<String, String> values) {
        var m = VARIABLE.matcher(pattern);
        var sb = new StringBuilder();
        var last = 0;
        while (m.find()) {
            sb.append(pattern, last, m.start());
            var value = values.get(m.group(1));
            if (value == null) value = "";
            sb.append(m.group(2) != null ? encode(value) : value);
            last = m.end();
        }
        sb.append(pattern.substring(last));
        return sb.toString();
    }

    private static String encode(String value) {
        try {
            return URLEncoder.encode(value, "UTF-8").replace("+", "%20");
        } catch (UnsupportedEncodingException e) {
            return value;
        }
    }
}
