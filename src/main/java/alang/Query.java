package alang;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import alang.Node.*;

/** محرك الاستعلامات: اختر، أضف، حدث، احذف. */
public final class Query {
    private Query() {}

    /** الدوال التجميعية (بالصيغة الموحّدة). */
    public static final Set<String> AGGREGATES = new HashSet<>(Arrays.asList(
            "عدد", "مجموع", "متوسط", "اكبر", "اصغر", "عدد_مميز", "تجميع", "اول", "اخر", "وسيط", "انحراف"));

    private static final class Ctx {
        final Env.RowEnv env; final Map<String, Object> out;
        Ctx(Env.RowEnv e, Map<String, Object> o) { env = e; out = o; }
    }

    public static Table select(Interp in, Env env, Select q) {
        // ١) المصدر
        List<Map<String, Object>> rows;
        List<String> starCols = new ArrayList<>();
        Set<String> aliases = new HashSet<>();
        List<String> allKeys = new ArrayList<>();
        if (q.source == null) {
            rows = new ArrayList<>();
            rows.add(new LinkedHashMap<String, Object>());
        } else {
            Table t = sourceTable(in, env, q.source);
            rows = t.rows;
            starCols.addAll(t.cols);
            allKeys.addAll(t.cols);
            if (q.alias != null) aliases.add(q.alias);
            // ٢) الربط
            String leftAlias = q.alias;
            for (int ji = 0; ji < q.joins.size(); ji++) {
                Join j = q.joins.get(ji);
                Table rt = sourceTable(in, env, j.source);
                if (j.alias != null) aliases.add(j.alias);
                if (ji == 0 && leftAlias != null) {
                    List<Map<String, Object>> qualified = new ArrayList<>(rows.size());
                    for (Map<String, Object> r : rows) {
                        Map<String, Object> m = new LinkedHashMap<>(r);
                        for (String c : t.cols) m.put(leftAlias + "." + c, r.get(c));
                        qualified.add(m);
                    }
                    rows = qualified;
                    for (String c : t.cols) allKeys.add(leftAlias + "." + c);
                }
                for (String c : rt.cols) {
                    if (starCols.contains(c)) starCols.add(j.alias + "." + c); else starCols.add(c);
                    if (!allKeys.contains(c)) allKeys.add(c);
                    allKeys.add(j.alias + "." + c);
                }
                Map<String, String> norm = Env.normMap(allKeys);
                List<Map<String, Object>> joined = new ArrayList<>();
                for (Map<String, Object> l : rows) {
                    boolean matched = false;
                    for (Map<String, Object> r : rt.rows) {
                        in.checkStop();
                        Map<String, Object> m = merge(l, r, rt.cols, j.alias);
                        if (Ops.truthy(j.cond.eval(in, new Env.RowEnv(env, m, norm, aliases)))) { joined.add(m); matched = true; }
                    }
                    if (!matched && j.left) {
                        Map<String, Object> empty = new LinkedHashMap<>();
                        for (String c : rt.cols) empty.put(c, null);
                        joined.add(merge(l, empty, rt.cols, j.alias));
                    }
                }
                rows = joined;
            }
        }
        Map<String, String> norm = Env.normMap(allKeys);

        // ٣) حيث
        if (q.where != null) {
            List<Map<String, Object>> kept = new ArrayList<>();
            for (Map<String, Object> r : rows) {
                in.checkStop();
                if (Ops.truthy(q.where.eval(in, new Env.RowEnv(env, r, norm, aliases)))) kept.add(r);
            }
            rows = kept;
        }

        // ٤) التجميع
        List<Env.RowEnv> envs = new ArrayList<>();
        boolean grouped = !q.groupBy.isEmpty() || q.hasAgg;
        if (grouped) {
            Map<String, List<Map<String, Object>>> groups = new LinkedHashMap<>();
            if (q.groupBy.isEmpty()) groups.put("", rows);
            else for (Map<String, Object> r : rows) {
                Env.RowEnv re = new Env.RowEnv(env, r, norm, aliases);
                List<Object> key = new ArrayList<>();
                for (Expr g : q.groupBy) key.add(g.eval(in, re));
                String k = Ops.repr(key);
                List<Map<String, Object>> list = groups.get(k);
                if (list == null) { list = new ArrayList<>(); groups.put(k, list); }
                list.add(r);
            }
            for (List<Map<String, Object>> g : groups.values()) {
                Map<String, Object> first = g.isEmpty() ? new LinkedHashMap<String, Object>() : g.get(0);
                envs.add(new Env.GroupEnv(env, first, g, norm, aliases));
            }
        } else {
            for (Map<String, Object> r : rows) envs.add(new Env.RowEnv(env, r, norm, aliases));
        }

        // ٥) الأعمدة الناتجة
        List<String> outCols = new ArrayList<>();
        if (q.star) outCols.addAll(starCols);
        List<String> itemNames = new ArrayList<>();
        for (int i = 0; i < q.items.size(); i++) {
            String n = q.names.get(i);
            if (n == null) n = columnName(q.items.get(i), i);
            String base = n; int k = 2;
            while (outCols.contains(n)) n = base + "_" + (k++);
            outCols.add(n);
            itemNames.add(n);
        }

        List<Ctx> results = new ArrayList<>();
        for (Env.RowEnv re : envs) {
            in.checkStop();
            Map<String, Object> out = new LinkedHashMap<>();
            if (q.star) for (String c : starCols) out.put(c, re.row.get(c));
            for (int i = 0; i < q.items.size(); i++) out.put(itemNames.get(i), q.items.get(i).eval(in, re));
            Ctx c = new Ctx(re, out);
            if (q.having != null && !Ops.truthy(q.having.eval(in, outEnv(c)))) continue;
            results.add(c);
        }

        // ٦) مميز
        if (q.distinct) {
            Set<String> seen = new LinkedHashSet<>();
            List<Ctx> uniq = new ArrayList<>();
            for (Ctx c : results) if (seen.add(Ops.repr(new ArrayList<>(c.out.values())))) uniq.add(c);
            results = uniq;
        }

        // ٧) الترتيب
        if (!q.orderBy.isEmpty()) {
            final List<Object[]> keyed = new ArrayList<>();
            for (Ctx c : results) {
                Env oe = outEnv(c);
                Object[] k = new Object[q.orderBy.size() + 1];
                for (int i = 0; i < q.orderBy.size(); i++) k[i] = q.orderBy.get(i).eval(in, oe);
                k[k.length - 1] = c;
                keyed.add(k);
            }
            final List<Boolean> desc = q.desc;
            Collections.sort(keyed, (a, b) -> {
                for (int i = 0; i < desc.size(); i++) {
                    int r = Ops.cmp(a[i], b[i]);
                    if (r != 0) return desc.get(i) ? -r : r;
                }
                return 0;
            });
            results = new ArrayList<>();
            for (Object[] k : keyed) results.add((Ctx) k[k.length - 1]);
        }

        // ٨) تخطى وحد
        int from = 0, to = results.size();
        if (q.offset != null) from = (int) Math.min(to, Math.max(0, Ops.lng(q.offset.eval(in, env), "قيمة «تخطى»")));
        if (q.limit != null) to = (int) Math.min(to, from + Math.max(0, Ops.lng(q.limit.eval(in, env), "قيمة «حد»")));

        Table result = new Table(outCols);
        for (int i = from; i < to; i++) result.rows.add(results.get(i).out);
        return result;
    }

