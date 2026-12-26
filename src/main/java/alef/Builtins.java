package alef;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;

import alef.Callable.Builtin;

/** مكتبة ألف القياسية: كل الدوال المدمجة بأسماء عربية. */
public final class Builtins {
    private Builtins() {}

    private static final Map<String, Object> ALL = new HashMap<>();
    private static final Map<String, String> DISPLAY = new TreeMap<>();
    private static final Random RNG = new Random();
    /** الفئة ← أسماء الدوال (لمرجع الاستوديو). */
    private static final Map<String, List<String>> CATEGORIES = new java.util.LinkedHashMap<>();
    private static String cat = "عام";

    /** الدوال مقسّمة حسب الفئة بترتيب التعريف. */
    public static Map<String, List<String>> categories() { return CATEGORIES; }

    private static void addCat(String name) {
        List<String> l = CATEGORIES.get(cat);
        if (l == null) { l = new ArrayList<>(); CATEGORIES.put(cat, l); }
        if (!l.contains(name)) l.add(name);
    }

    public static Object get(String name) {
        Object v = ALL.get(name);
        if (v == null) v = ALL.get(Text.norm(name));
        return v;
    }

    public static Set<String> names() { return DISPLAY.keySet(); }

    /** اسم الدالة ← وصفها (للمساعدة والإكمال التلقائي). */
    public static Map<String, String> docs() { return DISPLAY; }

    private static void reg(String name, int min, int max, String doc, Builtin.Fn fn) {
        Builtin b = new Builtin(name, min, max, doc, fn);
        ALL.put(name, b);
        ALL.put(Text.norm(name), b);
        DISPLAY.put(name, doc);
        addCat(name);
    }

    private static void alias(String alias, String of) {
        Object b = ALL.get(of);
        ALL.put(alias, b);
        ALL.put(Text.norm(alias), b);
    }

    private static void constant(String name, Object v, String doc) {
        ALL.put(name, v);
        ALL.put(Text.norm(name), v);
        DISPLAY.put(name, doc);
        addCat(name);
    }

    // ---------------- أدوات ----------------

    private static String s(List<Object> a, int i) { return Ops.str(a.get(i)); }
    private static double d(List<Object> a, int i, String fn) { return Ops.dbl(a.get(i), "معامل «" + fn + "»"); }
    private static long l(List<Object> a, int i, String fn) { return Ops.lng(a.get(i), "معامل «" + fn + "»"); }
    private static Object opt(List<Object> a, int i) { return i < a.size() ? a.get(i) : null; }

    @SuppressWarnings("unchecked")
    private static List<Object> list(Object v, String fn) {
        if (v instanceof List) return (List<Object>) v;
        if (v instanceof Table) return ((Table) v).toList();
        throw new AlefError("الدالة «" + fn + "» تحتاج قائمة، لكنها استلمت " + Ops.typeName(v));
    }

    @SuppressWarnings("unchecked")
    private static Map<Object, Object> dict(Object v, String fn) {
        if (v instanceof Map) return (Map<Object, Object>) v;
        throw new AlefError("الدالة «" + fn + "» تحتاج قاموساً، لكنها استلمت " + Ops.typeName(v));
    }

    private static Table table(Object v, String fn) {
        if (v instanceof Table) return (Table) v;
        if (v instanceof List || v instanceof Map) return Table.from(v);
        throw new AlefError("الدالة «" + fn + "» تحتاج جدولاً، لكنها استلمت " + Ops.typeName(v));
    }

    private static Callable fn(Object v, String fn) {
        if (v instanceof Callable) return (Callable) v;
        throw new AlefError("الدالة «" + fn + "» تحتاج دالة كمعامل، مثل: س => س * ٢");
    }

    private static Object call1(Interp in, Callable f, Object x, Node site) {
        List<Object> args = new ArrayList<>(1);
        args.add(x);
        return f.call(in, args, site);
    }

    private static boolean allTables(Map<?, ?> m) {
        for (Object v : m.values()) if (!(v instanceof Table) && !(v instanceof List)) return false;
        return true;
    }

    /** نوع الرسم: أعمدة، دائري، خطي. */
    private static String chartKind(Object v) {
        if (v == null) return "أعمدة";
        String k = Text.norm(Ops.str(v).trim());
        if (k.isEmpty() || k.startsWith("عمود") || k.startsWith("اعمد")) return "أعمدة";
        if (k.startsWith("دائر") || k.equals("كعكة") || k.equals("فطيرة")) return "دائري";
        if (k.startsWith("خط")) return "خطي";
        throw new AlefError("نوع الرسم " + Ops.repr(v) + " غير معروف. الأنواع: \"أعمدة\"، \"دائري\"، \"خطي\"");
    }

    /** إذا استُدعيت الدالة بعدة قيم، اعتبرها قائمة. */
    private static List<Object> values(List<Object> a, String fn) {
        if (a.size() == 1) return list(a.get(0), fn);
        return a;
    }

