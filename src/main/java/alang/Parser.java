package alang;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import alang.Node.*;

/** المحلل النحوي: يبني شجرة البرنامج من الوحدات. */
public final class Parser {
    private final List<Token> toks;
    private final String src, file;
    private int p = 0;
    private final Deque<String> closers = new ArrayDeque<>();
    private boolean aggScan, sawAgg;

    private static final Set<String> ASSIGN_OPS = new HashSet<>(Arrays.asList("=", "+=", "-=", "*=", "/=", "%="));
    private static final Set<String> CMP_OPS = new HashSet<>(Arrays.asList("==", "!=", "<", ">", "<=", ">="));

    public Parser(String src, String file) {
        this(new Lexer(src, file).lex(), src, file);
    }

    Parser(List<Token> toks, String src, String file) {
        this.toks = toks; this.src = src; this.file = file;
    }

    // ---------------- أدوات ----------------

    private Token peek() { return toks.get(p); }
    private Token peek(int n) { return toks.get(Math.min(p + n, toks.size() - 1)); }
    private Token next() { Token t = toks.get(p); if (t.type != Token.Type.EOF) p++; return t; }
    private boolean atEnd() { return peek().type == Token.Type.EOF; }

    private AlangError err(Token t, String msg) { return new AlangError(msg, file, t.line, t.col); }

    private <T extends Node> T pos(T n, Token t) { n.line = t.line; n.col = t.col; n.file = file; return n; }

    private Token expectOp(String op, String context) {
        Token t = peek();
        if (t.op(op)) return next();
        String hint = "";
        if (op.equals(")") && t.op("=")) hint = " (هل تقصد == للمقارنة؟)";
        throw err(t, "توقعت «" + op + "» " + context + " لكن وجدت " + t.describe() + hint);
    }

    private String ident(String context) {
        Token t = peek();
        if (t.type == Token.Type.IDENT) return next().text;
        if (t.type == Token.Type.KW) throw err(t, "«" + t.text + "» كلمة محجوزة في اللغة ولا يمكن استخدامها " + context);
        throw err(t, "توقعت اسماً " + context + " لكن وجدت " + t.describe());
    }

    private void skipSemis() { while (peek().op(";")) next(); }

    private String textFrom(int startTok) {
        if (startTok >= p) return "";
        int s = toks.get(startTok).start, e = toks.get(p - 1).end;
        if (s < 0 || e > src.length() || s > e) return "";
        return src.substring(s, e).trim();
    }

    // ---------------- البرنامج والجمل ----------------

    public Block program() {
        Token first = peek();
        List<Stmt> l = new ArrayList<>();
        skipSemis();
        while (!atEnd()) {
            Token t = peek();
            if ((t.op("}") || t.op("{")) && isStrayCloser()) throw err(t, "قوس «" + t.text + "» زائد لا يقابله قوس مفتوح");
            l.add(statement());
            skipSemis();
        }
        return pos(new Block(l), first);
    }

    private boolean isStrayCloser() { return false; }

