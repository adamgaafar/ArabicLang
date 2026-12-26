package alang;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** قراءة وكتابة CSV و JSON. */
public final class Data {
    private Data() {}

    // ---------------- CSV ----------------

    /** يقرأ نص CSV (أول سطر للعناوين) ويحوّل الأرقام تلقائياً. */
    public static Table parseCsv(String text, char sep) {
        if (text.startsWith("\uFEFF")) text = text.substring(1);
        if (sep == 0) sep = detectSep(text);
        List<List<String>> records = new ArrayList<>();
        List<String> cur = new ArrayList<>();
        StringBuilder f = new StringBuilder();
        boolean quoted = false, any = false;
        int i = 0, n = text.length();
        while (i < n) {
            char c = text.charAt(i);
            if (quoted) {
                if (c == '"') {
                    if (i + 1 < n && text.charAt(i + 1) == '"') { f.append('"'); i += 2; continue; }
                    quoted = false; i++; continue;
                }
                f.append(c); i++; continue;
            }
            if (c == '"' && f.length() == 0) { quoted = true; any = true; i++; continue; }
            if (c == sep) { cur.add(f.toString()); f.setLength(0); any = true; i++; continue; }
            if (c == '\r') { i++; continue; }
            if (c == '\n') {
                cur.add(f.toString()); f.setLength(0);
                if (!(cur.size() == 1 && cur.get(0).isEmpty())) records.add(cur);
                cur = new ArrayList<>(); any = false; i++; continue;
            }
            f.append(c); any = true; i++;
        }
        if (any || f.length() > 0 || !cur.isEmpty()) { cur.add(f.toString()); if (!(cur.size() == 1 && cur.get(0).isEmpty())) records.add(cur); }
        Table t = new Table();
        if (records.isEmpty()) return t;
        List<String> header = records.get(0);
        for (int k = 0; k < header.size(); k++) {
            String h = header.get(k).trim();
            if (h.isEmpty()) h = "عمود" + (k + 1);
            String base = h; int dup = 2;
            while (t.cols.contains(h)) h = base + "_" + (dup++);
            t.addColumn(h);
        }
        for (int r = 1; r < records.size(); r++) {
            List<String> rec = records.get(r);
            Map<String, Object> row = new LinkedHashMap<>();
            for (int k = 0; k < t.cols.size(); k++) row.put(t.cols.get(k), k < rec.size() ? autoType(rec.get(k)) : null);
            t.rows.add(row);
        }
        return t;
    }

    private static char detectSep(String text) {
        int end = text.indexOf('\n');
        String first = end < 0 ? text : text.substring(0, end);
        int commas = 0, semis = 0, tabs = 0, arabic = 0;
        for (char c : first.toCharArray()) {
            if (c == ',') commas++; else if (c == ';') semis++; else if (c == '\t') tabs++; else if (c == '،') arabic++;
        }
        if (tabs > commas && tabs > semis) return '\t';
        if (semis > commas) return ';';
        if (arabic > commas) return '،';
        return ',';
    }

    /** يحوّل النص إلى رقم إن أمكن (يدعم الأرقام العربية ٠١٢٣). */
    public static Object autoType(String s) {
        String t = s.trim();
        if (t.isEmpty()) return null;
        String a = Text.asciiDigits(t);
        if (a.matches("[-+]?\\d+")) {
            if (a.length() > 1 && (a.startsWith("0") || a.startsWith("-0") || a.startsWith("+0"))) return t;
            try { return Long.parseLong(a.startsWith("+") ? a.substring(1) : a); } catch (NumberFormatException e) { return t; }
        }
        if (a.matches("[-+]?(\\d+\\.\\d*|\\.\\d+)([eE][-+]?\\d+)?")) return Ops.num(Double.parseDouble(a));
        if (a.matches("[-+]?\\d{1,3}(,\\d{3})+(\\.\\d+)?")) return Ops.num(Double.parseDouble(a.replace(",", "")));
        return t;
    }

    public static Object parseNumber(String s) {
        String a = Text.asciiDigits(s.trim());
        try {
            if (a.matches("[-+]?\\d+")) return Long.parseLong(a.startsWith("+") ? a.substring(1) : a);
            return Ops.num(Double.parseDouble(a));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static String toCsv(Table t) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < t.cols.size(); i++) { if (i > 0) b.append(','); b.append(csvField(t.cols.get(i))); }
        b.append("\r\n");
        for (Map<String, Object> r : t.rows) {
            for (int i = 0; i < t.cols.size(); i++) {
                if (i > 0) b.append(',');
                Object v = r.get(t.cols.get(i));
                b.append(v == null ? "" : csvField(Ops.str(v)));
            }
            b.append("\r\n");
        }
        return b.toString();
    }

    private static String csvField(String s) {
        if (s.indexOf(',') >= 0 || s.indexOf('"') >= 0 || s.indexOf('\n') >= 0 || s.indexOf('\r') >= 0 || s.startsWith(" ") || s.endsWith(" "))
            return "\"" + s.replace("\"", "\"\"") + "\"";
        return s;
    }

    // ---------------- JSON ----------------

    public static Object parseJson(String s) {
        J j = new J(s.startsWith("\uFEFF") ? s.substring(1) : s);
        j.ws();
        Object v = j.value();
        j.ws();
        if (j.i < j.s.length()) throw j.err("محتوى زائد بعد نهاية JSON");
        return v;
    }

