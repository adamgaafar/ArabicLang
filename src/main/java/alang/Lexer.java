package alang;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** المحلل اللفظي: يحوّل نص البرنامج إلى وحدات. */
public final class Lexer {

    /** جزء تعبير داخل نص مثل "مرحبا {الاسم}". */
    public static final class Part {
        public final String src; public final int line, col;
        Part(String src, int line, int col) { this.src = src; this.line = line; this.col = col; }
    }

    /** الكلمات المحجوزة: الصيغة الموحّدة ← الصيغة القياسية. */
    public static final Map<String, String> KEYWORDS = new HashMap<>();
    static {
        String[][] k = {
            {"عرف", "عرف"}, {"ثابت", "ثابت"},
            {"اذا", "اذا"}, {"والا", "والا"}, {"وإلا", "والا"},
            {"طالما", "طالما"}, {"لكل", "لكل"}, {"توقف", "توقف"}, {"استمر", "استمر"},
            {"دالة", "دالة"}, {"داله", "دالة"}, {"ارجع", "ارجع"},
            {"صح", "صح"}, {"خطا", "خطأ"}, {"فارغ", "فارغ"}, {"عدم", "فارغ"},
            {"و", "و"}, {"او", "او"}, {"ليس", "ليس"},
            {"حاول", "حاول"}, {"امسك", "امسك"}, {"اخيرا", "اخيرا"}, {"ارم", "ارم"},
            {"استورد", "استورد"}, {"اختر", "اختر"},
        };
        for (String[] p : k) KEYWORDS.put(Text.norm(p[0]), p[1]);
    }

    private final String src;
    private final String file;
    private int pos = 0, line, col;
    private boolean nl = true;
    private final List<Token> out = new ArrayList<>();

    public Lexer(String src, String file) { this(src, file, 1, 1); }

    public Lexer(String src, String file, int line, int col) {
        this.src = src; this.file = file; this.line = line; this.col = col;
    }

    private AlangError err(String msg, int l, int c) { return new AlangError(msg, file, l, c); }

    private char peek(int o) { int p = pos + o; return p < src.length() ? src.charAt(p) : '\0'; }

    private char advance() {
        char c = src.charAt(pos++);
        if (c == '\n') { line++; col = 1; } else col++;
        return c;
    }

    public List<Token> lex() {
        while (true) {
            skipSpace();
            if (pos >= src.length()) break;
            int sl = line, sc = col, sp = pos;
            char c = peek(0);
            if (Text.isDigit(c)) number(sl, sc, sp);
            else if (c == '"' || c == '«' || c == '\'' || c == '“' || c == '”') string(sl, sc, sp);
            else if (Character.isLetter(c) || c == '_' || Character.isHighSurrogate(c)) ident(sl, sc, sp);
            else operator(sl, sc, sp);
        }
        out.add(new Token(Token.Type.EOF, "", null, line, col, pos, pos, true));
        return out;
    }

    private void add(Token.Type t, String text, Object v, int l, int c, int s) {
        out.add(new Token(t, text, v, l, c, s, pos, nl));
        nl = false;
    }

    private void skipSpace() {
        while (pos < src.length()) {
            char c = peek(0);
            if (c == '\n') { nl = true; advance(); }
            else if (c == ' ' || c == '\t' || c == '\r' || c == '\u00A0' || c == '\uFEFF'
                    || c == '\u200E' || c == '\u200F' || c == '\u061C' || c == '\u200B') advance();
            else if (c == '#' || (c == '/' && peek(1) == '/')) {
                while (pos < src.length() && peek(0) != '\n') advance();
            } else if (c == '/' && peek(1) == '*') {
                int l = line, cc = col;
                advance(); advance();
                while (!(peek(0) == '*' && peek(1) == '/')) {
                    if (pos >= src.length()) throw err("تعليق متعدد الأسطر لم يُغلق (ينقصه */)", l, cc);
                    advance();
                }
                advance(); advance();
            } else break;
        }
    }

    private void number(int l, int c, int s) {
        StringBuilder b = new StringBuilder();
        boolean dot = false;
        while (pos < src.length()) {
            char ch = peek(0);
            if (Text.isDigit(ch)) b.append(Text.toAscii(advance()));
            else if (ch == '_' && Text.isDigit(peek(1))) advance();
            else if ((ch == '.' || ch == '٫') && !dot && Text.isDigit(peek(1))) { dot = true; advance(); b.append('.'); }
            else break;
        }
        if (pos < src.length() && (peek(0) == 'e' || peek(0) == 'E') && (Text.isDigit(peek(1)) || ((peek(1) == '-' || peek(1) == '+') && Text.isDigit(peek(2))))) {
            dot = true;
            b.append(advance());
            if (peek(0) == '-' || peek(0) == '+') b.append(advance());
            while (Text.isDigit(peek(0))) b.append(Text.toAscii(advance()));
        }
        String t = b.toString();
        Object v;
        if (dot) v = Double.parseDouble(t);
        else {
            try { v = Long.parseLong(t); } catch (NumberFormatException e) { v = Double.parseDouble(t); }
        }
        add(Token.Type.NUM, src.substring(s, pos), v, l, c, s);
    }