    private Stmt statement() {
        Token t = peek();
        if (t.type == Token.Type.KW) {
            switch (t.text) {
                case "عرف": case "ثابت": return varDecl();
                case "اذا": return ifStmt();
                case "طالما": { next(); Expr c = expression(); return pos(new While(c, body("بعد شرط «طالما»")), t); }
                case "لكل": return forStmt();
                case "دالة":
                    if (peek(1).type == Token.Type.IDENT && peek(2).op("(")) return funcDecl();
                    break;
                case "ارجع": { next(); return pos(new Return(hasValue() ? expression() : null), t); }
                case "توقف": next(); return pos(new Break(), t);
                case "استمر": next(); return pos(new Continue(), t);
                case "حاول": return tryStmt();
                case "ارم": { next(); return pos(new Throw(expression()), t); }
                case "استورد": {
                    next();
                    Token s = peek();
                    if (s.type != Token.Type.STR) throw err(s, "بعد «استورد» اكتب اسم الملف بين علامتي تنصيص، مثل: استورد \"مكتبة.alam\"");
                    next();
                    return pos(new Import(plainString(s)), t);
                }
                default: break;
            }
        }
        if (t.type == Token.Type.IDENT) {
            if (t.word("اضف") && peek(1).word("الي")) return insert();
            if (t.word("احذف") && peek(1).word("من")) return delete();
            if (t.word("حدث") && peek(1).type == Token.Type.IDENT && peek(2).word("اجعل")) return update();
            if (t.word("انشئ") && peek(1).word("جدول")) return createTable();
            if (t.word("كرر") && !peek(1).nl && !(peek(1).type == Token.Type.OP && ASSIGN_OPS.contains(peek(1).text)) && !peek(1).op("(")) return repeat();
            if (t.word("اطبع") && !peek(1).nl && peek(1).type != Token.Type.EOF && !peek(1).op("(")
                    && !(peek(1).type == Token.Type.OP && (ASSIGN_OPS.contains(peek(1).text) || peek(1).op(".") || peek(1).op("[")))) {
                next();
                List<Expr> args = new ArrayList<>();
                args.add(expression());
                while (peek().op(",")) { next(); args.add(expression()); }
                Ident callee = pos(new Ident(t.text), t);
                return pos(new ExprStmt(pos(new Call(callee, args), t)), t);
            }
        }
        if (t.op("{") || t.op("}")) return block();
        return simple();
    }

    private boolean hasValue() {
        Token t = peek();
        if (t.type == Token.Type.EOF || t.nl || t.op(";")) return false;
        if (!closers.isEmpty() && t.op(closers.peek())) return false;
        return true;
    }

    private Stmt simple() {
        Token t = peek();
        int start = p;
        Expr e = expression();
        if (peek().type == Token.Type.OP && ASSIGN_OPS.contains(peek().text)) {
            Token op = next();
            if (!(e instanceof Ident || e instanceof Index || e instanceof Member))
                throw err(op, "الجهة اليمنى من «" + op.text + "» يجب أن تكون اسم متغير، لكنها: " + textFrom(start));
            Expr v = expression();
            return pos(new Assign(e, op.text, v), t);
        }
        return pos(new ExprStmt(e), t);
    }

    private Stmt varDecl() {
        Token t = next();
        boolean isConst = t.text.equals("ثابت");
        List<String> names = new ArrayList<>();
        List<Expr> inits = new ArrayList<>();
        do {
            names.add(ident("بعد «" + t.text + "»"));
            if (peek().op("=")) { next(); inits.add(expression()); }
            else {
                if (isConst) throw err(peek(), "الثابت يحتاج قيمة: ثابت " + names.get(names.size() - 1) + " = ...");
                inits.add(null);
            }
            if (!peek().op(",")) break;
            next();
        } while (true);
        return pos(new VarDecl(names, inits, isConst), t);
    }

    private Stmt ifStmt() {
        Token t = next();
        List<Expr> conds = new ArrayList<>();
        List<Stmt> bodies = new ArrayList<>();
        conds.add(expression());
        bodies.add(body("بعد شرط «اذا»"));
        Stmt elseBody = null;
        while (true) {
            int save = p;
            skipSemis();
            if (!peek().kw("والا")) { p = save; break; }
            next();
            if (peek().kw("اذا")) {
                next();
                conds.add(expression());
                bodies.add(body("بعد شرط «وإلا اذا»"));
            } else {
                elseBody = body("بعد «وإلا»");
                break;
            }
        }
        return pos(new If(conds, bodies, elseBody), t);
    }

    private Stmt forStmt() {
        Token t = next();
        if (peek().op("(") && isCStyleFor()) {
            next();
            Stmt init = null; Expr cond = null; Stmt update = null;
            if (!peek().op(";")) init = peek().kw("عرف") ? varDecl() : simple();
            expectOp(";", "بعد بداية «لكل»");
            if (!peek().op(";")) cond = expression();
            expectOp(";", "بعد شرط «لكل»");
            if (!peek().op(")")) update = simple();
            expectOp(")", "في نهاية رأس «لكل»");
            return pos(new ForC(init, cond, update, body("بعد «لكل»")), t);
        }
        boolean paren = false;
        if (peek().op("(")) { next(); paren = true; }
        String a = ident("بعد «لكل»"), b = null;
        if (peek().op(",")) { next(); b = ident("بعد الفاصلة في «لكل»"); }
        if (!(peek().word("في") || peek().word("من")))
            throw err(peek(), "بعد اسم المتغير في «لكل» اكتب «في»، مثل: لكل س في القائمة");
        next();
        Expr it = expression();
        if (paren) expectOp(")", "في نهاية رأس «لكل»");
        return pos(new ForIn(a, b, it, body("بعد «لكل»")), t);
    }

