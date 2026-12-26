package alef;

import java.io.BufferedReader;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** نقطة البداية: سطر الأوامر، الوضع التفاعلي، والاختبارات. */
public final class Main {
    private Main() {}

    static PrintStream utf8(FileDescriptor fd) {
        try {
            return new PrintStream(new BufferedOutputStream(new FileOutputStream(fd), 1 << 16), false, "UTF-8");
        } catch (UnsupportedEncodingException e) { throw new RuntimeException(e); }
    }

    public static void main(String[] cmdArgs) throws Exception {
        final String[] args = unicodeArgs(cmdArgs);
        final int[] code = {0};
        Thread t = new Thread(null, () -> {
            try { code[0] = run(args); }
            catch (Throwable e) { e.printStackTrace(); code[0] = 2; }
        }, "alef", 1L << 29);
        t.start();
        t.join();
        if (code[0] != -1) System.exit(code[0]);
    }

    /**
     * على ويندوز تصل المعاملات العربية إلى جافا كعلامات «?» لأنها تُحوَّل بترميز النظام.
     * لذلك يرسل مشغّل ألف (alef.exe / AStudio.exe) المعاملات أيضاً في متغير البيئة
     * ALEF_ARGV بترميز UTF-8 و Base64، سطراً لكل معامل.
     */
    static String[] unicodeArgs(String[] args) {
        String env = System.getenv("ALEF_ARGV");
        if (env == null) return args;
        try {
            java.util.List<String> out = new java.util.ArrayList<>();
            if (!env.isEmpty()) for (String part : env.split(" ", -1))
                out.add(new String(java.util.Base64.getDecoder().decode(part), java.nio.charset.StandardCharsets.UTF_8));
            return out.size() == args.length ? out.toArray(new String[0]) : args;
        } catch (IllegalArgumentException e) {
            return args;
        }
    }

    static int run(String[] args) throws Exception {
        if (args.length > 0 && (args[0].equals("--studio") || args[0].equals("استوديو") || args[0].equals("-s"))) {
            alef.studio.Studio.open(args.length > 1 ? new File(args[1]) : null);
            return -1;
        }
        PrintStream out = utf8(FileDescriptor.out);
        PrintStream err = utf8(FileDescriptor.err);
        try {
            if (args.length == 0) return repl(out);
            String a0 = args[0];
            switch (a0) {
                case "--version": case "-v":
                    out.println("Alef (لغة ألف) " + Interp.VERSION);
                    return 0;
                case "--help": case "-h": case "مساعدة":
                    help(out);
                    return 0;
                case "-e": {
                    if (args.length < 2) { err.println("الاستخدام: alef -e \"اطبع(١ + ٢)\""); return 1; }
                    Interp in = new Interp(out);
                    in.args.addAll(Arrays.asList(args).subList(2, args.length));
                    return exec(in, args[1], "<سطر الأوامر>", err);
                }
                case "--test":
                    return tests(new File(args.length > 1 ? args[1] : "tests"), out, false);
                case "--update-tests":
                    return tests(new File(args.length > 1 ? args[1] : "tests"), out, true);
                case "--check": {
                    if (args.length < 2) { err.println("الاستخدام: alef --check ملف.alef"); return 1; }
                    File f = new File(args[1]);
                    String src = Interp.readSource(f);
                    try { new Parser(src, f.getPath()).program(); out.println("✓ لا توجد أخطاء نحوية في " + f.getName()); return 0; }
                    catch (AlefError e) { out.flush(); err.println(e.format(src)); return 1; }
                }
                default: {
                    File f = new File(a0);
                    if (!f.exists()) { err.println("خطأ: الملف «" + a0 + "» غير موجود"); return 1; }
                    Interp in = new Interp(out);
                    in.args.addAll(Arrays.asList(args).subList(1, args.length));
                    in.baseDir = f.getAbsoluteFile().getParentFile();
                    return exec(in, Interp.readSource(f), f.getPath(), err);
                }
            }
        } finally {
            out.flush();
            err.flush();
        }
    }

    static int exec(Interp in, String src, String file, PrintStream err) {
        try {
            in.run(src, file);
            return 0;
        } catch (AlefError e) {
            in.out.flush();
            err.println(e.format(src));
            return 1;
        } catch (Interp.ExitSignal e) {
            return e.code;
        } catch (StackOverflowError e) {
            in.out.flush();
            err.println("خطأ: تجاوز عمق الاستدعاء الحد الأقصى. هل توجد دالة تستدعي نفسها بلا نهاية؟");
            return 1;
        }
    }

    static void help(PrintStream out) {
        out.println("Alef " + Interp.VERSION + " — لغة ألف: لغة عربية للبيانات تُكتب من اليمين لليسار");
        out.println();
        out.println("الاستخدام:");
        out.println("  alef                   الوضع التفاعلي (اكتب الأوامر مباشرة)");
        out.println("  alef ملف.alef          تشغيل برنامج");
        out.println("  alef --studio [ملف]    فتح استوديو ألف (محرر من اليمين لليسار)");
        out.println("  alef -e \"شفرة\"         تنفيذ سطر شفرة");
        out.println("  alef --check ملف.alef  فحص الأخطاء النحوية بدون تشغيل");
        out.println("  alef --test [مجلد]     تشغيل الاختبارات");
        out.println("  alef --version         رقم الإصدار");
    }

    // ---------------- الوضع التفاعلي ----------------