    private static Env outEnv(Ctx c) {
        return new Env.RowEnv(c.env, c.out, Env.normMap(c.out.keySet()), null);
    }

    private static Map<String, Object> merge(Map<String, Object> l, Map<String, Object> r, List<String> rcols, String alias) {
        Map<String, Object> m = new LinkedHashMap<>(l);
        for (String c : rcols) {
            Object v = r.get(c);
            if (!m.containsKey(c)) m.put(c, v);
            m.put(alias + "." + c, v);
        }
        return m;
    }

    private static Table sourceTable(Interp in, Env env, Expr src) {
        Object v = src.eval(in, env);
        if (v == null) throw new AlangError("مصدر الاستعلام «" + src.text + "» فارغ");
        try { return Table.from(v); } catch (AlangError e) { throw new AlangError("مصدر الاستعلام «" + src.text + "» ليس جدولاً: " + e.getMessage()); }
    }

    static String columnName(Expr e, int i) {
        if (e instanceof Ident) return ((Ident) e).name;
        if (e instanceof Member) return ((Member) e).name;
        String t = e.text;
        if (t != null && !t.isEmpty() && t.length() <= 40) return t;
        return "عمود" + (i + 1);
    }

    // ---------------- الدوال التجميعية ----------------

    static Object aggregate(Interp in, Env.GroupEnv g, String name, List<Expr> args) {
        List<Object> vals = new ArrayList<>();
        if (args.isEmpty()) {
            if (name.equals("عدد")) return (long) g.rows.size();
            throw new AlangError("الدالة التجميعية «" + name + "» تحتاج اسم عمود، مثل: " + name + "(الدرجة)");
        }
        Expr a = args.get(0);
        Env parent = g.parent;
        for (Map<String, Object> r : g.rows) {
            Object v = a.eval(in, new Env.RowEnv(parent, r, g.norm, g.aliases));
            vals.add(v);
        }
        return aggregateValues(name, vals, args.size() > 1 ? args.get(1).eval(in, g) : null);
    }