    private void ident(int l, int c, int s) {
        while (pos < src.length()) {
            char ch = peek(0);
            if (Character.isLetterOrDigit(ch) || ch == '_' || ch == 'ـ' || Text.isMark(ch) || Character.isSurrogate(ch)) advance();
            else break;
        }
        String text = src.substring(s, pos);
        String kw = KEYWORDS.get(Text.norm(text));
        if (kw != null) add(Token.Type.KW, kw, null, l, c, s);
        else add(Token.Type.IDENT, text, null, l, c, s);
    }

    private void string(int l, int c, int s) {
        char open = advance();
        char close = open == '«' ? '»' : (open == '“' ? '”' : (open == '”' ? '“' : open));
        boolean interp = open != '\'';
        List<Object> parts = new ArrayList<>();
        StringBuilder b = new StringBuilder();
        while (true) {
            if (pos >= src.length()) throw err("نص لم يُغلق (ينقصه علامة " + close + ")", l, c);
            char ch = peek(0);
            if (ch == close) { advance(); break; }
            if (ch == '\\') {
                advance();
                if (pos >= src.length()) throw err("نص لم يُغلق", l, c);
                char e = advance();
                switch (e) {
                    case 'n': b.append('\n'); break;
                    case 't': b.append('\t'); break;
                    case 'r': b.append('\r'); break;
                    case '0': b.append('\0'); break;
                    case 'u': {
                        if (pos + 4 > src.length()) throw err("رمز يونيكود غير صالح", line, col);
                        String hex = src.substring(pos, pos + 4);
                        for (int i = 0; i < 4; i++) advance();
                        try { b.append((char) Integer.parseInt(hex, 16)); } catch (NumberFormatException ex) { throw err("رمز يونيكود غير صالح: " + hex, line, col); }
                        break;
                    }
                    default: b.append(e);
                }
                continue;
            }
            if (interp && ch == '{' && looksLikeExpr()) {
                int el = line, ec = col;
                advance();
                int start = pos, depth = 1;
                while (true) {
                    if (pos >= src.length()) throw err("تعبير داخل النص لم يُغلق (ينقصه })", el, ec);
                    char d = peek(0);
                    if (d == '"' || d == '\'' || d == '«') {
                        char q = advance(); char qc = q == '«' ? '»' : q;
                        while (pos < src.length() && peek(0) != qc) { if (peek(0) == '\\') advance(); advance(); }
                        if (pos < src.length()) advance();
                        continue;
                    }
                    if (d == '{') depth++;
                    else if (d == '}') { depth--; if (depth == 0) break; }
                    advance();
                }
                String inner = src.substring(start, pos);
                advance();
                if (b.length() > 0) { parts.add(b.toString()); b.setLength(0); }
                if (inner.trim().isEmpty()) throw err("تعبير فارغ داخل النص: {}", el, ec);
                parts.add(new Part(inner, el, ec + 1));
                continue;
            }
            b.append(advance());
        }
        if (b.length() > 0 || parts.isEmpty()) parts.add(b.toString());
        add(Token.Type.STR, src.substring(s, pos), parts, l, c, s);
    }

    /** «{» تبدأ تعبيراً، إلا إذا تلاها " أو \ أو : (مثل نص JSON). */
    private boolean looksLikeExpr() {
        int k = pos + 1;
        while (k < src.length() && (src.charAt(k) == ' ' || src.charAt(k) == '\t')) k++;
        if (k >= src.length()) return true;
        char c = src.charAt(k);
        return !(c == '"' || c == '\\' || c == ':' || c == '}' || c == '\n' || c == '\r');
    }

    private static final String[] OPS3 = {"...", "**="};
    private static final String[] OPS2 = {"==", "!=", "<=", ">=", "=>", "&&", "||", "+=", "-=", "*=", "/=", "%=", "**", "<>"};

    private void operator(int l, int c, int s) {
        for (String o : OPS2) {
            if (src.startsWith(o, pos)) {
                advance(); advance();
                String t = o;
                if (t.equals("**")) t = "^";
                else if (t.equals("<>")) t = "!=";
                add(Token.Type.OP, t, null, l, c, s);
                return;
            }
        }
        char ch = advance();
        String t;
        switch (ch) {
            case '،': case ',': t = ","; break;
            case '؛': case ';': t = ";"; break;
            case '٪': case '%': t = "%"; break;
            case '×': case '*': t = "*"; break;
            case '÷': case '/': t = "/"; break;
            case '≠': t = "!="; break;
            case '≤': t = "<="; break;
            case '≥': t = ">="; break;
            case '؟': case '?': t = "?"; break;
            case '−': case '-': t = "-"; break;
            case '+': case '^': case '<': case '>': case '=': case '!': case '(': case ')':
            case '[': case ']': case '{': case '}': case '.': case ':':
                t = String.valueOf(ch); break;
            default:
                throw err("رمز غير معروف: '" + ch + "'", l, c);
        }
        add(Token.Type.OP, t, null, l, c, s);
    }
}