    private boolean isCStyleFor() {
        int depth = 0;
        for (int i = p; i < toks.size(); i++) {
            Token t = toks.get(i);
            if (t.type == Token.Type.EOF) return false;
            if (t.op("(") || t.op("[")) depth++;
            else if (t.op(")") || t.op("]")) { depth--; if (depth == 0) return false; }
            else if (t.op(";") && depth == 1) return true;
        }
        return false;
    }

    private Stmt repeat() {
        Token t = next();
        Expr n = expression();
        if (peek().word("مرات") || peek().word("مرة") || peek().word("مره")) next();
        return pos(new Repeat(n, body("بعد «كرر»")), t);
    }

    private Stmt funcDecl() {
        Token t = next();
        String name = ident("بعد «دالة»");
        Lambda fn = lambdaRest(name, t);
        return pos(new FuncDecl(fn), t);
    }

    private Lambda lambdaRest(String name, Token t) {
        List<String> params = new ArrayList<>();
        List<Expr> defaults = new ArrayList<>();
        params(params, defaults);
        boolean sa = aggScan, ss = sawAgg;
        aggScan = false;
        try {
            if (peek().op("=>")) { next(); return pos(new Lambda(name, params, defaults, null, expression()), t); }
            return pos(new Lambda(name, params, defaults, blockStrict("بعد معاملات الدالة"), null), t);
        } finally { aggScan = sa; sawAgg = ss; }
    }

    private void params(List<String> params, List<Expr> defaults) {
        expectOp("(", "قبل معاملات الدالة");
        while (!peek().op(")")) {
            params.add(ident("كمعامل للدالة"));
            if (peek().op("=")) { next(); defaults.add(expression()); } else defaults.add(null);
            if (peek().op(",")) next();
            else if (!peek().op(")")) throw err(peek(), "توقعت «،» أو «)» في معاملات الدالة لكن وجدت " + peek().describe());
        }
        next();
    }

    private Stmt tryStmt() {
        Token t = next();
        Block b = blockStrict("بعد «حاول»");
        String var = null; Block h = null, f = null;
        int save = p;
        skipSemis();
        if (peek().kw("امسك")) {
            next();
            if (peek().op("(")) { next(); var = ident("بعد «امسك»"); expectOp(")", "بعد اسم الخطأ"); }
            else if (peek().type == Token.Type.IDENT) var = next().text;
            h = blockStrict("بعد «امسك»");
            save = p;
            skipSemis();
        }
        if (peek().kw("اخيرا")) { next(); f = blockStrict("بعد «أخيرا»"); }
        else p = save;
        if (h == null && f == null) throw err(peek(), "«حاول» تحتاج «امسك» أو «أخيرا» بعدها");
        return pos(new Try(b, var, h, f), t);
    }

    /** هدف أوامر الجداول: اسم، أو اسم.حقل (بدون [ ] حتى لا تختلط بالقيم). */
    private Expr tableTarget() {
        Token t = peek();
        Expr e;
        if (t.op("(")) { next(); e = expression(); expectOp(")", "لإغلاق القوس"); }
        else e = pos(new Ident(ident("كاسم للجدول")), t);
        while (peek().op(".") && peek(1).type == Token.Type.IDENT) { Token d = next(); e = pos(new Member(e, next().text), d); }
        e.text = t.text;
        return e;
    }

    private Stmt insert() {
        Token t = next(); next();
        Expr table = tableTarget();
        Expr value = expression();
        return pos(new Insert(table, value), t);
    }

    private Stmt delete() {
        Token t = next(); next();
        Expr table = tableTarget();
        Expr where = null;
        if (peek().word("حيث")) { next(); where = expression(); }
        return pos(new Delete(table, where), t);
    }