    static int repl(PrintStream out) throws IOException {
        Interp in = new Interp(out);
        in.repl = true;
        BufferedReader br = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        in.input = prompt -> {
            out.print(prompt);
            out.flush();
            try { return br.readLine(); } catch (IOException e) { return null; }
        };
        out.println("ألف " + Interp.VERSION + " — لغة البيانات العربية");
        out.println("اكتب «مساعدة()» لعرض الدوال، و«خروج» للخروج.");
        StringBuilder buf = new StringBuilder();
        while (true) {
            out.print(buf.length() == 0 ? "ألف> " : "...  ");
            out.flush();
            String line = br.readLine();
            if (line == null) break;
            if (buf.length() == 0) {
                String tl = line.trim();
                if (tl.equals("خروج") || tl.equals("exit") || tl.equals(".خروج") || tl.equals("quit")) break;
                if (tl.isEmpty()) continue;
            }
            buf.append(line).append('\n');
            String src = buf.toString();
            if (incomplete(src)) continue;
            buf.setLength(0);
            try {
                Object v = in.run(src, "<تفاعلي>");
                if (v != null) {
                    if (v instanceof Table) in.show(v);
                    else out.println(Ops.repr(v));
                }
            } catch (AlefError e) {
                out.println(e.format(null));
            } catch (Interp.ExitSignal e) {
                return e.code;
            } catch (StackOverflowError e) {
                out.println("خطأ: تجاوز عمق الاستدعاء الحد الأقصى");
            }
            out.flush();
        }
        out.println();
        return 0;
    }

    /** هل الشفرة غير مكتملة (قوس مفتوح أو نص لم يُغلق)؟ */
    static boolean incomplete(String src) {
        List<Token> toks;
        try { toks = new Lexer(src, "<تفاعلي>").lex(); }
        catch (AlefError e) { return e.getMessage().contains("لم يُغلق"); }
        int paren = 0, brace = 0, open = 0, close = 0;
        for (Token t : toks) {
            if (t.type != Token.Type.OP) continue;
            switch (t.text) {
                case "(": case "[": paren++; break;
                case ")": case "]": paren--; break;
                case "{": open++; break;
                case "}": close++; break;
                default: break;
            }
        }
        brace = open - close;
        if (paren > 0 || brace != 0) return true;
        if (toks.size() >= 2) {
            Token last = toks.get(toks.size() - 2);
            if (last.type == Token.Type.OP && Arrays.asList("=", "+", "-", "*", "/", ",", "=>", "&&", "||").contains(last.text)) return true;
            if (last.type == Token.Type.KW && Arrays.asList("و", "او", "والا").contains(last.text)) return true;
        }
        return false;
    }

    // ---------------- الاختبارات ----------------

    static int tests(File dir, PrintStream out, boolean update) throws IOException {
        File[] files = dir.listFiles((d, n) -> n.endsWith(".alef") || n.endsWith(".alam"));
        if (files == null || files.length == 0) { out.println("لا توجد اختبارات في " + dir); return 1; }
        Arrays.sort(files);
        int pass = 0, fail = 0;
        List<String> failures = new ArrayList<>();
        for (File f : files) {
            String actual = runCaptured(f);
            File exp = new File(f.getPath().replaceAll("\\.(alef|alam)$", ".out"));
            if (update) {
                Files.write(exp.toPath(), actual.getBytes(StandardCharsets.UTF_8));
                out.println("✎ " + f.getName());
                continue;
            }
            if (!exp.exists()) { out.println("? " + f.getName() + " (لا يوجد ملف .out)"); fail++; continue; }
            String expected = clean(new String(Files.readAllBytes(exp.toPath()), StandardCharsets.UTF_8));
            if (expected.equals(clean(actual))) { pass++; out.println("✓ " + f.getName()); }
            else {
                fail++;
                out.println("✗ " + f.getName());
                failures.add(f.getName() + "\n" + diff(expected, clean(actual)));
            }
        }
        if (update) return 0;
        for (String s : failures) out.println("\n--- " + s);
        out.println();
        out.println("النتيجة: " + pass + " نجح، " + fail + " فشل، من " + (pass + fail));
        return fail == 0 ? 0 : 1;
    }

    static String runCaptured(File f) throws IOException {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        PrintStream ps = new PrintStream(buf, true, "UTF-8");
        Interp in = new Interp(ps);
        in.baseDir = f.getAbsoluteFile().getParentFile();
        in.input = prompt -> null;
        String src = Interp.readSource(f);
        try { in.run(src, f.getName()); }
        catch (AlefError e) { ps.flush(); ps.println(e.format(src)); }
        catch (Interp.ExitSignal e) { /* انتهى */ }
        ps.flush();
        return new String(buf.toByteArray(), StandardCharsets.UTF_8);
    }

    static String clean(String s) {
        StringBuilder b = new StringBuilder();
        for (String line : s.replace("\r", "").split("\n", -1)) {
            int e = line.length();
            while (e > 0 && Character.isWhitespace(line.charAt(e - 1))) e--;
            b.append(line, 0, e).append('\n');
        }
        return b.toString().replaceAll("\n+$", "\n");
    }

    static String diff(String exp, String act) {
        String[] a = exp.split("\n", -1), b = act.split("\n", -1);
        for (int i = 0; i < Math.max(a.length, b.length); i++) {
            String x = i < a.length ? a[i] : "<لا شيء>", y = i < b.length ? b[i] : "<لا شيء>";
            if (!x.equals(y)) return "  السطر " + (i + 1) + ":\n  المتوقع: " + x + "\n  الفعلي:  " + y;
        }
        return "";
    }
}
