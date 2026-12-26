package alang;

import java.math.BigDecimal;
import java.math.MathContext;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** العمليات على القيم: الحساب، المقارنة، التحويل إلى نص. */
public final class Ops {
    private Ops() {}

    private static final Collator AR = Collator.getInstance(new Locale("ar"));
    static { AR.setStrength(Collator.TERTIARY); }

    // ---------- الأنواع ----------

    public static String typeName(Object v) {
        if (v == null) return "فارغ";
        if (v instanceof Boolean) return "منطقي";
        if (v instanceof Long || v instanceof Double) return "رقم";
        if (v instanceof String) return "نص";
        if (v instanceof List) return "قائمة";
        if (v instanceof Map) return "قاموس";
        if (v instanceof Table) return "جدول";
        if (v instanceof Callable) return "دالة";
        return "قيمة";
    }

    public static boolean truthy(Object v) {
        if (v == null) return false;
        if (v instanceof Boolean) return (Boolean) v;
        if (v instanceof Long) return (Long) v != 0;
        if (v instanceof Double) return (Double) v != 0;
        if (v instanceof String) return !((String) v).isEmpty();
        if (v instanceof Collection) return !((Collection<?>) v).isEmpty();
        if (v instanceof Map) return !((Map<?, ?>) v).isEmpty();
        if (v instanceof Table) return ((Table) v).size() > 0;
        return true;
    }

    public static boolean isNum(Object v) { return v instanceof Long || v instanceof Double; }

    public static double dbl(Object v, String what) {
        if (v instanceof Long) return (Long) v;
        if (v instanceof Double) return (Double) v;
        throw new AlangError(what + " يجب أن يكون رقماً، لكنه " + typeName(v) + (v instanceof String ? " (\"" + v + "\")" : ""));
    }

    public static long lng(Object v, String what) {
        if (v instanceof Long) return (Long) v;
        if (v instanceof Double) {
            double d = (Double) v;
            if (d == Math.rint(d)) return (long) d;
            throw new AlangError(what + " يجب أن يكون عدداً صحيحاً، لكنه " + str(v));
        }
        throw new AlangError(what + " يجب أن يكون رقماً صحيحاً، لكنه " + typeName(v));
    }

    /** يبسّط الرقم: 3.0 يصبح 3. */
    public static Object num(double d) {
        if (d == Math.rint(d) && !Double.isInfinite(d) && Math.abs(d) < 9.0e15) return (long) d;
        return d;
    }

    // ---------- النص ----------

    public static String fmtNum(Object v) {
        if (v instanceof Long) return v.toString();
        double d = (Double) v;
        if (Double.isNaN(d)) return "ليس_رقماً";
        if (Double.isInfinite(d)) return d > 0 ? "∞" : "-∞";
        if (d == Math.rint(d) && Math.abs(d) < 1e15) return Long.toString((long) d);
        String s = new BigDecimal(d).round(new MathContext(12)).stripTrailingZeros().toPlainString();
        if (s.length() > 20) s = new BigDecimal(d).round(new MathContext(12)).stripTrailingZeros().toString();
        return s;
    }

    /** النص كما يظهر عند الطباعة. */
    public static String str(Object v) {
        if (v instanceof String) return (String) v;
        return repr(v, new IdentityHashMap<Object, Boolean>());
    }

    /** النص بصيغة الشفرة (النصوص بين علامات تنصيص). */
    public static String repr(Object v) { return repr(v, new IdentityHashMap<Object, Boolean>()); }