    private Stmt update() {
        Token t = next();
        Update u = pos(new Update(tableTarget()), t);
        next(); // اجعل
        do {
            u.cols.add(ident("كاسم عمود بعد «اجعل»"));
            expectOp("=", "بعد اسم العمود في «حدث»");
            u.values.add(expression());
            if (!peek().op(",")) break;
            next();
        } while (true);
        if (peek().word("حيث")) { next(); u.where = expression(); }
        return u;
    }

    private Stmt createTable() {
        Token t = next(); next();
        String name = ident("كاسم للجدول");
        List<String> cols = new ArrayList<>();
        expectOp("(", "بعد اسم الجدول");
        while (!peek().op(")")) {
            Token c = peek();
            if (c.type == Token.Type.STR) { next(); cols.add(plainString(c)); }
            else cols.add(ident("كاسم عمود"));
            if (peek().op(",")) next();
            else if (!peek().op(")")) throw err(peek(), "توقعت «،» أو «)» بين أسماء الأعمدة");
        }
        next();
        return pos(new CreateTable(name, cols), t);
    }

    /** جسم الشرط أو الحلقة: كتلة بين قوسين، أو جملة واحدة. */
    private Stmt body(String context) {
        Token t = peek();
        if (t.op("{") || t.op("}")) return block();
        if (t.op(":")) next();
        if (atEnd()) throw err(t, "توقعت «{» " + context);
        Stmt s = statement();
        List<Stmt> l = new ArrayList<>();
        l.add(s);
        return pos(new Block(l), t);
    }

    private Block blockStrict(String context) {
        Token t = peek();
        if (!(t.op("{") || t.op("}"))) throw err(t, "توقعت «{» " + context + " لكن وجدت " + t.describe());
        return block();
    }

    /** كتلة: {...} أو بالاتجاه المعكوس }...{ كما تظهر في المحررات من اليمين لليسار. */
    private Block block() {
        Token open = next();
        String closer = open.text.equals("{") ? "}" : "{";
        closers.push(closer);
        List<Stmt> l = new ArrayList<>();
        skipSemis();
        while (!peek().op(closer)) {
            if (atEnd()) throw err(open, "القوس «" + open.text + "» المفتوح في السطر " + open.line + " لم يُغلق. ينقصه «" + closer + "»");
            l.add(statement());
            skipSemis();
        }
        next();
        closers.pop();
        return pos(new Block(l), open);
    }

    // ---------------- التعابير ----------------

    public Expr expression() {
        int start = p;
        Expr e = ternary();
        if (e.text == null) e.text = textFrom(start);
        return e;
    }

    /** يحلّل تعبيراً واحداً كاملاً (لأجزاء النصوص {}). */
    Expr expressionOnly() {
        Expr e = expression();
        if (!atEnd()) throw err(peek(), "لم أفهم «" + peek().text + "» داخل التعبير");
        return e;
    }

    private Expr ternary() {
        Expr c = or();
        if (peek().op("?")) {
            Token t = next();
            Expr a = expression();
            expectOp(":", "في التعبير الشرطي ؟ :");
            Expr b = expression();
            return pos(new Ternary(c, a, b), t);
        }
        return c;
    }

    private Expr or() {
        Expr l = and();
        while (peek().kw("او") || peek().op("||")) { Token t = next(); l = pos(new Logical(false, l, and()), t); }
        return l;
    }

    private Expr and() {
        Expr l = not();
        while (peek().kw("و") || peek().op("&&")) { Token t = next(); l = pos(new Logical(true, l, not()), t); }
        return l;
    }

    private Expr not() {
        if (peek().kw("ليس")) { Token t = next(); return pos(new Unary("!", not()), t); }
        return comparison();
    }

    private Expr comparison() {
        Expr l = additive();
        while (true) {
            Token t = peek();
            if (t.type == Token.Type.OP && CMP_OPS.contains(t.text)) { next(); l = pos(new Binary(t.text, l, additive()), t); }
            else if (t.word("في")) { next(); l = pos(new In(l, additive(), false), t); }
            else if (t.word("بين")) { next(); l = between(l, t, false); }
            else if (t.word("يشبه")) { next(); l = pos(new Like(l, additive(), false), t); }
            else if (t.kw("ليس") && peek(1).word("في")) { next(); next(); l = pos(new In(l, additive(), true), t); }
            else if (t.kw("ليس") && peek(1).word("بين")) { next(); next(); l = between(l, t, true); }
            else if (t.kw("ليس") && peek(1).word("يشبه")) { next(); next(); l = pos(new Like(l, additive(), true), t); }
            else break;
        }
        return l;
    }