    static Object aggregateValues(String name, List<Object> vals, Object extra) {
        List<Object> nn = new ArrayList<>();
        for (Object v : vals) if (v != null) nn.add(v);
        switch (name) {
            case "عدد": return (long) nn.size();
            case "عدد_مميز": {
                Set<String> s = new HashSet<>();
                for (Object v : nn) s.add(Ops.repr(v));
                return (long) s.size();
            }
            case "مجموع": {
                Object sum = 0L;
                for (Object v : nn) { Ops.dbl(v, "قيم «مجموع»"); sum = Ops.add(sum, v); }
                return sum;
            }
            case "متوسط": {
                if (nn.isEmpty()) return null;
                double s = 0;
                for (Object v : nn) s += Ops.dbl(v, "قيم «متوسط»");
                return Ops.num(s / nn.size());
            }
            case "اكبر": case "اصغر": {
                Object best = null;
                for (Object v : nn) {
                    if (best == null) best = v;
                    else { int c = Ops.cmp(v, best); if (name.equals("اكبر") ? c > 0 : c < 0) best = v; }
                }
                return best;
            }
            case "تجميع": return new ArrayList<>(vals);
            case "اول": return vals.isEmpty() ? null : vals.get(0);
            case "اخر": return vals.isEmpty() ? null : vals.get(vals.size() - 1);
            case "وسيط": {
                if (nn.isEmpty()) return null;
                List<Double> d = new ArrayList<>();
                for (Object v : nn) d.add(Ops.dbl(v, "قيم «وسيط»"));
                Collections.sort(d);
                int n = d.size();
                return Ops.num(n % 2 == 1 ? d.get(n / 2) : (d.get(n / 2 - 1) + d.get(n / 2)) / 2);
            }
            case "انحراف": {
                if (nn.size() < 2) return null;
                double s = 0, s2 = 0;
                for (Object v : nn) { double x = Ops.dbl(v, "قيم «انحراف»"); s += x; s2 += x * x; }
                int n = nn.size();
                double mean = s / n;
                return Ops.num(Math.sqrt(Math.max(0, (s2 - n * mean * mean) / (n - 1))));
            }
            default: throw new AlangError("دالة تجميعية غير معروفة: " + name);
        }
    }

    // ---------------- أضف / حدث / احذف ----------------

    private static Table targetTable(Interp in, Env env, Expr e, String verb) {
        Object v = e.eval(in, env);
        if (v instanceof Table) return (Table) v;
        throw new AlangError("«" + verb + "» تعمل على الجداول، لكن «" + e.text + "» " + Ops.typeName(v));
    }

    @SuppressWarnings("unchecked")
    static void insert(Interp in, Env env, Insert s) {
        Object target = s.table.eval(in, env);
        Object v = s.value.eval(in, env);
        if (target instanceof List) {
            ((List<Object>) target).add(v);
            return;
        }
        if (!(target instanceof Table)) throw new AlangError("«أضف إلى» تعمل على الجداول والقوائم، لكن «" + s.table.text + "» " + Ops.typeName(target));
        Table t = (Table) target;
        if (v instanceof Map) { t.addRow(Table.stringKeys((Map<Object, Object>) v)); return; }
        if (v instanceof Table) { for (Map<String, Object> r : ((Table) v).rows) t.addRow(r); return; }
        if (v instanceof List) {
            List<Object> l = (List<Object>) v;
            boolean maps = !l.isEmpty();
            for (Object o : l) if (!(o instanceof Map)) { maps = false; break; }
            if (maps) { for (Object o : l) t.addRow(Table.stringKeys((Map<Object, Object>) o)); return; }
            if (l.size() > t.cols.size()) throw new AlangError("عدد القيم (" + l.size() + ") أكبر من عدد أعمدة الجدول (" + t.cols.size() + ")");
            Map<String, Object> r = new LinkedHashMap<>();
            for (int i = 0; i < l.size(); i++) r.put(t.cols.get(i), l.get(i));
            t.addRow(r);
            return;
        }
        throw new AlangError("لإضافة صف اكتب قاموساً مثل {\"الاسم\": \"سارة\"} أو قائمة قيم مثل [\"سارة\"، ٩٥]");
    }

    static void update(Interp in, Env env, Update s) {
        Table t = targetTable(in, env, s.table, "حدث");
        Map<String, String> norm = Env.normMap(t.cols);
        List<String> cols = new ArrayList<>();
        for (String c : s.cols) { String r = t.resolve(c); if (r == null) { t.addColumn(c); for (Map<String, Object> row : t.rows) row.put(c, null); r = c; norm = Env.normMap(t.cols); } cols.add(r); }
        long n = 0;
        for (Map<String, Object> row : t.rows) {
            in.checkStop();
            Env.RowEnv re = new Env.RowEnv(env, row, norm, null);
            if (s.where != null && !Ops.truthy(s.where.eval(in, re))) continue;
            Object[] vals = new Object[cols.size()];
            for (int i = 0; i < cols.size(); i++) vals[i] = s.values.get(i).eval(in, re);
            for (int i = 0; i < cols.size(); i++) row.put(cols.get(i), vals[i]);
            n++;
        }
        in.affected = n;
    }

    static void delete(Interp in, Env env, Delete s) {
        Object target = s.table.eval(in, env);
        if (!(target instanceof Table)) throw new AlangError("«احذف من» تعمل على الجداول، لكن «" + s.table.text + "» " + Ops.typeName(target));
        Table t = (Table) target;
        Map<String, String> norm = Env.normMap(t.cols);
        long n = 0;
        List<Map<String, Object>> kept = new ArrayList<>();
        for (Map<String, Object> row : t.rows) {
            if (s.where == null || Ops.truthy(s.where.eval(in, new Env.RowEnv(env, row, norm, null)))) n++;
            else kept.add(row);
        }
        t.rows.clear();
        t.rows.addAll(kept);
        in.affected = n;
    }
}
