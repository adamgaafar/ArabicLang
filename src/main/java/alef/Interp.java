package alef;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/** المفسّر: ينفّذ برامج ألف. */
public final class Interp {
    public static final String VERSION = "2.0.0";
    public static final int MAX_DEPTH = 3000;

    public final Env globals = new Env(null);
    public PrintStream out;
    /** مصدر الإدخال لدالة «ادخل». */
    public interface Input { String readLine(String prompt); }
    public Input input;
    /** عرض رسومي للجداول والرسوم البيانية (يستخدمه الاستوديو). */
    public interface Display {
        void table(Table t);
        /** kind: «أعمدة» أو «دائري» أو «خطي». */
        void chart(String kind, List<String> labels, List<Double> values);
    }
    public Display display;
    /** عرض الجداول من اليمين لليسار (في الاستوديو). */
    public boolean rtl = false;
    public boolean repl = false;
    public volatile boolean stopRequested = false;
    public File baseDir = new File(".");
    public List<String> args = new ArrayList<>();

    int depth = 0;
    Object last;
    boolean lastIsExpr;
    long affected;
    private final Set<String> imported = new HashSet<>();

    public Interp(PrintStream out) {
        this.out = out;
        final BufferedReader stdin = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        this.input = prompt -> {
            if (prompt != null && !prompt.isEmpty()) { this.out.print(prompt); }
            this.out.flush();
            try { return stdin.readLine(); } catch (IOException e) { return null; }
        };
    }

    // ---------------- إشارات التحكم ----------------

    static final class ReturnSignal extends RuntimeException {
        final Object value;
        ReturnSignal(Object v) { super(null, null, false, false); value = v; }
    }
    static final class BreakSignal extends RuntimeException {
        static final BreakSignal I = new BreakSignal();
        BreakSignal() { super(null, null, false, false); }
    }
    static final class ContinueSignal extends RuntimeException {
        static final ContinueSignal I = new ContinueSignal();
        ContinueSignal() { super(null, null, false, false); }
    }
    /** إيقاف التنفيذ من الاستوديو. */
    public static final class StopSignal extends RuntimeException {
        StopSignal() { super("أُوقف التنفيذ", null, false, false); }
    }
    /** خروج من البرنامج بـ «اخرج». */
    public static final class ExitSignal extends RuntimeException {
        public final int code;
        ExitSignal(int c) { super(null, null, false, false); code = c; }
    }

    void checkStop() {
        if (stopRequested) { stopRequested = false; throw new StopSignal(); }
    }

    // ---------------- التنفيذ ----------------

    public Node.Block parse(String src, String file) {
        return new Parser(src, file).program();
    }

    /** ينفّذ نص برنامج. يرمي AlefError عند الخطأ. */
    public Object run(String src, String file) {
        Node.Block prog = parse(src, file);
        last = null;
        lastIsExpr = false;
        depth = 0;
        try {
            prog.execIn(this, globals);
        } catch (ReturnSignal r) {
            return r.value;
        } catch (BreakSignal | ContinueSignal s) {
            throw new AlefError("«توقف» و«استمر» تُستخدمان داخل الحلقات فقط");
        } finally {
            out.flush();
        }
        return lastIsExpr ? last : null;
    }

    public Object runFile(File f) throws IOException {
        String src = readSource(f);
        baseDir = f.getAbsoluteFile().getParentFile();
        imported.add(f.getCanonicalPath());
        return run(src, f.getPath());
    }

    public static String readSource(File f) throws IOException {
        String s = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
        if (s.startsWith("\uFEFF")) s = s.substring(1);
        return s;
    }

    public File resolve(String path) {
        File f = new File(path);
        if (!f.isAbsolute()) f = new File(baseDir, path);
        return f;
    }

    void importFile(String path, Node site) {
        File f = resolve(path);
        if (!f.exists() && !path.contains(".")) f = resolve(path + ".alef");
        if (!f.exists() && !path.contains(".")) f = resolve(path + ".alam");
        if (!f.exists()) throw new AlefError("لم أجد الملف «" + path + "» لاستيراده");
        try {
            String key = f.getCanonicalPath();
            if (!imported.add(key)) return;
            String src = readSource(f);
            File oldBase = baseDir;
            baseDir = f.getAbsoluteFile().getParentFile();
            try {
                parse(src, f.getPath()).execIn(this, globals);
            } finally { baseDir = oldBase; }
        } catch (IOException e) {
            throw new AlefError("تعذّرت قراءة الملف «" + path + "»: " + e.getMessage());
        }
    }

    /** يعرض قيمة: الجداول بشكل منسّق، وغيرها كنص. */
    public void show(Object v) {
        if (v instanceof Table) {
            Table t = (Table) v;
            if (display != null) { out.flush(); display.table(t); }
            else out.println(Format.table(t, 50, rtl));
        } else {
            out.println(Ops.str(v));
        }
    }

    // ---------------- رسائل الخطأ ----------------

    String undefinedMessage(String name, Env env) {
        String s = suggest(name, env);
        return "المتغير «" + name + "» غير معرّف" + (s != null ? ". هل تقصد «" + s + "»؟" : ". عرّفه أولاً، مثل: " + name + " = ٠");
    }

    String undefinedFunction(String name, Env env) {
        String s = suggest(name, env);
        return "الدالة «" + name + "» غير معرّفة" + (s != null ? ". هل تقصد «" + s + "»؟" : "");
    }

    private String suggest(String name, Env env) {
        Set<String> names = new TreeSet<>();
        for (Env e = env; e != null; e = e.parent) {
            names.addAll(e.vars.keySet());
            if (e instanceof Env.RowEnv) names.addAll(((Env.RowEnv) e).row.keySet());
        }
        names.addAll(Builtins.names());
        String n = Text.norm(name), best = null;
        int bestD = Math.max(1, Math.min(3, n.length() / 3));
        for (String c : names) {
            int d = distance(n, Text.norm(c));
            if (d <= bestD && (best == null || d < distance(n, Text.norm(best)))) best = c;
        }
        if (best != null && Text.norm(best).equals(n)) return best;
        return best;
    }

    private static int distance(String a, String b) {
        if (Math.abs(a.length() - b.length()) > 3) return 99;
        int[] prev = new int[b.length() + 1], cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int c = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + c);
            }
            int[] t = prev; prev = cur; cur = t;
        }
        return prev[b.length()];
    }

    /** يستدعي دالة ألف من جافا (للدوال المدمجة مثل حول وصفي). */
    public Object call(Object fn, List<Object> args, Node site) {
        if (!(fn instanceof Callable)) throw new AlefError("توقعت دالة لكن وجدت " + Ops.typeName(fn));
        return ((Callable) fn).call(this, args, site);
    }
}