    private Expr between(Expr x, Token t, boolean neg) {
        Expr lo = additive();
        if (!peek().kw("و")) throw err(peek(), "«بين» تُكتب هكذا: س بين ١ و ١٠");
        next();
        Expr hi = additive();
        return pos(new Between(x, lo, hi, neg), t);
    }

    private Expr additive() {
        Expr l = mult();
        while (peek().op("+") || peek().op("-")) { Token t = next(); l = pos(new Binary(t.text, l, mult()), t); }
        return l;
    }

    private Expr mult() {
        Expr l = unary();
        while (peek().op("*") || peek().op("/") || peek().op("%")) { Token t = next(); l = pos(new Binary(t.text, l, unary()), t); }
        return l;
    }

    private Expr unary() {
        Token t = peek();
        if (t.op("-")) { next(); Expr e = unary(); if (e instanceof Lit && Ops.isNum(((Lit) e).value)) return pos(new Lit(Ops.neg(((Lit) e).value)), t); return pos(new Unary("-", e), t); }
        if (t.op("+")) { next(); return pos(new Unary("+", unary()), t); }
        if (t.op("!")) { next(); return pos(new Unary("!", unary()), t); }
        return power();
    }

    private Expr power() {
        Expr b = postfix();
        if (peek().op("^")) { Token t = next(); return pos(new Binary("^", b, unary()), t); }
        return b;
    }

    private Expr postfix() {
        int start = p;
        Expr e = primary();
        while (true) {
            Token t = peek();
            if (t.op("(") && !t.nl) {
                List<Expr> args = args();
                if (e instanceof Ident && aggScan && Query.AGGREGATES.contains(Text.norm(((Ident) e).name))) sawAgg = true;
                e = pos(new Call(e, args), t);
            } else if (t.op("[") && !t.nl) {
                next();
                if (peek().op(":")) {
                    next();
                    Expr to = peek().op("]") ? null : expression();
                    expectOp("]", "في نهاية التقطيع");
                    e = pos(new Slice(e, null, to), t);
                } else {
                    Expr i = expression();
                    if (peek().op(":")) {
                        next();
                        Expr to = peek().op("]") ? null : expression();
                        expectOp("]", "في نهاية التقطيع");
                        e = pos(new Slice(e, i, to), t);
                    } else {
                        expectOp("]", "بعد الفهرس");
                        e = pos(new Index(e, i), t);
                    }
                }
            } else if (t.op(".") && peek(1).type == Token.Type.IDENT) {
                next();
                e = pos(new Member(e, next().text), t);
            } else break;
            e.text = textFrom(start);
        }
        return e;
    }

    private List<Expr> args() {
        Token open = next();
        List<Expr> l = new ArrayList<>();
        boolean sa = aggScan;
        while (!peek().op(")")) {
            if (atEnd()) throw err(open, "القوس «(» في السطر " + open.line + " لم يُغلق");
            l.add(expression());
            if (peek().op(",")) next();
            else if (!peek().op(")")) {
                Token bad = peek();
                throw err(bad, "توقعت «،» أو «)» بين معاملات الدالة لكن وجدت " + bad.describe() + (bad.op("=") ? " (هل تقصد == للمقارنة؟)" : ""));
            }
        }
        aggScan = sa;
        next();
        return l;
    }

