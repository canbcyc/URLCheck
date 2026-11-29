package com.trianguloy.urlchecker.modules.companions;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Stores the instance lists, one file per site (one instance per line), so there is no limit on how many sites or instances.
 * Files live in the app private storage: files/instances/&lt;site&gt;.txt
 */
public class InstanceStore {

    private final File dir;

    public InstanceStore(Context cntx) {
        dir = new File(cntx.getFilesDir(), "instances");
    }

    private File file(String source) {
        return new File(dir, source.replaceAll("[^a-z0-9.\\-]", "_") + ".txt");
    }

    /** the registered sites */
    public List<String> sources() {
        var names = new ArrayList<String>();
        var files = dir.listFiles();
        if (files == null) return names;
        Arrays.sort(files);
        for (var f : files) {
            var name = f.getName();
            if (name.endsWith(".txt")) names.add(name.substring(0, name.length() - 4));
        }
        return names;
    }

    public List<String> load(String source) {
        var list = new ArrayList<String>();
        var f = file(source);
        if (!f.exists()) return list;
        try (var reader = new BufferedReader(new FileReader(f))) {
            String line;
            while ((line = reader.readLine()) != null) if (!line.isEmpty()) list.add(line);
        } catch (IOException ignored) {
        }
        return list;
    }

    /** replaces the list of the site */
    public void save(String source, List<String> instances) throws IOException {
        //noinspection ResultOfMethodCallIgnored
        dir.mkdirs();
        try (var writer = new FileWriter(file(source))) {
            for (var instance : instances) writer.write(instance + "\n");
        }
    }

    public void delete(String source) {
        //noinspection ResultOfMethodCallIgnored
        file(source).delete();
    }

    /**
     * Imports the content of a list file (text format of {@link InstanceFormat}, or JSON), replacing the lists of the sites it contains.
     *
     * @param fallbackSource the site for lists without a header
     * @return site -> amount of instances imported
     */
    public Map<String, Integer> importText(String text, String fallbackSource) throws IOException {
        Map<String, List<String>> parsed;
        var trimmed = text.trim();
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            try {
                parsed = parseJson(trimmed, fallbackSource);
            } catch (JSONException e) {
                throw new IOException("Invalid json", e);
            }
        } else {
            parsed = InstanceFormat.parseText(text, fallbackSource);
        }

        var counts = new LinkedHashMap<String, Integer>();
        for (var entry : parsed.entrySet()) {
            if (entry.getValue().isEmpty()) continue;
            save(entry.getKey(), entry.getValue());
            counts.put(entry.getKey(), entry.getValue().size());
        }
        return counts;
    }

    /** {"x.com": ["nitter.net", ...], ...} or just ["nitter.net", ...] (for the fallback site). Items may be strings or objects with url/domain/host */
    private static Map<String, List<String>> parseJson(String json, String fallbackSource) throws JSONException {
        var result = new LinkedHashMap<String, List<String>>();
        if (json.startsWith("{")) {
            var object = new JSONObject(json);
            var keys = object.keys();
            while (keys.hasNext()) {
                var key = keys.next();
                var source = InstanceFormat.normalizeSource(key);
                if (!source.isEmpty()) result.put(source, readArray(object.getJSONArray(key)));
            }
        } else {
            var source = InstanceFormat.normalizeSource(fallbackSource == null ? "" : fallbackSource);
            if (!source.isEmpty()) result.put(source, readArray(new JSONArray(json)));
        }
        return result;
    }

    private static List<String> readArray(JSONArray array) throws JSONException {
        var set = new java.util.LinkedHashSet<String>();
        for (var i = 0; i < array.length(); i++) {
            var item = array.get(i);
            String value = null;
            if (item instanceof String) {
                value = (String) item;
            } else if (item instanceof JSONObject) {
                var o = (JSONObject) item;
                for (var field : new String[]{"url", "domain", "host", "instance"}) {
                    if (o.has(field)) {
                        value = o.getString(field);
                        break;
                    }
                }
            }
            if (value != null) {
                value = InstanceFormat.cleanInstance(value);
                if (!value.isEmpty()) set.add(value);
            }
        }
        return new ArrayList<>(set);
    }
}
