package alang;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** نطاق المتغيرات. */
public class Env {
    public static final Object MISSING = new Object();

    public final Env parent;
    final HashMap<String, Object> vars = new HashMap<>();
    private Set<String> consts;

    public Env(Env parent) { this.parent = parent; }

    /** يبحث في هذا النطاق فقط. */
    Object local(String name) {
        Object v = vars.get(name);
        if (v == null && !vars.containsKey(name)) return MISSING;
        return v;
    }

    public Object lookup(String name) {
        for (Env e = this; e != null; e = e.parent) {
            Object v = e.local(name);
            if (v != MISSING) return v;
        }
        Object b = Builtins.get(name);
        return b != null ? b : MISSING;
    }

    public void define(String name, Object v) {
        if (consts != null && consts.contains(name)) throw new AlangError("لا يمكن إعادة تعريف الثابت \"" + name + "\"");
        vars.put(name, v);
    }

    public void defineConst(String name, Object v) {
        define(name, v);
        if (consts == null) consts = new HashSet<>();
        consts.add(name);
    }

    /** يغيّر قيمة متغير موجود. يرجع false إذا لم يوجد. */
    public boolean assign(String name, Object v) {
        for (Env e = this; e != null; e = e.parent) {
            if (e instanceof RowEnv) continue;
            if (e.vars.containsKey(name)) {
                if (e.consts != null && e.consts.contains(name)) throw new AlangError("لا يمكن تغيير قيمة الثابت \"" + name + "\"");
                e.vars.put(name, v);
                return true;
            }
        }
        return false;
    }

    /** يجد أقرب نطاق غير خاص بالاستعلامات لتعريف المتغيرات فيه. */
    public Env real() {
        Env e = this;
        while (e instanceof RowEnv) e = e.parent;
        return e;
    }

    public GroupEnv group() {
        for (Env e = this; e != null; e = e.parent) if (e instanceof GroupEnv) return (GroupEnv) e;
        return null;
    }

    public RowEnv row() {
        for (Env e = this; e != null; e = e.parent) if (e instanceof RowEnv) return (RowEnv) e;
        return null;
    }

    public Map<String, Object> allVars() { return vars; }

    /** نطاق صف داخل استعلام: أسماء الأعمدة تصبح متغيرات. */
    public static class RowEnv extends Env {
        public final Map<String, Object> row;
        final Map<String, String> norm;
        final Set<String> aliases;

        public RowEnv(Env parent, Map<String, Object> row, Map<String, String> norm, Set<String> aliases) {
            super(parent);
            this.row = row; this.norm = norm; this.aliases = aliases;
        }

        @Override Object local(String name) {
            if (row.containsKey(name)) return row.get(name);
            if (norm != null) {
                String c = norm.get(Text.norm(name));
                if (c != null && row.containsKey(c)) return row.get(c);
            }
            return MISSING;
        }

        /** «الطلاب.الاسم» داخل الاستعلام. */
        Object qualified(String alias, String field) {
            String k = alias + "." + field;
            if (row.containsKey(k)) return row.get(k);
            if (norm != null) {
                String c = norm.get(Text.norm(k));
                if (c != null && row.containsKey(c)) return row.get(c);
            }
            if (aliases != null && (aliases.contains(alias) || aliases.contains(Text.norm(alias)))) {
                Object v = local(field);
                if (v != MISSING) return v;
                return null;
            }
            return MISSING;
        }
    }

    /** نطاق مجموعة صفوف (جمع حسب) لحساب الدوال التجميعية. */
    public static final class GroupEnv extends RowEnv {
        public final List<Map<String, Object>> rows;

        public GroupEnv(Env parent, Map<String, Object> first, List<Map<String, Object>> rows, Map<String, String> norm, Set<String> aliases) {
            super(parent, first, norm, aliases);
            this.rows = rows;
        }
    }

    static Map<String, String> normMap(Iterable<String> cols) {
        Map<String, String> m = new HashMap<>();
        for (String c : cols) { String n = Text.norm(c); if (!m.containsKey(n)) m.put(n, c); }
        return m;
    }
}