    private Expr primary() {
        Token t = peek();
        switch (t.type) {
            case NUM: next(); return pos(new Lit(t.value), t);
            case STR: next(); return template(t);
            case KW:
                switch (t.text) {
                    case "صح": next(); return pos(new Lit(true), t);
                    case "خطأ": next(); return pos(new Lit(false), t);
                    case "فارغ": next(); return pos(new Lit(null), t);
                    case "اختر": return select();
                    case "دالة": {
                        next();
                        String name = peek().type == Token.Type.IDENT ? next().text : null;
                        return lambdaRest(name, t);
                    }
                    default: throw err(t, "لم أتوقع الكلمة «" + t.text + "» هنا");
                }
            case IDENT:
                if (peek(1).op("=>")) {
                    next(); next();
                    List<String> ps = new ArrayList<>(); ps.add(t.text);
                    List<Expr> ds = new ArrayList<>(); ds.add(null);
                    return arrowBody(ps, ds, t);
                }
                next();
                return pos(new Ident(t.text), t);
            case OP:
                if (t.op("(")) {
                    if (isArrowParams()) {
                        List<String> ps = new ArrayList<>(); List<Expr> ds = new ArrayList<>();
                        params(ps, ds);
                        expectOp("=>", "بعد معاملات الدالة السهمية");
                        return arrowBody(ps, ds, t);
                    }
                    next();
                    int start = p;
                    Expr e = expression();
                    expectOp(")", "لإغلاق القوس");
                    if (e.text == null || e.text.isEmpty()) e.text = textFrom(start);
                    return e;
                }
                if (t.op("[")) {
                    next();
                    List<Expr> items = new ArrayList<>();
                    while (!peek().op("]")) {
                        if (atEnd()) throw err(t, "القوس «[» في السطر " + t.line + " لم يُغلق");
                        items.add(expression());
                        if (peek().op(",")) next();
                        else if (!peek().op("]")) throw err(peek(), "توقعت «،» أو «]» في القائمة لكن وجدت " + peek().describe());
                    }
                    next();
                    return pos(new ListLit(items), t);
                }
                if (t.op("{")) return dict();
                break;
            default: break;
        }
        if (t.type == Token.Type.EOF) throw err(t, "انتهى الملف بينما كنت أتوقع قيمة أو تعبيراً");
        throw err(t, "لم أفهم " + t.describe() + " هنا. توقعت قيمة أو تعبيراً");
    }

    private Expr arrowBody(List<String> ps, List<Expr> ds, Token t) {
        boolean sa = aggScan, ss = sawAgg;
        aggScan = false;
        try {
            if (peek().op("{") || peek().op("}")) return pos(new Lambda(null, ps, ds, block(), null), t);
            return pos(new Lambda(null, ps, ds, null, expression()), t);
        } finally { aggScan = sa; sawAgg = ss; }
    }

    private boolean isArrowParams() {
        int depth = 0;
        for (int i = p; i < toks.size(); i++) {
            Token t = toks.get(i);
            if (t.type == Token.Type.EOF) return false;
            if (t.op("(")) depth++;
            else if (t.op(")")) { depth--; if (depth == 0) return toks.get(Math.min(i + 1, toks.size() - 1)).op("=>"); }
        }
        return false;
    }

    private Expr dict() {
        Token open = next();
        List<Expr> keys = new ArrayList<>(), vals = new ArrayList<>();
        while (!peek().op("}")) {
            if (atEnd()) throw err(open, "القوس «{» في السطر " + open.line + " لم يُغلق");
            Token k = peek();
            if (k.type == Token.Type.IDENT || k.type == Token.Type.KW) { next(); keys.add(pos(new Lit(k.text), k)); }
            else if (k.type == Token.Type.STR) { next(); keys.add(template(k)); }
            else if (k.type == Token.Type.NUM) { next(); keys.add(pos(new Lit(k.value), k)); }
            else if (k.op("[")) { next(); keys.add(expression()); expectOp("]", "بعد المفتاح"); }
            else throw err(k, "توقعت مفتاحاً في القاموس لكن وجدت " + k.describe());
            expectOp(":", "بعد مفتاح القاموس");
            vals.add(expression());
            if (peek().op(",")) next();
            else if (!peek().op("}")) throw err(peek(), "توقعت «،» أو «}» في القاموس لكن وجدت " + peek().describe());
        }
        next();
        return pos(new DictLit(keys, vals), open);
    }

    @SuppressWarnings("unchecked")
    private Expr template(Token t) {
        List<Object> parts = (List<Object>) t.value;
        if (parts.size() == 1 && parts.get(0) instanceof String) return pos(new Lit(parts.get(0)), t);
        List<Object> out = new ArrayList<>();
        for (Object o : parts) {
            if (o instanceof String) out.add(o);
            else {
                Lexer.Part part = (Lexer.Part) o;
                Parser sub = new Parser(new Lexer(part.src, file, part.line, part.col).lex(), part.src, file);
                out.add(sub.expressionOnly());
            }
        }
        return pos(new Template(out), t);
    }