    private static String read(Interp in, String path) {
        File f = in.resolve(path);
        if (!f.exists()) throw new AlefError("الملف «" + path + "» غير موجود (المسار: " + f.getAbsolutePath() + ")");
        try {
            String text = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
            return text.startsWith("\uFEFF") ? text.substring(1) : text;
        } catch (IOException e) { throw new AlefError("تعذّرت قراءة الملف «" + path + "»: " + e.getMessage()); }
    }

    private static void write(Interp in, String path, String text, boolean append, boolean bom) {
        File f = in.resolve(path);
        try {
            File parent = f.getAbsoluteFile().getParentFile();
            if (parent != null) parent.mkdirs();
            byte[] bytes = ((bom ? "\uFEFF" : "") + text).getBytes(StandardCharsets.UTF_8);
            if (append) Files.write(f.toPath(), text.getBytes(StandardCharsets.UTF_8), StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            else Files.write(f.toPath(), bytes);
        } catch (IOException e) { throw new AlefError("تعذّرت الكتابة في الملف «" + path + "»: " + e.getMessage()); }
    }

    @SuppressWarnings("unchecked")
    private static Object deepCopy(Object v) {
        if (v instanceof List) { List<Object> r = new ArrayList<>(); for (Object o : (List<Object>) v) r.add(deepCopy(o)); return r; }
        if (v instanceof Map) { Map<Object, Object> r = new LinkedHashMap<>(); for (Map.Entry<Object, Object> e : ((Map<Object, Object>) v).entrySet()) r.put(e.getKey(), deepCopy(e.getValue())); return r; }
        if (v instanceof Table) return ((Table) v).copy();
        return v;
    }

    private static int[] dateParts(Object v, String fn) {
        String t = Text.asciiDigits(Ops.str(v)).trim();
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("^(\\d{4})[-/.](\\d{1,2})[-/.](\\d{1,2})").matcher(t);
        if (m.find()) return new int[]{Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3))};
        m = java.util.regex.Pattern.compile("^(\\d{1,2})[-/.](\\d{1,2})[-/.](\\d{4})").matcher(t);
        if (m.find()) return new int[]{Integer.parseInt(m.group(3)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(1))};
        throw new AlefError("الدالة «" + fn + "» تحتاج تاريخاً مثل \"2026-12-25\"، لكنها استلمت " + Ops.repr(v));
    }

    static {
        // ================= الإخراج والإدخال =================
        cat = "الإخراج والإدخال";
        reg("اطبع", 0, -1, "يطبع القيم على الشاشة: اطبع(\"مرحبا\"، س)", (in, a, site) -> {
            if (a.size() == 1 && a.get(0) instanceof Table) { in.show(a.get(0)); return null; }
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < a.size(); i++) { if (i > 0) b.append(' '); b.append(Ops.str(a.get(i))); }
            in.out.println(b);
            return null;
        });
        reg("اعرض", 1, 2, "يعرض جدولاً منسقاً: اعرض(الطلاب) أو اعرض(الطلاب، ١٠)", (in, a, site) -> {
            Object v = a.get(0);
            if (v instanceof List && !((List<?>) v).isEmpty() && ((List<?>) v).get(0) instanceof Map) v = Table.from(v);
            if (v instanceof Table) {
                int max = a.size() > 1 ? (int) l(a, 1, "اعرض") : 50;
                if (in.display != null) {
                    in.out.flush();
                    Table t = (Table) v;
                    if (max < t.size()) { Table c = new Table(t.cols); c.rows.addAll(t.rows.subList(0, max)); t = c; }
                    in.display.table(t);
                } else in.out.println(Format.table((Table) v, max, in.rtl));
            } else in.out.println(Ops.repr(v));
            return null;
        });
        reg("ادخل", 0, 1, "يقرأ سطراً من المستخدم: الاسم = ادخل(\"ما اسمك؟ \")", (in, a, site) -> {
            in.out.flush();
            return in.input.readLine(a.isEmpty() ? "" : s(a, 0));
        });
        reg("ادخل_رقم", 0, 1, "يقرأ رقماً من المستخدم", (in, a, site) -> {
            while (true) {
                String line = in.input.readLine(a.isEmpty() ? "" : s(a, 0));
                if (line == null) return null;
                Object n = Data.parseNumber(line);
                if (n != null) return n;
                in.out.println("الرجاء إدخال رقم صحيح.");
            }
        });

        // ================= الأنواع والتحويل =================
        cat = "الأنواع والتحويل";
        reg("نوع", 1, 1, "نوع القيمة: رقم، نص، قائمة، قاموس، جدول...", (in, a, site) -> Ops.typeName(a.get(0)));
        reg("نص", 1, 1, "يحوّل القيمة إلى نص", (in, a, site) -> Ops.str(a.get(0)));
        reg("رقم", 1, 1, "يحوّل النص إلى رقم: رقم(\"٤٢\")", (in, a, site) -> {
            Object v = a.get(0);
            if (Ops.isNum(v)) return v;
            if (v instanceof Boolean) return (Boolean) v ? 1L : 0L;
            Object n = v == null ? null : Data.parseNumber(Ops.str(v));
            if (n == null) throw new AlefError("لا يمكن تحويل " + Ops.repr(v) + " إلى رقم");
            return n;
        });
        reg("صحيح", 1, 1, "الجزء الصحيح من الرقم", (in, a, site) -> {
            Object v = a.get(0);
            if (v instanceof String) { Object n = Data.parseNumber((String) v); if (n == null) throw new AlefError("لا يمكن تحويل " + Ops.repr(v) + " إلى عدد صحيح"); v = n; }
            return (long) Ops.dbl(v, "معامل «صحيح»");
        });
        reg("منطقي", 1, 1, "يحوّل القيمة إلى صح أو خطأ", (in, a, site) -> Ops.truthy(a.get(0)));

        // ================= الرياضيات =================
        cat = "الرياضيات";
        reg("جذر", 1, 1, "الجذر التربيعي", (in, a, site) -> { double x = d(a, 0, "جذر"); if (x < 0) throw new AlefError("لا يوجد جذر لعدد سالب"); return Ops.num(Math.sqrt(x)); });
        reg("مطلق", 1, 1, "القيمة المطلقة", (in, a, site) -> a.get(0) instanceof Long ? (Object) Math.abs((Long) a.get(0)) : Ops.num(Math.abs(d(a, 0, "مطلق"))));
        reg("تقريب", 1, 2, "يقرّب الرقم: تقريب(٣٫١٤١٥، ٢) = ٣٫١٤", (in, a, site) -> {
            double x = d(a, 0, "تقريب");
            int n = a.size() > 1 ? (int) l(a, 1, "تقريب") : 0;
            return Ops.num(new java.math.BigDecimal(Double.toString(x)).setScale(n, java.math.RoundingMode.HALF_UP).doubleValue());
        });
        reg("أرضية", 1, 1, "أكبر عدد صحيح أصغر من أو يساوي الرقم", (in, a, site) -> Ops.num(Math.floor(d(a, 0, "أرضية"))));
        reg("سقف", 1, 1, "أصغر عدد صحيح أكبر من أو يساوي الرقم", (in, a, site) -> Ops.num(Math.ceil(d(a, 0, "سقف"))));
        reg("جا", 1, 1, "الجيب (sin)", (in, a, site) -> Ops.num(Math.sin(d(a, 0, "جا"))));
        reg("جتا", 1, 1, "جيب التمام (cos)", (in, a, site) -> Ops.num(Math.cos(d(a, 0, "جتا"))));
        reg("ظا", 1, 1, "الظل (tan)", (in, a, site) -> Ops.num(Math.tan(d(a, 0, "ظا"))));
        reg("لوغ", 1, 2, "اللوغاريتم: لوغ(س) الطبيعي، لوغ(س، ١٠)", (in, a, site) -> {
            double x = d(a, 0, "لوغ");
            if (x <= 0) throw new AlefError("اللوغاريتم يحتاج رقماً موجباً");
            return Ops.num(a.size() > 1 ? Math.log(x) / Math.log(d(a, 1, "لوغ")) : Math.log(x));
        });
        reg("عشوائي", 0, 2, "رقم عشوائي: عشوائي() بين ٠ و١، عشوائي(١، ٦) عدد صحيح", (in, a, site) -> {
            if (a.isEmpty()) return RNG.nextDouble();
            long lo = a.size() == 2 ? l(a, 0, "عشوائي") : 0, hi = l(a, a.size() - 1, "عشوائي");
            if (a.size() == 1) { hi = hi - 1; }
            if (hi < lo) throw new AlefError("في «عشوائي» يجب أن يكون الحد الأعلى أكبر من الأدنى");
            return lo + (long) Math.floor(RNG.nextDouble() * (hi - lo + 1));
        });
        reg("اختر_عشوائياً", 1, 1, "عنصر عشوائي من قائمة", (in, a, site) -> {
            List<Object> l = list(a.get(0), "اختر_عشوائيا");
            if (l.isEmpty()) return null;
            return l.get(RNG.nextInt(l.size()));
        });
        constant("باي", Math.PI, "الثابت π = ٣٫١٤١٥٩...");

        // ================= القوائم =================
        cat = "القوائم";
        reg("طول", 1, 1, "عدد العناصر أو الحروف أو الصفوف", (in, a, site) -> (long) Ops.len(a.get(0)));
        reg("ادفع", 2, -1, "يضيف عناصر في آخر القائمة: ادفع(قائمة، ٥)", (in, a, site) -> {
            if (a.get(0) instanceof Table) { for (int i = 1; i < a.size(); i++) { Object v = a.get(i); ((Table) a.get(0)).addRow(Table.stringKeys(dict(v, "ادفع"))); } return a.get(0); }
            List<Object> l = list(a.get(0), "ادفع");
            for (int i = 1; i < a.size(); i++) l.add(a.get(i));
            return l;
        });
        alias("أضف", "ادفع");
        reg("اسحب", 1, 1, "يحذف آخر عنصر من القائمة ويرجعه", (in, a, site) -> {
            List<Object> l = list(a.get(0), "اسحب");
            if (l.isEmpty()) throw new AlefError("لا يمكن السحب من قائمة فارغة");
            return l.remove(l.size() - 1);
        });
        reg("أزل", 2, 2, "يحذف العنصر في موقع معيّن: ازل(قائمة، ٠)، أو مفتاحاً من قاموس", (in, a, site) -> {
            if (a.get(0) instanceof Map) return dict(a.get(0), "ازل").remove(Ops.key(a.get(1)));
            List<Object> l = list(a.get(0), "ازل");
            return l.remove(Node.Index.pos(a.get(1), l.size(), "القائمة"));
        });
        reg("أدرج", 3, 3, "يُدرج عنصراً في موقع: ادرج(قائمة، ٠، \"أول\")", (in, a, site) -> {
            List<Object> l = list(a.get(0), "ادرج");
            long i = l(a, 1, "ادرج");
            if (i < 0) i += l.size();
            l.add((int) Math.max(0, Math.min(l.size(), i)), a.get(2));
            return l;
        });
        reg("مدى", 1, 3, "قائمة أرقام: مدى(٥) = [٠..٤]، مدى(١، ٦)، مدى(٠، ١٠، ٢)", (in, a, site) -> {
            long from = 0, to, step = 1;
            if (a.size() == 1) to = l(a, 0, "مدى");
            else { from = l(a, 0, "مدى"); to = l(a, 1, "مدى"); if (a.size() > 2) step = l(a, 2, "مدى"); }
            if (step == 0) throw new AlefError("خطوة «مدى» لا يمكن أن تكون صفراً");
            if (Math.abs((to - from) / step) > 50_000_000L) throw new AlefError("المدى كبير جداً");
            List<Object> r = new ArrayList<>();
            for (long i = from; step > 0 ? i < to : i > to; i += step) r.add(i);
            return r;
        });
        reg("رتب", 1, 3, "يرتب قائمة: رتب(قائمة)، رتب(قائمة، دالة_المفتاح)، رتب(جدول، \"العمود\"، صح للتنازلي)", (in, a, site) -> {
            Object src = a.get(0);
            Object keyArg = opt(a, 1);
            boolean desc = a.size() > 2 && Ops.truthy(a.get(2));
            if (keyArg instanceof Boolean && a.size() == 2) { desc = (Boolean) keyArg; keyArg = null; }
            if (src instanceof Table) {
                Table t = ((Table) src).copy();
                final String col = keyArg == null ? t.cols.get(0) : t.resolve(Ops.str(keyArg));
                if (col == null) throw new AlefError("الجدول لا يحتوي على العمود " + Ops.repr(keyArg));
                final boolean dd = desc;
                Collections.sort(t.rows, (x, y) -> dd ? Ops.cmp(y.get(col), x.get(col)) : Ops.cmp(x.get(col), y.get(col)));
                return t;
            }
            List<Object> l = new ArrayList<>(list(src, "رتب"));
            final boolean dd = desc;
            if (keyArg != null) {
                final Callable f = fn(keyArg, "رتب");
                final List<Object[]> keyed = new ArrayList<>();
                for (Object o : l) keyed.add(new Object[]{call1(in, f, o, site), o});
                Collections.sort(keyed, (x, y) -> dd ? Ops.cmp(y[0], x[0]) : Ops.cmp(x[0], y[0]));
                l.clear();
                for (Object[] k : keyed) l.add(k[1]);
            } else Collections.sort(l, (x, y) -> dd ? Ops.cmp(y, x) : Ops.cmp(x, y));
            return l;
        });
        reg("اعكس", 1, 1, "يعكس ترتيب القائمة أو النص", (in, a, site) -> {
            Object v = a.get(0);
            if (v instanceof String) return new StringBuilder((String) v).reverse().toString();
            List<Object> l = new ArrayList<>(list(v, "اعكس"));
            Collections.reverse(l);
            return l;
        });
        reg("يحتوي", 2, 2, "هل يحتوي على القيمة؟ يحتوي(قائمة، ٣)", (in, a, site) -> Ops.contains(a.get(0), a.get(1)));
        reg("موقع", 2, 2, "موقع القيمة في القائمة أو النص (-١ إذا لم توجد)", (in, a, site) -> {
            Object c = a.get(0);
            if (c instanceof String) {
                String str = (String) c;
                int i = str.indexOf(s(a, 1));
                return i < 0 ? -1L : (long) str.codePointCount(0, i);
            }
            List<Object> l = list(c, "موقع");
            for (int i = 0; i < l.size(); i++) if (Ops.eq(l.get(i), a.get(1))) return (long) i;
            return -1L;
        });
        reg("حول", 2, 2, "يطبق دالة على كل عنصر: حول([١،٢]، س => س * ٢)", (in, a, site) -> {
            Callable f = fn(a.get(1), "حول");
            List<Object> r = new ArrayList<>();
            for (Object o : list(a.get(0), "حول")) { in.checkStop(); r.add(call1(in, f, o, site)); }
            return r;
        });
        reg("صفي", 2, 2, "يُبقي العناصر التي تحقق الشرط: صفي(قائمة، س => س > ٥)", (in, a, site) -> {
            Callable f = fn(a.get(1), "صفي");
            List<Object> r = new ArrayList<>();
            for (Object o : list(a.get(0), "صفي")) { in.checkStop(); if (Ops.truthy(call1(in, f, o, site))) r.add(o); }
            return a.get(0) instanceof Table ? Table.from(r) : r;
        });
        reg("اختزل", 2, 3, "يختزل القائمة إلى قيمة: اختزل(قائمة، (أ، ب) => أ + ب، ٠)", (in, a, site) -> {
            Callable f = fn(a.get(1), "اختزل");
            List<Object> l = list(a.get(0), "اختزل");
            int start = 0;
            Object acc;
            if (a.size() > 2) acc = a.get(2);
            else { if (l.isEmpty()) throw new AlefError("لا يمكن اختزال قائمة فارغة بدون قيمة بداية"); acc = l.get(0); start = 1; }
            for (int i = start; i < l.size(); i++) acc = f.call(in, Arrays.asList(acc, l.get(i)), site);
            return acc;
        });
        reg("كل", 1, 2, "هل كل العناصر تحقق الشرط؟", (in, a, site) -> {
            Callable f = a.size() > 1 ? fn(a.get(1), "كل") : null;
            for (Object o : list(a.get(0), "كل")) if (!Ops.truthy(f == null ? o : call1(in, f, o, site))) return false;
            return true;
        });
        reg("أي", 1, 2, "هل يوجد عنصر يحقق الشرط؟", (in, a, site) -> {
            Callable f = a.size() > 1 ? fn(a.get(1), "أي") : null;
            for (Object o : list(a.get(0), "أي")) if (Ops.truthy(f == null ? o : call1(in, f, o, site))) return true;
            return false;
        });
        reg("فريد", 1, 1, "يحذف التكرار من القائمة", (in, a, site) -> {
            Set<String> seen = new LinkedHashSet<>();
            List<Object> r = new ArrayList<>();
            for (Object o : list(a.get(0), "فريد")) if (seen.add(Ops.repr(o))) r.add(o);
            return r;
        });
        reg("جزء", 2, 3, "جزء من قائمة أو نص: جزء(س، ١، ٣)", (in, a, site) -> {
            Object v = a.get(0);
            int size = Ops.len(v);
            int from = Node.Slice.clamp(a.get(1), 0, size), to = Node.Slice.clamp(opt(a, 2), size, size);
            if (to < from) to = from;
            if (v instanceof String) { String str = (String) v; return str.substring(str.offsetByCodePoints(0, from), str.offsetByCodePoints(0, to)); }
            return new ArrayList<>(list(v, "جزء").subList(from, to));
        });
        reg("أول", 1, 1, "أول عنصر", (in, a, site) -> { List<Object> l = list(a.get(0), "أول"); return l.isEmpty() ? null : l.get(0); });
        reg("آخر", 1, 1, "آخر عنصر", (in, a, site) -> { List<Object> l = list(a.get(0), "آخر"); return l.isEmpty() ? null : l.get(l.size() - 1); });
        reg("نسخ", 1, 1, "نسخة مستقلة من القيمة", (in, a, site) -> deepCopy(a.get(0)));

        // ================= الإحصاء (على القوائم أيضاً) =================
        cat = "الإحصاء";
        for (final String agg : new String[]{"مجموع", "متوسط", "أكبر", "أصغر", "عدد", "وسيط", "انحراف", "عدد_مميز"}) {
            String doc;
            switch (agg) {
                case "مجموع": doc = "مجموع القيم: مجموع([١، ٢، ٣]) أو مجموع(الدرجة) في استعلام"; break;
                case "متوسط": doc = "متوسط القيم"; break;
                case "أكبر": doc = "أكبر قيمة"; break;
                case "أصغر": doc = "أصغر قيمة"; break;
                case "عدد": doc = "عدد العناصر، أو عدد() للصفوف في استعلام"; break;
                case "وسيط": doc = "الوسيط (القيمة الوسطى)"; break;
                case "انحراف": doc = "الانحراف المعياري"; break;
                default: doc = "عدد القيم المختلفة";
            }
            reg(agg, 1, -1, doc, (in, a, site) -> Query.aggregateValues(Text.norm(agg), values(a, agg), null));
        }

        // ================= القواميس =================
        cat = "القواميس";
        reg("مفاتيح", 1, 1, "مفاتيح القاموس", (in, a, site) -> {
            if (a.get(0) instanceof Table) return new ArrayList<Object>(((Table) a.get(0)).cols);
            return new ArrayList<>(dict(a.get(0), "مفاتيح").keySet());
        });
        reg("قيم", 1, 1, "قيم القاموس", (in, a, site) -> new ArrayList<>(dict(a.get(0), "قيم").values()));
        reg("أزواج", 1, 1, "أزواج [مفتاح، قيمة] من القاموس", (in, a, site) -> {
            List<Object> r = new ArrayList<>();
            for (Map.Entry<Object, Object> e : dict(a.get(0), "أزواج").entrySet()) r.add(new ArrayList<>(Arrays.asList(e.getKey(), e.getValue())));
            return r;
        });

        // ================= النصوص =================
        cat = "النصوص";
        reg("اقسم", 1, 2, "يقسم النص: اقسم(\"أ،ب\"، \"،\")", (in, a, site) -> {
            String str = s(a, 0);
            List<Object> r = new ArrayList<>();
            if (a.size() < 2) { for (String p : str.trim().split("\\s+")) if (!p.isEmpty()) r.add(p); return r; }
            String sep = s(a, 1);
            if (sep.isEmpty()) return Ops.iterable(str);
            int from = 0, i;
            while ((i = str.indexOf(sep, from)) >= 0) { r.add(str.substring(from, i)); from = i + sep.length(); }
            r.add(str.substring(from));
            return r;
        });
        reg("ادمج", 1, 2, "يدمج عناصر القائمة في نص: ادمج(قائمة، \"، \")", (in, a, site) -> {
            StringBuilder b = new StringBuilder();
            String sep = a.size() > 1 ? s(a, 1) : "";
            boolean first = true;
            for (Object o : list(a.get(0), "ادمج")) { if (!first) b.append(sep); first = false; b.append(Ops.str(o)); }
            return b.toString();
        });
        reg("استبدل", 3, 3, "يستبدل نصاً بآخر: استبدل(النص، \"قديم\"، \"جديد\")", (in, a, site) -> s(a, 0).replace(s(a, 1), s(a, 2)));
        reg("قص", 1, 1, "يحذف المسافات من البداية والنهاية", (in, a, site) -> s(a, 0).trim());
        reg("يبدأ_ب", 2, 2, "هل يبدأ النص بـ...؟", (in, a, site) -> s(a, 0).startsWith(s(a, 1)));
        reg("ينتهي_ب", 2, 2, "هل ينتهي النص بـ...؟", (in, a, site) -> s(a, 0).endsWith(s(a, 1)));
        reg("كبير", 1, 1, "حروف كبيرة (للإنجليزية)", (in, a, site) -> s(a, 0).toUpperCase(Locale.ROOT));
        reg("صغير", 1, 1, "حروف صغيرة (للإنجليزية)", (in, a, site) -> s(a, 0).toLowerCase(Locale.ROOT));
        reg("طابق", 2, 2, "هل يطابق النص التعبير النمطي (regex)؟", (in, a, site) -> {
            try { return java.util.regex.Pattern.compile(s(a, 1)).matcher(s(a, 0)).find(); }
            catch (java.util.regex.PatternSyntaxException e) { throw new AlefError("تعبير نمطي غير صالح: " + e.getDescription()); }
        });
        reg("وحد", 1, 1, "يوحّد النص العربي: يحذف التشكيل ويوحّد الهمزات (أ إ آ ← ا)", (in, a, site) -> Text.norm(s(a, 0)));
        reg("أزل_التشكيل", 1, 1, "يحذف التشكيل (الحركات) من النص", (in, a, site) -> {
            String str = s(a, 0);
            StringBuilder b = new StringBuilder();
            for (char c : str.toCharArray()) if (!Text.isMark(c) && c != 'ـ') b.append(c);
            return b.toString();
        });
        reg("كلمات", 1, 1, "يقسم النص إلى كلمات", (in, a, site) -> {
            List<Object> r = new ArrayList<>();
            for (String p : s(a, 0).split("[\\s\\p{Punct}،؛؟«»]+")) if (!p.isEmpty()) r.add(p);
            return r;
        });
        reg("أرقام_عربية", 1, 1, "يكتب الأرقام بالشكل العربي: ١٢٣", (in, a, site) -> Text.arabicDigits(Ops.str(a.get(0))));
        reg("نسق", 1, 2, "ينسّق الرقم بفواصل الآلاف: نسق(١٢٣٤٥٫٦٧٨، ٢) = 12,345.68", (in, a, site) -> {
            double x = d(a, 0, "نسق");
            int n = a.size() > 1 ? (int) l(a, 1, "نسق") : (a.get(0) instanceof Long ? 0 : 2);
            StringBuilder pat = new StringBuilder("#,##0");
            if (n > 0) { pat.append('.'); for (int i = 0; i < n; i++) pat.append('0'); }
            return new DecimalFormat(pat.toString(), DecimalFormatSymbols.getInstance(Locale.ROOT)).format(x);
        });

        // ================= الوقت والتاريخ =================
        cat = "الوقت والتاريخ";
        reg("الآن", 0, 0, "التاريخ والوقت الآن", (in, a, site) -> new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date()));
        reg("اليوم", 0, 0, "تاريخ اليوم", (in, a, site) -> new SimpleDateFormat("yyyy-MM-dd").format(new Date()));
        reg("الوقت", 0, 0, "الوقت بالمللي ثانية (لقياس المدة)", (in, a, site) -> System.currentTimeMillis());
        reg("انتظر", 1, 1, "ينتظر عدداً من المللي ثواني", (in, a, site) -> {
            long ms = l(a, 0, "انتظر");
            long end = System.currentTimeMillis() + ms;
            try { while (System.currentTimeMillis() < end) { in.checkStop(); Thread.sleep(Math.min(50, Math.max(1, end - System.currentTimeMillis()))); } }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            return null;
        });
        reg("سنة", 1, 1, "السنة من التاريخ: سنة(\"2026-12-25\") = 2026", (in, a, site) -> (long) dateParts(a.get(0), "سنة")[0]);
        reg("شهر", 1, 1, "الشهر من التاريخ", (in, a, site) -> (long) dateParts(a.get(0), "شهر")[1]);
        reg("يوم", 1, 1, "اليوم من التاريخ", (in, a, site) -> (long) dateParts(a.get(0), "يوم")[2]);

        // ================= الجداول والملفات =================
        cat = "الجداول والملفات";
        reg("جدول", 0, 1, "ينشئ جدولاً: جدول([{\"الاسم\": \"علي\"}]) أو جدول([\"الاسم\"، \"العمر\"])", (in, a, site) -> {
            if (a.isEmpty()) return new Table();
            Object v = a.get(0);
            if (v instanceof List) {
                List<?> l = (List<?>) v;
                boolean names = !l.isEmpty();
                for (Object o : l) if (!(o instanceof String)) { names = false; break; }
                if (names) { List<String> cols = new ArrayList<>(); for (Object o : l) cols.add((String) o); return new Table(cols); }
                Table t = Table.from(v);
                return t;
            }
            if (v instanceof Table) return ((Table) v).copy();
            return Table.from(v);
        });
        reg("اقرأ_csv", 1, 2, "يقرأ ملف CSV كجدول: اقرأ_csv(\"البيانات.csv\")", (in, a, site) -> {
            char sep = 0;
            if (a.size() > 1) { String sp = s(a, 1); sep = sp.isEmpty() ? 0 : (sp.equals("\\t") ? '\t' : sp.charAt(0)); }
            return Data.parseCsv(read(in, s(a, 0)), sep);
        });
        reg("احفظ_csv", 2, 2, "يحفظ الجدول في ملف CSV (يفتح في إكسل)", (in, a, site) -> {
            write(in, s(a, 1), Data.toCsv(table(a.get(0), "احفظ_csv")), false, true);
            return null;
        });
        reg("اقرأ_excel", 1, 2, "يقرأ ملف Excel (.xlsx) كجدول، والورقة اختيارية بالاسم أو الرقم: اقرأ_excel(\"المبيعات.xlsx\"، \"يناير\")", (in, a, site) -> {
            File f = in.resolve(s(a, 0));
            if (!f.exists()) throw new AlefError("الملف «" + s(a, 0) + "» غير موجود (المسار: " + f.getAbsolutePath() + ")");
            try { return Xlsx.read(f, opt(a, 1)); }
            catch (IOException e) { throw new AlefError("تعذّرت قراءة الملف «" + s(a, 0) + "»: " + e.getMessage()); }
        });
        alias("اقرأ_اكسل", "اقرأ_excel");
        reg("أوراق_excel", 1, 1, "أسماء الأوراق في ملف Excel", (in, a, site) -> {
            File f = in.resolve(s(a, 0));
            if (!f.exists()) throw new AlefError("الملف «" + s(a, 0) + "» غير موجود");
            try { return new ArrayList<Object>(Xlsx.sheetNames(f)); }
            catch (IOException e) { throw new AlefError("تعذّرت قراءة الملف «" + s(a, 0) + "»: " + e.getMessage()); }
        });
        alias("أوراق_اكسل", "أوراق_excel");
        reg("احفظ_excel", 2, 2, "يحفظ جدولاً في ملف Excel من اليمين لليسار، أو عدة جداول: احفظ_excel({\"يناير\": ج1، \"فبراير\": ج2}، \"تقرير.xlsx\")", (in, a, site) -> {
            Map<String, Table> sheets = new java.util.LinkedHashMap<>();
            Object v = a.get(0);
            if (v instanceof Map && !((Map<?, ?>) v).isEmpty() && allTables((Map<?, ?>) v)) {
                for (Map.Entry<?, ?> e : ((Map<?, ?>) v).entrySet()) sheets.put(Ops.str(e.getKey()), Table.from(e.getValue()));
            } else sheets.put("ورقة1", table(v, "احفظ_excel"));
            File f = in.resolve(s(a, 1));
            try { Xlsx.write(sheets, f); }
            catch (IOException e) { throw new AlefError("تعذّرت الكتابة في الملف «" + s(a, 1) + "»: " + e.getMessage()); }
            return null;
        });
        alias("احفظ_اكسل", "احفظ_excel");
        reg("اقرأ_json", 1, 1, "يقرأ ملف JSON", (in, a, site) -> Data.parseJson(read(in, s(a, 0))));
        reg("احفظ_json", 2, 2, "يحفظ القيمة في ملف JSON", (in, a, site) -> { write(in, s(a, 1), Data.toJson(a.get(0), true), false, false); return null; });
        reg("إلى_json", 1, 1, "يحوّل القيمة إلى نص JSON", (in, a, site) -> Data.toJson(a.get(0), true));
        reg("حلل_json", 1, 1, "يحوّل نص JSON إلى قيمة", (in, a, site) -> Data.parseJson(s(a, 0)));
        reg("صدر_html", 2, 3, "يصدّر الجدول كتقرير HTML من اليمين لليسار: صدر_html(ج، \"تقرير.html\"، \"العنوان\")", (in, a, site) -> {
            String title = a.size() > 2 ? s(a, 2) : "تقرير";
            write(in, s(a, 1), Format.html(table(a.get(0), "صدر_html"), title), false, false);
            return null;
        });
        reg("اقرأ_ملف", 1, 1, "يقرأ ملفاً نصياً", (in, a, site) -> read(in, s(a, 0)));
        reg("اكتب_ملف", 2, 2, "يكتب نصاً في ملف: اكتب_ملف(\"ملف.txt\"، النص)", (in, a, site) -> { write(in, s(a, 0), s(a, 1), false, false); return null; });
        reg("الحق_بملف", 2, 2, "يضيف نصاً في آخر الملف", (in, a, site) -> { write(in, s(a, 0), s(a, 1), true, false); return null; });
        reg("ملف_موجود", 1, 1, "هل الملف موجود؟", (in, a, site) -> in.resolve(s(a, 0)).exists());
        reg("ملفات", 0, 1, "أسماء الملفات في مجلد", (in, a, site) -> {
            File dir = in.resolve(a.isEmpty() ? "." : s(a, 0));
            String[] names = dir.list();
            List<Object> r = new ArrayList<>();
            if (names != null) { Arrays.sort(names); r.addAll(Arrays.asList((Object[]) names)); }
            return r;
        });
        reg("أعمدة", 1, 1, "أسماء أعمدة الجدول", (in, a, site) -> new ArrayList<Object>(table(a.get(0), "أعمدة").cols));
        reg("صفوف", 1, 1, "صفوف الجدول كقائمة قواميس", (in, a, site) -> table(a.get(0), "صفوف").toList());
        reg("عمود", 2, 2, "قيم عمود كقائمة: عمود(الطلاب، \"الدرجة\")", (in, a, site) -> table(a.get(0), "عمود").column(s(a, 1)));
        reg("ارسم", 1, 4, "رسم بياني: ارسم(جدول، \"التسمية\"، \"القيمة\"، \"أعمدة\" أو \"دائري\" أو \"خطي\")", (in, a, site) -> {
            String kind = chartKind(opt(a, 3));
            List<String> labels = new ArrayList<>();
            List<Double> vals = new ArrayList<>();
            Object v = a.get(0);
            if (v instanceof Map) {
                for (Map.Entry<Object, Object> e : dict(v, "ارسم").entrySet()) { labels.add(Ops.str(e.getKey())); vals.add(e.getValue() == null ? null : Ops.dbl(e.getValue(), "قيم الرسم")); }
            } else if (v instanceof List && (((List<?>) v).isEmpty() || !(((List<?>) v).get(0) instanceof Map))) {
                List<Object> l = list(v, "ارسم");
                for (int i = 0; i < l.size(); i++) { labels.add(String.valueOf(i + 1)); vals.add(l.get(i) == null ? null : Ops.dbl(l.get(i), "قيم الرسم")); }
            } else {
                Table t = table(v, "ارسم");
                if (t.cols.isEmpty()) return null;
                String lc = a.size() > 1 ? t.resolve(s(a, 1)) : t.cols.get(0);
                String vc = a.size() > 2 ? t.resolve(s(a, 2)) : t.cols.get(t.cols.size() - 1);
                if (lc == null) throw new AlefError("الجدول لا يحتوي على العمود " + Ops.repr(a.get(1)));
                if (vc == null) throw new AlefError("الجدول لا يحتوي على العمود " + Ops.repr(a.get(2)));
                for (Map<String, Object> r : t.rows) {
                    labels.add(Ops.str(r.get(lc)));
                    Object x = r.get(vc);
                    vals.add(x == null ? null : Ops.dbl(x, "قيم العمود «" + vc + "»"));
                }
            }
            if (in.display != null) { in.out.flush(); in.display.chart(kind, labels, vals); }
            else in.out.println(Format.bars(labels, vals, 30));
            return null;
        });

        // ================= أخرى =================
        cat = "أخرى";
        reg("تأكد", 1, 2, "يتأكد أن الشرط صحيح، وإلا يظهر خطأ: تأكد(س > ٠، \"س يجب أن يكون موجباً\")", (in, a, site) -> {
            if (!Ops.truthy(a.get(0))) throw new AlefError(a.size() > 1 ? s(a, 1) : "فشل التأكد");
            return null;
        });
        reg("اخرج", 0, 1, "ينهي البرنامج", (in, a, site) -> { throw new Interp.ExitSignal(a.isEmpty() ? 0 : (int) l(a, 0, "اخرج")); });
        reg("معاملات", 0, 0, "معاملات سطر الأوامر", (in, a, site) -> new ArrayList<Object>(in.args));
        reg("مساعدة", 0, 1, "يعرض قائمة الدوال أو وصف دالة: مساعدة(\"رتب\")", (in, a, site) -> {
            if (!a.isEmpty()) {
                Object b = get(s(a, 0));
                String doc = null;
                if (b instanceof Builtin) doc = ((Builtin) b).doc;
                in.out.println(doc == null ? "لا توجد دالة باسم «" + s(a, 0) + "»" : s(a, 0) + ": " + doc);
                return null;
            }
            in.out.println("دوال ألف المدمجة (" + DISPLAY.size() + "):");
            for (Map.Entry<String, String> e : DISPLAY.entrySet()) in.out.println("  " + e.getKey() + " — " + e.getValue());
            return null;
        });
    }
}