    @SuppressWarnings("unchecked")
    private static String repr(Object v, IdentityHashMap<Object, Boolean> seen) {
        if (v == null) return "فارغ";
        if (v instanceof Boolean) return (Boolean) v ? "صح" : "خطأ";
        if (v instanceof Long || v instanceof Double) return fmtNum(v);
        if (v instanceof String) return "\"" + ((String) v).replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\"";
        if (seen.containsKey(v)) return "...";
        if (v instanceof List) {
            seen.put(v, true);
            StringBuilder b = new StringBuilder("[");
            boolean first = true;
            for (Object o : (List<Object>) v) { if (!first) b.append("، "); first = false; b.append(repr(o, seen)); }
            seen.remove(v);
            return b.append("]").toString();
        }
        if (v instanceof Map) {
            seen.put(v, true);
            StringBuilder b = new StringBuilder("{");
            boolean first = true;
            for (Map.Entry<Object, Object> e : ((Map<Object, Object>) v).entrySet()) {
                if (!first) b.append("، "); first = false;
                b.append(repr(e.getKey(), seen)).append(": ").append(repr(e.getValue(), seen));
            }
            seen.remove(v);
            return b.append("}").toString();
        }
        if (v instanceof Table) {
            Table t = (Table) v;
            return "<جدول: " + Text.count(t.size(), "صف واحد", "صفان", "صفوف", "صفاً") + "، الأعمدة: " + String.join("، ", t.cols) + ">";
        }
        if (v instanceof Callable) return "<دالة " + ((Callable) v).name() + ">";
        return String.valueOf(v);
    }

    // ---------- المساواة والمقارنة ----------

    @SuppressWarnings("unchecked")
    public static boolean eq(Object a, Object b) {
        if (a == b) return true;
        if (a == null || b == null) return false;
        if (isNum(a) && isNum(b)) {
            if (a instanceof Long && b instanceof Long) return ((Long) a).longValue() == ((Long) b).longValue();
            return dbl(a, "") == dbl(b, "");
        }
        if (a instanceof List && b instanceof List) {
            List<Object> x = (List<Object>) a, y = (List<Object>) b;
            if (x.size() != y.size()) return false;
            for (int i = 0; i < x.size(); i++) if (!eq(x.get(i), y.get(i))) return false;
            return true;
        }
        if (a instanceof Map && b instanceof Map) {
            Map<Object, Object> x = (Map<Object, Object>) a, y = (Map<Object, Object>) b;
            if (x.size() != y.size()) return false;
            for (Map.Entry<Object, Object> e : x.entrySet()) {
                if (!y.containsKey(e.getKey()) || !eq(e.getValue(), y.get(e.getKey()))) return false;
            }
            return true;
        }
        return a.equals(b);
    }

    /** ترتيب القيم: الفارغ أولاً، ثم الأرقام، ثم النصوص (ترتيب أبجدي عربي). */
    @SuppressWarnings("unchecked")
    public static int cmp(Object a, Object b) {
        if (a == b) return 0;
        if (a == null) return -1;
        if (b == null) return 1;
        if (isNum(a) && isNum(b)) {
            if (a instanceof Long && b instanceof Long) return Long.compare((Long) a, (Long) b);
            return Double.compare(dbl(a, ""), dbl(b, ""));
        }
        if (a instanceof String && b instanceof String) return AR.compare(a, b);
        if (a instanceof Boolean && b instanceof Boolean) return Boolean.compare((Boolean) a, (Boolean) b);
        if (a instanceof List && b instanceof List) {
            List<Object> x = (List<Object>) a, y = (List<Object>) b;
            for (int i = 0; i < Math.min(x.size(), y.size()); i++) { int c = cmp(x.get(i), y.get(i)); if (c != 0) return c; }
            return Integer.compare(x.size(), y.size());
        }
        int ra = rank(a), rb = rank(b);
        if (ra != rb) return Integer.compare(ra, rb);
        throw new AlangError("لا يمكن مقارنة " + typeName(a) + " مع " + typeName(b));
    }

    private static int rank(Object v) {
        if (v instanceof Boolean) return 1;
        if (isNum(v)) return 2;
        if (v instanceof String) return 3;
        if (v instanceof List) return 4;
        if (v instanceof Map) return 5;
        return 6;
    }