    @SuppressWarnings("unchecked")
    private String plainString(Token t) {
        List<Object> parts = (List<Object>) t.value;
        StringBuilder b = new StringBuilder();
        for (Object o : parts) {
            if (!(o instanceof String)) throw err(t, "هنا يجب أن يكون النص ثابتاً بدون {}");
            b.append(o);
        }
        return b.toString();
    }

    // ---------------- الاستعلامات ----------------

    private Expr select() {
        Token t = next();
        Select q = pos(new Select(), t);
        boolean sa = aggScan, ss = sawAgg;
        try {
            aggScan = true; sawAgg = false;
            if (peek().word("مميز")) { next(); q.distinct = true; }
            boolean more = true;
            if (peek().op("*")) {
                next(); q.star = true;
                more = peek().op(",");
                if (more) next();
            }
            while (more) {
                Expr e = expression();
                String name = null;
                if (peek().word("باسم")) { next(); name = nameToken("بعد «باسم»"); }
                q.items.add(e); q.names.add(name);
                more = peek().op(",");
                if (more) next();
            }
            if (peek().word("من")) {
                next();
                q.source = sourceExpr();
                if (peek().word("باسم")) { next(); q.alias = nameToken("بعد «باسم»"); }
                else if (q.source instanceof Ident) q.alias = ((Ident) q.source).name;
                while (peek().word("اربط")) {
                    Token jt = next();
                    Join j = new Join();
                    if (peek().word("يسار") || peek().word("يسارا")) { next(); j.left = true; }
                    j.source = sourceExpr();
                    if (peek().word("باسم")) { next(); j.alias = nameToken("بعد «باسم»"); }
                    else if (j.source instanceof Ident) j.alias = ((Ident) j.source).name;
                    else j.alias = "ج" + (q.joins.size() + 2);
                    if (!peek().word("علي")) throw err(peek(), "بعد «اربط» اكتب شرط الربط بـ «على»، مثل: اربط المدن على الطلاب.المدينة == المدن.الاسم");
                    next();
                    aggScan = false;
                    j.cond = expression();
                    aggScan = true;
                    q.joins.add(j);
                    if (jt == null) break;
                }
            }
            while (true) {
                Token c = peek();
                if (c.word("حيث")) { next(); aggScan = false; q.where = expression(); aggScan = true; }
                else if ((c.word("جمع") || c.word("صنف") || c.word("جمّع")) && peek(1).word("حسب")) {
                    next(); next();
                    do { q.groupBy.add(expression()); if (!peek().op(",")) break; next(); } while (true);
                }
                else if (c.word("بشرط")) { next(); q.having = expression(); }
                else if (c.word("رتب") && peek(1).word("حسب")) {
                    next(); next();
                    do {
                        q.orderBy.add(expression());
                        boolean d = false;
                        if (peek().word("تنازليا") || peek().word("تنازلي")) { next(); d = true; }
                        else if (peek().word("تصاعديا") || peek().word("تصاعدي")) next();
                        q.desc.add(d);
                        if (!peek().op(",")) break;
                        next();
                    } while (true);
                }
                else if (c.word("حد")) { next(); q.limit = expression(); }
                else if (c.word("تخطي")) { next(); q.offset = expression(); }
                else break;
            }
            q.hasAgg = sawAgg;
            q.text = textFrom(toks.indexOf(t));
            return q;
        } finally { aggScan = sa; sawAgg = ss; }
    }

    private Expr sourceExpr() {
        boolean sa = aggScan;
        aggScan = false;
        try { return postfix(); } finally { aggScan = sa; }
    }

    private String nameToken(String context) {
        Token t = peek();
        if (t.type == Token.Type.STR) { next(); return plainString(t); }
        if (t.type == Token.Type.IDENT || t.type == Token.Type.KW) { next(); return t.text; }
        throw err(t, "توقعت اسماً " + context + " لكن وجدت " + t.describe());
    }
}