    private static final class J {
        final String s; int i = 0;
        J(String s) { this.s = s; }
        AlangError err(String m) {
            int line = 1;
            for (int k = 0; k < Math.min(i, s.length()); k++) if (s.charAt(k) == '\n') line++;
            return new AlangError("JSON غير صالح (السطر " + line + "): " + m);
        }
        void ws() { while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++; }
        Object value() {
            if (i >= s.length()) throw err("انتهى النص بشكل غير متوقع");
            char c = s.charAt(i);
            if (c == '{') {
                i++; Map<Object, Object> m = new LinkedHashMap<>(); ws();
                if (i < s.length() && s.charAt(i) == '}') { i++; return m; }
                while (true) {
                    ws(); if (i >= s.length() || s.charAt(i) != '"') throw err("توقعت مفتاحاً بين علامتي تنصيص");
                    String k = string(); ws();
                    if (i >= s.length() || s.charAt(i) != ':') throw err("توقعت «:»");
                    i++; ws(); m.put(k, value()); ws();
                    if (i < s.length() && s.charAt(i) == ',') { i++; continue; }
                    if (i < s.length() && s.charAt(i) == '}') { i++; return m; }
                    throw err("توقعت «,» أو «}»");
                }
            }
            if (c == '[') {
                i++; List<Object> l = new ArrayList<>(); ws();
                if (i < s.length() && s.charAt(i) == ']') { i++; return l; }
                while (true) {
                    ws(); l.add(value()); ws();
                    if (i < s.length() && s.charAt(i) == ',') { i++; continue; }
                    if (i < s.length() && s.charAt(i) == ']') { i++; return l; }
                    throw err("توقعت «,» أو «]»");
                }
            }
            if (c == '"') return string();
            if (s.startsWith("true", i)) { i += 4; return true; }
            if (s.startsWith("false", i)) { i += 5; return false; }
            if (s.startsWith("null", i)) { i += 4; return null; }
            int st = i;
            while (i < s.length() && "+-0123456789.eE".indexOf(s.charAt(i)) >= 0) i++;
            if (st == i) throw err("قيمة غير متوقعة '" + c + "'");
            String num = s.substring(st, i);
            try {
                if (num.matches("-?\\d+")) return Long.parseLong(num);
                return Ops.num(Double.parseDouble(num));
            } catch (NumberFormatException e) { throw err("رقم غير صالح: " + num); }
        }
        String string() {
            i++;
            StringBuilder b = new StringBuilder();
            while (true) {
                if (i >= s.length()) throw err("نص لم يُغلق");
                char c = s.charAt(i++);
                if (c == '"') return b.toString();
                if (c == '\\') {
                    char e = s.charAt(i++);
                    switch (e) {
                        case 'n': b.append('\n'); break;
                        case 't': b.append('\t'); break;
                        case 'r': b.append('\r'); break;
                        case 'b': b.append('\b'); break;
                        case 'f': b.append('\f'); break;
                        case 'u': b.append((char) Integer.parseInt(s.substring(i, i + 4), 16)); i += 4; break;
                        default: b.append(e);
                    }
                } else b.append(c);
            }
        }
    }

    public static String toJson(Object v, boolean pretty) {
        StringBuilder b = new StringBuilder();
        json(b, v, pretty ? 0 : -1);
        return b.toString();
    }

    @SuppressWarnings("unchecked")
    private static void json(StringBuilder b, Object v, int ind) {
        if (v == null) { b.append("null"); return; }
        if (v instanceof Boolean) { b.append(v); return; }
        if (Ops.isNum(v)) {
            if (v instanceof Double && (((Double) v).isNaN() || ((Double) v).isInfinite())) { b.append("null"); return; }
            b.append(Ops.fmtNum(v)); return;
        }
        if (v instanceof String) { str(b, (String) v); return; }
        if (v instanceof Table) v = ((Table) v).toList();
        if (v instanceof List) {
            List<Object> l = (List<Object>) v;
            if (l.isEmpty()) { b.append("[]"); return; }
            b.append('[');
            for (int k = 0; k < l.size(); k++) {
                if (k > 0) b.append(',');
                nl(b, ind + 1);
                json(b, l.get(k), ind < 0 ? -1 : ind + 1);
            }
            nl(b, ind); b.append(']');
            return;
        }
        if (v instanceof Map) {
            Map<Object, Object> m = (Map<Object, Object>) v;
            if (m.isEmpty()) { b.append("{}"); return; }
            b.append('{');
            int k = 0;
            for (Map.Entry<Object, Object> e : m.entrySet()) {
                if (k++ > 0) b.append(',');
                nl(b, ind + 1);
                str(b, Ops.str(e.getKey()));
                b.append(ind < 0 ? ":" : ": ");
                json(b, e.getValue(), ind < 0 ? -1 : ind + 1);
            }
            nl(b, ind); b.append('}');
            return;
        }
        str(b, Ops.str(v));
    }

    private static void nl(StringBuilder b, int ind) {
        if (ind < 0) return;
        b.append('\n');
        for (int k = 0; k < ind; k++) b.append("  ");
    }

    private static void str(StringBuilder b, String s) {
        b.append('"');
        for (int k = 0; k < s.length(); k++) {
            char c = s.charAt(k);
            switch (c) {
                case '"': b.append("\\\""); break;
                case '\\': b.append("\\\\"); break;
                case '\n': b.append("\\n"); break;
                case '\r': b.append("\\r"); break;
                case '\t': b.append("\\t"); break;
                default:
                    if (c < 0x20) b.append(String.format("\\u%04x", (int) c)); else b.append(c);
            }
        }
        b.append('"');
    }
}