    /** مقارنة صارمة لعمليات < > (لا تقارن أنواعاً مختلفة). */
    public static int order(Object a, Object b, String op) {
        if ((isNum(a) && isNum(b)) || (a instanceof String && b instanceof String) || (a instanceof List && b instanceof List)) return cmp(a, b);
        if (a == null || b == null) throw new AlangError("لا يمكن استخدام '" + op + "' مع قيمة فارغة");
        throw new AlangError("لا يمكن مقارنة " + typeName(a) + " مع " + typeName(b) + " باستخدام '" + op + "'");
    }

    // ---------- الحساب ----------

    @SuppressWarnings("unchecked")
    public static Object add(Object a, Object b) {
        if (a instanceof Long && b instanceof Long) {
            long x = (Long) a, y = (Long) b, r = x + y;
            if (((x ^ r) & (y ^ r)) < 0) return (double) x + (double) y;
            return r;
        }
        if (isNum(a) && isNum(b)) return num(dbl(a, "") + dbl(b, ""));
        if (a instanceof String || b instanceof String) return str(a) + str(b);
        if (a instanceof List && b instanceof List) {
            List<Object> r = new ArrayList<>((List<Object>) a); r.addAll((List<Object>) b); return r;
        }
        if (a instanceof Map && b instanceof Map) {
            Map<Object, Object> r = new LinkedHashMap<>((Map<Object, Object>) a); r.putAll((Map<Object, Object>) b); return r;
        }
        throw bad("+", a, b);
    }

    public static Object sub(Object a, Object b) {
        if (a instanceof Long && b instanceof Long) {
            long x = (Long) a, y = (Long) b, r = x - y;
            if (((x ^ y) & (x ^ r)) < 0) return (double) x - (double) y;
            return r;
        }
        if (isNum(a) && isNum(b)) return num(dbl(a, "") - dbl(b, ""));
        throw bad("-", a, b);
    }

    @SuppressWarnings("unchecked")
    public static Object mul(Object a, Object b) {
        if (a instanceof Long && b instanceof Long) {
            long x = (Long) a, y = (Long) b;
            try { return Math.multiplyExact(x, y); } catch (ArithmeticException e) { return (double) x * (double) y; }
        }
        if (isNum(a) && isNum(b)) return num(dbl(a, "") * dbl(b, ""));
        if (a instanceof String && b instanceof Long) return Text.repeat((String) a, (int) (long) (Long) b);
        if (a instanceof Long && b instanceof String) return Text.repeat((String) b, (int) (long) (Long) a);
        if (a instanceof List && b instanceof Long) {
            List<Object> r = new ArrayList<>();
            for (long i = 0; i < (Long) b; i++) r.addAll((List<Object>) a);
            return r;
        }
        throw bad("*", a, b);
    }

    public static Object div(Object a, Object b) {
        if (isNum(a) && isNum(b)) {
            double y = dbl(b, "");
            if (y == 0) throw new AlangError("لا يمكن القسمة على صفر");
            if (a instanceof Long && b instanceof Long && (Long) a % (Long) b == 0) return (Long) a / (Long) b;
            return num(dbl(a, "") / y);
        }
        throw bad("/", a, b);
    }

    public static Object mod(Object a, Object b) {
        if (a instanceof Long && b instanceof Long) {
            if ((Long) b == 0) throw new AlangError("لا يمكن حساب باقي القسمة على صفر");
            return Math.floorMod((Long) a, (Long) b);
        }
        if (isNum(a) && isNum(b)) {
            double y = dbl(b, "");
            if (y == 0) throw new AlangError("لا يمكن حساب باقي القسمة على صفر");
            double x = dbl(a, ""), r = x % y;
            if (r != 0 && ((r < 0) != (y < 0))) r += y;
            return num(r);
        }
        throw bad("%", a, b);
    }

