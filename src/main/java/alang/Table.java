package alang;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** الجدول: أعمدة مسمّاة وصفوف. قلب لغة ألف. */
public final class Table {
    public final List<String> cols = new ArrayList<>();
    public final List<Map<String, Object>> rows = new ArrayList<>();
    private Map<String, String> normCols;

    public Table() {}

    public Table(List<String> cols) { for (String c : cols) addColumn(c); }

    public void addColumn(String c) {
        if (!cols.contains(c)) { cols.add(c); normCols = null; }
    }

    /** يبحث عن اسم العمود الحقيقي حتى لو كُتب بدون همزة أو تشكيل. */
    public String resolve(String name) {
        if (cols.contains(name)) return name;
        if (normCols == null) {
            normCols = new HashMap<>();
            for (String c : cols) normCols.put(Text.norm(c), c);
        }
        return normCols.get(Text.norm(name));
    }

    public void addRow(Map<String, Object> row) {
        Map<String, Object> r = new LinkedHashMap<>();
        for (String c : cols) r.put(c, null);
        for (Map.Entry<String, Object> e : row.entrySet()) {
            String c = resolve(e.getKey());
            if (c == null) { c = e.getKey(); addColumn(c); for (Map<String, Object> old : rows) old.put(c, null); }
            r.put(c, e.getValue());
        }
        rows.add(r);
    }

    public int size() { return rows.size(); }

    public List<Object> column(String name) {
        String c = resolve(name);
        if (c == null) throw new AlangError("الجدول لا يحتوي على العمود \"" + name + "\". الأعمدة المتاحة: " + String.join("، ", cols));
        List<Object> out = new ArrayList<>();
        for (Map<String, Object> r : rows) out.add(r.get(c));
        return out;
    }

    public Table copy() {
        Table t = new Table(cols);
        for (Map<String, Object> r : rows) t.rows.add(new LinkedHashMap<>(r));
        return t;
    }

    /** يحوّل أي قيمة مناسبة إلى جدول: قائمة قواميس، قاموس، أو قائمة قيم. */
    @SuppressWarnings("unchecked")
    public static Table from(Object v) {
        if (v instanceof Table) return (Table) v;
        if (v instanceof Map) {
            Table t = new Table();
            t.addRow(stringKeys((Map<Object, Object>) v));
            return t;
        }
        if (v instanceof List) {
            List<Object> l = (List<Object>) v;
            Table t = new Table();
            boolean allMaps = true;
            for (Object o : l) if (!(o instanceof Map)) { allMaps = false; break; }
            if (allMaps) {
                for (Object o : l) t.addRow(stringKeys((Map<Object, Object>) o));
            } else {
                t.addColumn("القيمة");
                for (Object o : l) { Map<String, Object> r = new LinkedHashMap<>(); r.put("القيمة", o); t.rows.add(r); }
            }
            return t;
        }
        throw new AlangError("لا يمكن تحويل " + Ops.typeName(v) + " إلى جدول. استخدم قائمة من القواميس مثل [{\"الاسم\": \"علي\"}]");
    }

    static Map<String, Object> stringKeys(Map<Object, Object> m) {
        Map<String, Object> r = new LinkedHashMap<>();
        for (Map.Entry<Object, Object> e : m.entrySet()) r.put(Ops.str(e.getKey()), e.getValue());
        return r;
    }

    /** قائمة الصفوف كقواميس (نسخ). */
    public List<Object> toList() {
        List<Object> l = new ArrayList<>();
        for (Map<String, Object> r : rows) l.add(new LinkedHashMap<Object, Object>(r));
        return l;
    }
}