    public static Object pow(Object a, Object b) {
        if (a instanceof Long && b instanceof Long && (Long) b >= 0) {
            long base = (Long) a, e = (Long) b, r = 1;
            boolean overflow = false;
            for (long i = 0; i < e; i++) {
                try { r = Math.multiplyExact(r, base); } catch (ArithmeticException ex) { overflow = true; break; }
            }
            if (!overflow) return r;
        }
        if (isNum(a) && isNum(b)) return num(Math.pow(dbl(a, ""), dbl(b, "")));
        throw bad("^", a, b);
    }

    public static Object neg(Object a) {
        if (a instanceof Long) return -(Long) a;
        if (a instanceof Double) return -(Double) a;
        throw new AlangError("لا يمكن استخدام '-' مع " + typeName(a));
    }

    private static AlangError bad(String op, Object a, Object b) {
        return new AlangError("لا يمكن تطبيق '" + op + "' على " + typeName(a) + " و" + typeName(b));
    }

    // ---------- الاحتواء ----------

    @SuppressWarnings("unchecked")
    public static boolean contains(Object container, Object x) {
        if (container instanceof String) return ((String) container).contains(str(x));
        if (container instanceof List) { for (Object o : (List<Object>) container) if (eq(o, x)) return true; return false; }
        if (container instanceof Map) return ((Map<Object, Object>) container).containsKey(key(x));
        if (container instanceof Table) {
            Table t = (Table) container;
            if (x instanceof String) return t.resolve((String) x) != null;
            for (Map<String, Object> r : t.rows) if (eq(r, x)) return true;
            return false;
        }
        if (container == null) return false;
        throw new AlangError("لا يمكن البحث داخل " + typeName(container));
    }

    /** مفاتيح القواميس: الأرقام الصحيحة تُخزّن كـ Long. */
    public static Object key(Object k) {
        if (k instanceof Double) return num((Double) k);
        return k;
    }

    /** مطابقة نمط مثل SQL LIKE: % لأي نص، _ لحرف واحد. */
    public static boolean like(String s, String pattern) {
        StringBuilder re = new StringBuilder("(?s)(?iu)");
        for (int i = 0; i < pattern.length(); i++) {
            char c = pattern.charAt(i);
            if (c == '%' || c == '٪') re.append(".*");
            else if (c == '_') re.append(".");
            else re.append(java.util.regex.Pattern.quote(String.valueOf(c)));
        }
        return Text.norm(s).matches(Text.norm(re.toString()));
    }

    /** يحوّل أي قيمة قابلة للتكرار إلى قائمة عناصر. */
    @SuppressWarnings("unchecked")
    public static List<Object> iterable(Object v) {
        if (v instanceof List) return (List<Object>) v;
        if (v instanceof Table) { return new ArrayList<Object>(((Table) v).rows); }
        if (v instanceof Map) return new ArrayList<>(((Map<Object, Object>) v).keySet());
        if (v instanceof String) {
            List<Object> l = new ArrayList<>();
            String s = (String) v;
            for (int i = 0; i < s.length(); ) { int cp = s.codePointAt(i); l.add(new String(Character.toChars(cp))); i += Character.charCount(cp); }
            return l;
        }
        if (v instanceof Long) {
            List<Object> l = new ArrayList<>();
            for (long i = 0; i < (Long) v; i++) l.add(i);
            return l;
        }
        throw new AlangError("لا يمكن المرور على " + typeName(v) + " باستخدام «لكل»");
    }

    public static int len(Object v) {
        if (v instanceof String) return ((String) v).codePointCount(0, ((String) v).length());
        if (v instanceof Collection) return ((Collection<?>) v).size();
        if (v instanceof Map) return ((Map<?, ?>) v).size();
        if (v instanceof Table) return ((Table) v).size();
        throw new AlangError("لا يوجد طول لـ " + typeName(v));
    }

    static <T> Iterator<T> it(Iterable<T> i) { return i.iterator(); }
}
