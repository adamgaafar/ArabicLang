package alang;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** شجرة البرنامج: كل عقدة تعرف كيف تُنفَّذ. */
public abstract class Node {
    public int line, col;
    public String file;

    AlangError at(AlangError e) { return e.at(file, line, col); }

    // =====================================================================
    // التعابير
    // =====================================================================

    public abstract static class Expr extends Node {
        /** نص التعبير كما كُتب (يُستخدم لتسمية الأعمدة). */
        public String text;
        public abstract Object eval(Interp in, Env env);
    }

    public static final class Lit extends Expr {
        final Object value;
        Lit(Object v) { value = v; }
        @Override public Object eval(Interp in, Env env) { return value; }
    }

    public static final class Template extends Expr {
        final List<Object> parts;
        Template(List<Object> parts) { this.parts = parts; }
        @Override public Object eval(Interp in, Env env) {
            StringBuilder b = new StringBuilder();
            for (Object p : parts) b.append(p instanceof String ? (String) p : Ops.str(((Expr) p).eval(in, env)));
            return b.toString();
        }
    }

    public static final class Ident extends Expr {
        final String name;
        Ident(String n) { name = n; }
        @Override public Object eval(Interp in, Env env) {
            Object v = env.lookup(name);
            if (v == Env.MISSING) throw at(new AlangError(in.undefinedMessage(name, env)));
            return v;
        }
    }

    public static final class ListLit extends Expr {
        final List<Expr> items;
        ListLit(List<Expr> i) { items = i; }
        @Override public Object eval(Interp in, Env env) {
            List<Object> l = new ArrayList<>(items.size());
            for (Expr e : items) l.add(e.eval(in, env));
            return l;
        }
    }

    public static final class DictLit extends Expr {
        final List<Expr> keys, values;
        DictLit(List<Expr> k, List<Expr> v) { keys = k; values = v; }
        @Override public Object eval(Interp in, Env env) {
            Map<Object, Object> m = new LinkedHashMap<>();
            for (int i = 0; i < keys.size(); i++) m.put(Ops.key(keys.get(i).eval(in, env)), values.get(i).eval(in, env));
            return m;
        }
    }

    public static final class Unary extends Expr {
        final String op; final Expr e;
        Unary(String op, Expr e) { this.op = op; this.e = e; }
        @Override public Object eval(Interp in, Env env) {
            Object v = e.eval(in, env);
            try {
                switch (op) {
                    case "-": return Ops.neg(v);
                    case "+": Ops.dbl(v, "القيمة"); return v;
                    default: return !Ops.truthy(v);
                }
            } catch (AlangError x) { throw at(x); }
        }
    }

    public static final class Binary extends Expr {
        final String op; final Expr l, r;
        Binary(String op, Expr l, Expr r) { this.op = op; this.l = l; this.r = r; }
        @Override public Object eval(Interp in, Env env) {
            Object a = l.eval(in, env), b = r.eval(in, env);
            try {
                return apply(op, a, b);
            } catch (AlangError x) { throw at(x); }
        }
        static Object apply(String op, Object a, Object b) {
            if (a == null || b == null) {
                // مثل SQL: القيمة الفارغة في الحساب تعطي فارغاً، وفي المقارنة تعطي خطأ
                switch (op) {
                    case "-": case "*": case "/": case "%": case "^": return null;
                    case "+": if (a instanceof String || b instanceof String) break; return null;
                    case "<": case ">": case "<=": case ">=": return false;
                    default: break;
                }
            }
            switch (op) {
                case "+": return Ops.add(a, b);
                case "-": return Ops.sub(a, b);
                case "*": return Ops.mul(a, b);
                case "/": return Ops.div(a, b);
                case "%": return Ops.mod(a, b);
                case "^": return Ops.pow(a, b);
                case "==": return Ops.eq(a, b);
                case "!=": return !Ops.eq(a, b);
                case "<": return Ops.order(a, b, op) < 0;
                case ">": return Ops.order(a, b, op) > 0;
                case "<=": return Ops.order(a, b, op) <= 0;
                case ">=": return Ops.order(a, b, op) >= 0;
                default: throw new AlangError("عملية غير معروفة: " + op);
            }
        }
    }

    public static final class Logical extends Expr {
        final boolean and; final Expr l, r;
        Logical(boolean and, Expr l, Expr r) { this.and = and; this.l = l; this.r = r; }
        @Override public Object eval(Interp in, Env env) {
            boolean a = Ops.truthy(l.eval(in, env));
            if (and ? !a : a) return a;
            return Ops.truthy(r.eval(in, env));
        }
    }

    public static final class In extends Expr {
        final Expr x, coll; final boolean neg;
        In(Expr x, Expr c, boolean neg) { this.x = x; coll = c; this.neg = neg; }
        @Override public Object eval(Interp in, Env env) {
            Object v = x.eval(in, env), c = coll.eval(in, env);
            try { return Ops.contains(c, v) != neg; } catch (AlangError e) { throw at(e); }
        }
    }

    public static final class Between extends Expr {
        final Expr x, lo, hi; final boolean neg;
        Between(Expr x, Expr lo, Expr hi, boolean neg) { this.x = x; this.lo = lo; this.hi = hi; this.neg = neg; }
        @Override public Object eval(Interp in, Env env) {
            Object v = x.eval(in, env), a = lo.eval(in, env), b = hi.eval(in, env);
            if (v == null) return false;
            try { return (Ops.order(v, a, "بين") >= 0 && Ops.order(v, b, "بين") <= 0) != neg; } catch (AlangError e) { throw at(e); }
        }
    }

    public static final class Like extends Expr {
        final Expr x, pat; final boolean neg;
        Like(Expr x, Expr p, boolean neg) { this.x = x; pat = p; this.neg = neg; }
        @Override public Object eval(Interp in, Env env) {
            Object v = x.eval(in, env), p = pat.eval(in, env);
            if (v == null) return false;
            return Ops.like(Ops.str(v), Ops.str(p)) != neg;
        }
    }

    public static final class Ternary extends Expr {
        final Expr cond, a, b;
        Ternary(Expr c, Expr a, Expr b) { cond = c; this.a = a; this.b = b; }
        @Override public Object eval(Interp in, Env env) { return Ops.truthy(cond.eval(in, env)) ? a.eval(in, env) : b.eval(in, env); }
    }

    public static final class Call extends Expr {
        final Expr callee; final List<Expr> args;
        Call(Expr c, List<Expr> a) { callee = c; args = a; }

        @Override public Object eval(Interp in, Env env) {
            in.checkStop();
            try {
                if (callee instanceof Ident) {
                    String name = ((Ident) callee).name;
                    Env.GroupEnv g = Query.AGGREGATES.contains(Text.norm(name)) ? env.group() : null;
                    if (g != null && args.size() <= 2 && !userDefined(env, name)) return Query.aggregate(in, g, Text.norm(name), args);
                    Object fn = env.lookup(name);
                    if (fn == Env.MISSING) throw new AlangError(in.undefinedFunction(name, env));
                    return invoke(in, fn, evalArgs(in, env, null), name);
                }
                if (callee instanceof Member) {
                    Member m = (Member) callee;
                    Object obj = m.obj.eval(in, env);
                    if (obj instanceof Map) {
                        Object f = ((Map<?, ?>) obj).get(m.name);
                        if (f instanceof Callable) return invoke(in, f, evalArgs(in, env, null), m.name);
                    }
                    Object fn = env.lookup(m.name);
                    if (!(fn instanceof Callable)) throw new AlangError("لا توجد دالة باسم «" + m.name + "» لاستدعائها على " + Ops.typeName(obj));
                    return invoke(in, fn, evalArgs(in, env, obj), m.name);
                }
                Object fn = callee.eval(in, env);
                return invoke(in, fn, evalArgs(in, env, null), callee.text);
            } catch (AlangError e) {
                throw at(e);
            }
        }

        private static boolean userDefined(Env env, String name) {
            for (Env e = env; e != null; e = e.parent) if (!(e instanceof Env.RowEnv) && e.vars.containsKey(name)) return true;
            return false;
        }

        private List<Object> evalArgs(Interp in, Env env, Object first) {
            List<Object> l = new ArrayList<>(args.size() + 1);
            if (first != null) l.add(first);
            for (Expr a : args) l.add(a.eval(in, env));
            return l;
        }

        private Object invoke(Interp in, Object fn, List<Object> a, String name) {
            if (!(fn instanceof Callable)) throw new AlangError("«" + name + "» ليست دالة، إنها " + Ops.typeName(fn));
            return ((Callable) fn).call(in, a, this);
        }
    }

    public static final class Index extends Expr {
        final Expr obj, idx;
        Index(Expr o, Expr i) { obj = o; idx = i; }
        @SuppressWarnings("unchecked")
        @Override public Object eval(Interp in, Env env) {
            Object o = obj.eval(in, env), i = idx.eval(in, env);
            try {
                return get(o, i);
            } catch (AlangError e) { throw at(e); }
        }
        @SuppressWarnings("unchecked")
        static Object get(Object o, Object i) {
            if (o instanceof List) {
                List<Object> l = (List<Object>) o;
                return l.get(pos(i, l.size(), "القائمة"));
            }
            if (o instanceof String) {
                String s = (String) o;
                return String.valueOf(s.charAt(pos(i, s.length(), "النص")));
            }
            if (o instanceof Map) {
                Map<Object, Object> m = (Map<Object, Object>) o;
                Object k = Ops.key(i);
                if (m.containsKey(k)) return m.get(k);
                if (k instanceof String) for (Map.Entry<Object, Object> e : m.entrySet())
                    if (e.getKey() instanceof String && Text.norm((String) e.getKey()).equals(Text.norm((String) k))) return e.getValue();
                return null;
            }
            if (o instanceof Table) {
                Table t = (Table) o;
                if (i instanceof String) return t.column((String) i);
                return t.rows.get(pos(i, t.size(), "الجدول"));
            }
            if (o == null) throw new AlangError("لا يمكن استخدام الفهرس [] مع قيمة فارغة");
            throw new AlangError("لا يمكن استخدام الفهرس [] مع " + Ops.typeName(o));
        }
        static int pos(Object i, int size, String what) {
            long n = Ops.lng(i, "الفهرس");
            long p = n < 0 ? size + n : n;
            if (p < 0 || p >= size) throw new AlangError("الفهرس " + n + " خارج حدود " + what + " (الطول " + size + ")");
            return (int) p;
        }
    }

    public static final class Slice extends Expr {
        final Expr obj, from, to;
        Slice(Expr o, Expr f, Expr t) { obj = o; from = f; to = t; }
        @SuppressWarnings("unchecked")
        @Override public Object eval(Interp in, Env env) {
            Object o = obj.eval(in, env);
            Object f = from == null ? null : from.eval(in, env), t = to == null ? null : to.eval(in, env);
            try {
                int size = Ops.len(o);
                int a = clamp(f, 0, size), b = clamp(t, size, size);
                if (b < a) b = a;
                if (o instanceof String) {
                    String s = (String) o;
                    return s.substring(s.offsetByCodePoints(0, a), s.offsetByCodePoints(0, b));
                }
                if (o instanceof List) return new ArrayList<>(((List<Object>) o).subList(a, b));
                if (o instanceof Table) {
                    Table src = (Table) o, r = new Table(src.cols);
                    for (Map<String, Object> row : src.rows.subList(a, b)) r.rows.add(new LinkedHashMap<>(row));
                    return r;
                }
                throw new AlangError("لا يمكن التقطيع [:] مع " + Ops.typeName(o));
            } catch (AlangError e) { throw at(e); }
        }
        static int clamp(Object v, int def, int size) {
            if (v == null) return def;
            long n = Ops.lng(v, "حد التقطيع");
            if (n < 0) n += size;
            return (int) Math.max(0, Math.min(size, n));
        }
    }

    public static final class Member extends Expr {
        final Expr obj; final String name;
        Member(Expr o, String n) { obj = o; name = n; }
        @Override public Object eval(Interp in, Env env) {
            if (obj instanceof Ident) {
                for (Env e = env; e != null; e = e.parent) {
                    if (!(e instanceof Env.RowEnv)) continue;
                    Object q = ((Env.RowEnv) e).qualified(((Ident) obj).name, name);
                    if (q != Env.MISSING) return q;
                }
            }
            Object o = obj.eval(in, env);
            try {
                if (o instanceof Map) return Index.get(o, name);
                if (o instanceof Table) return ((Table) o).column(name);
                if (o == null) throw new AlangError("لا يمكن قراءة «" + name + "» من قيمة فارغة");
                throw new AlangError("لا يمكن قراءة «" + name + "» من " + Ops.typeName(o));
            } catch (AlangError e) { throw at(e); }
        }
    }

    public static final class Lambda extends Expr {
        final String name; final List<String> params; final List<Expr> defaults; final Block body; final Expr exprBody;
        Lambda(String name, List<String> p, List<Expr> d, Block b, Expr e) { this.name = name; params = p; defaults = d; body = b; exprBody = e; }
        @Override public Object eval(Interp in, Env env) { return new Callable.Func(name, params, defaults, body, exprBody, env); }
    }

    /** استعلام: اختر ... من ... حيث ... */
    public static final class Select extends Expr {
        boolean distinct, star, hasAgg;
        final List<Expr> items = new ArrayList<>();
        final List<String> names = new ArrayList<>();
        Expr source; String alias;
        final List<Join> joins = new ArrayList<>();
        Expr where, having, limit, offset;
        final List<Expr> groupBy = new ArrayList<>();
        final List<Expr> orderBy = new ArrayList<>();
        final List<Boolean> desc = new ArrayList<>();
        @Override public Object eval(Interp in, Env env) {
            try { return Query.select(in, env, this); } catch (AlangError e) { throw at(e); }
        }
    }

    public static final class Join {
        Expr source; String alias; Expr cond; boolean left;
    }

    // =====================================================================
    // الجمل
    // =====================================================================

    public abstract static class Stmt extends Node {
        public abstract void exec(Interp in, Env env);
    }

    public static final class Block extends Stmt {
        final List<Stmt> stmts;
        Block(List<Stmt> s) { stmts = s; }
        @Override public void exec(Interp in, Env env) { execIn(in, env); }
        void execIn(Interp in, Env env) {
            for (Stmt s : stmts) {
                try {
                    s.exec(in, env);
                } catch (AlangError e) {
                    throw s.at(e);
                } catch (StackOverflowError e) {
                    throw s.at(new AlangError("تجاوز عمق الاستدعاء الحد الأقصى. هل توجد دالة تستدعي نفسها بلا نهاية؟"));
                } catch (ClassCastException | IndexOutOfBoundsException | NullPointerException | NumberFormatException e) {
                    throw s.at(new AlangError("خطأ داخلي أثناء التنفيذ: " + e.getMessage()));
                }
            }
        }
    }

    public static final class ExprStmt extends Stmt {
        final Expr e;
        ExprStmt(Expr e) { this.e = e; }
        @Override public void exec(Interp in, Env env) {
            Object v = e.eval(in, env);
            if (e instanceof Select && !in.repl) in.show(v);
            in.last = v;
            in.lastIsExpr = true;
        }
    }

    public static final class VarDecl extends Stmt {
        final List<String> names; final List<Expr> inits; final boolean isConst;
        VarDecl(List<String> n, List<Expr> i, boolean c) { names = n; inits = i; isConst = c; }
        @Override public void exec(Interp in, Env env) {
            Env target = env.real();
            for (int i = 0; i < names.size(); i++) {
                Object v = inits.get(i) == null ? null : inits.get(i).eval(in, env);
                if (v instanceof Callable.Func && ((Callable.Func) v).name == null)
                    v = new Callable.Func(names.get(i), ((Callable.Func) v).params, ((Callable.Func) v).defaults, ((Callable.Func) v).body, ((Callable.Func) v).exprBody, ((Callable.Func) v).closure);
                if (isConst) target.defineConst(names.get(i), v); else target.define(names.get(i), v);
            }
            in.lastIsExpr = false;
        }
    }

    public static final class Assign extends Stmt {
        final Expr target; final String op; final Expr value;
        Assign(Expr t, String op, Expr v) { target = t; this.op = op; value = v; }
        @SuppressWarnings("unchecked")
        @Override public void exec(Interp in, Env env) {
            in.lastIsExpr = false;
            Object v = value.eval(in, env);
            if (!op.equals("=")) {
                Object old = target.eval(in, env);
                v = Binary.apply(op.substring(0, 1), old, v);
            }
            if (target instanceof Ident) {
                String n = ((Ident) target).name;
                if (!env.assign(n, v)) env.real().define(n, v);
                return;
            }
            if (target instanceof Index) {
                Index ix = (Index) target;
                Object o = ix.obj.eval(in, env), k = ix.idx.eval(in, env);
                setItem(o, k, v);
                return;
            }
            if (target instanceof Member) {
                Member m = (Member) target;
                Object o = m.obj.eval(in, env);
                setItem(o, m.name, v);
                return;
            }
            throw new AlangError("لا يمكن الإسناد إلى هذا التعبير");
        }
        @SuppressWarnings("unchecked")
        static void setItem(Object o, Object k, Object v) {
            if (o instanceof List) {
                List<Object> l = (List<Object>) o;
                long n = Ops.lng(k, "الفهرس");
                if (n == l.size()) { l.add(v); return; }
                l.set(Index.pos(k, l.size(), "القائمة"), v);
            } else if (o instanceof Map) {
                ((Map<Object, Object>) o).put(Ops.key(k), v);
            } else if (o instanceof Table) {
                Table t = (Table) o;
                if (k instanceof String && v instanceof List) {
                    List<Object> vals = (List<Object>) v;
                    String c = t.resolve((String) k);
                    if (c == null) { c = (String) k; t.addColumn(c); }
                    for (int i = 0; i < t.size(); i++) t.rows.get(i).put(c, i < vals.size() ? vals.get(i) : null);
                } else throw new AlangError("لتعديل جدول استخدم: حدث الجدول اجعل العمود = قيمة");
            } else throw new AlangError("لا يمكن تعديل عنصر داخل " + Ops.typeName(o));
        }
    }

    public static final class If extends Stmt {
        final List<Expr> conds; final List<Stmt> bodies; final Stmt elseBody;
        If(List<Expr> c, List<Stmt> b, Stmt e) { conds = c; bodies = b; elseBody = e; }
        @Override public void exec(Interp in, Env env) {
            in.lastIsExpr = false;
            for (int i = 0; i < conds.size(); i++) {
                if (Ops.truthy(conds.get(i).eval(in, env))) { bodies.get(i).exec(in, env); return; }
            }
            if (elseBody != null) elseBody.exec(in, env);
        }
    }

    public static final class While extends Stmt {
        final Expr cond; final Stmt body;
        While(Expr c, Stmt b) { cond = c; body = b; }
        @Override public void exec(Interp in, Env env) {
            in.lastIsExpr = false;
            while (Ops.truthy(cond.eval(in, env))) {
                in.checkStop();
                try { body.exec(in, env); }
                catch (Interp.BreakSignal b) { break; }
                catch (Interp.ContinueSignal c) { /* التالي */ }
            }
        }
    }

    public static final class ForIn extends Stmt {
        final String a, b; final Expr iter; final Stmt body;
        ForIn(String a, String b, Expr it, Stmt body) { this.a = a; this.b = b; iter = it; this.body = body; }
        @SuppressWarnings("unchecked")
        @Override public void exec(Interp in, Env env) {
            in.lastIsExpr = false;
            Object src = iter.eval(in, env);
            Env target = env.real();
            List<Object> items;
            try { items = Ops.iterable(src); } catch (AlangError e) { throw at(e); }
            if (src instanceof List || src instanceof Table) items = new ArrayList<>(items);
            int i = 0;
            for (Object item : items) {
                in.checkStop();
                if (b == null) target.define(a, item);
                else if (src instanceof Map) { target.define(a, item); target.define(b, ((Map<Object, Object>) src).get(item)); }
                else { target.define(a, (long) i); target.define(b, item); }
                i++;
                try { body.exec(in, env); }
                catch (Interp.BreakSignal x) { break; }
                catch (Interp.ContinueSignal x) { /* التالي */ }
            }
        }
    }

    public static final class ForC extends Stmt {
        final Stmt init; final Expr cond; final Stmt update; final Stmt body;
        ForC(Stmt i, Expr c, Stmt u, Stmt b) { init = i; cond = c; update = u; body = b; }
        @Override public void exec(Interp in, Env env) {
            in.lastIsExpr = false;
            if (init != null) init.exec(in, env);
            while (cond == null || Ops.truthy(cond.eval(in, env))) {
                in.checkStop();
                try { body.exec(in, env); }
                catch (Interp.BreakSignal x) { break; }
                catch (Interp.ContinueSignal x) { /* التالي */ }
                if (update != null) update.exec(in, env);
            }
        }
    }

    public static final class Repeat extends Stmt {
        final Expr count; final Stmt body;
        Repeat(Expr c, Stmt b) { count = c; body = b; }
        @Override public void exec(Interp in, Env env) {
            in.lastIsExpr = false;
            long n = Ops.lng(count.eval(in, env), "عدد مرات التكرار");
            for (long i = 0; i < n; i++) {
                in.checkStop();
                try { body.exec(in, env); }
                catch (Interp.BreakSignal x) { break; }
                catch (Interp.ContinueSignal x) { /* التالي */ }
            }
        }
    }

    public static final class FuncDecl extends Stmt {
        final Lambda fn;
        FuncDecl(Lambda f) { fn = f; }
        @Override public void exec(Interp in, Env env) {
            in.lastIsExpr = false;
            env.real().define(fn.name, fn.eval(in, env));
        }
    }

    public static final class Return extends Stmt {
        final Expr e;
        Return(Expr e) { this.e = e; }
        @Override public void exec(Interp in, Env env) { throw new Interp.ReturnSignal(e == null ? null : e.eval(in, env)); }
    }

    public static final class Break extends Stmt {
        @Override public void exec(Interp in, Env env) { throw Interp.BreakSignal.I; }
    }

    public static final class Continue extends Stmt {
        @Override public void exec(Interp in, Env env) { throw Interp.ContinueSignal.I; }
    }

    public static final class Try extends Stmt {
        final Block body; final String var; final Block handler; final Block fin;
        Try(Block b, String v, Block h, Block f) { body = b; var = v; handler = h; fin = f; }
        @Override public void exec(Interp in, Env env) {
            in.lastIsExpr = false;
            try {
                body.exec(in, env);
            } catch (AlangError e) {
                if (handler == null) throw e;
                if (var != null) env.real().define(var, e.value != null ? e.value : e.getMessage());
                handler.exec(in, env);
            } finally {
                if (fin != null) fin.exec(in, env);
            }
        }
    }

    public static final class Throw extends Stmt {
        final Expr e;
        Throw(Expr e) { this.e = e; }
        @Override public void exec(Interp in, Env env) {
            Object v = e.eval(in, env);
            AlangError err = new AlangError(Ops.str(v));
            err.value = v;
            throw err;
        }
    }

    public static final class Import extends Stmt {
        final String path;
        Import(String p) { path = p; }
        @Override public void exec(Interp in, Env env) { in.lastIsExpr = false; in.importFile(path, this); }
    }

    /** أضف إلى الجدول {...} */
    public static final class Insert extends Stmt {
        final Expr table, value;
        Insert(Expr t, Expr v) { table = t; value = v; }
        @Override public void exec(Interp in, Env env) { in.lastIsExpr = false; Query.insert(in, env, this); }
    }

    /** حدث الجدول اجعل عمود = قيمة حيث شرط */
    public static final class Update extends Stmt {
        final Expr table; final List<String> cols = new ArrayList<>(); final List<Expr> values = new ArrayList<>(); Expr where;
        Update(Expr t) { table = t; }
        @Override public void exec(Interp in, Env env) { in.lastIsExpr = false; Query.update(in, env, this); }
    }

    /** احذف من الجدول حيث شرط */
    public static final class Delete extends Stmt {
        final Expr table, where;
        Delete(Expr t, Expr w) { table = t; where = w; }
        @Override public void exec(Interp in, Env env) { in.lastIsExpr = false; Query.delete(in, env, this); }
    }

    /** أنشئ جدول الاسم (عمود، عمود) */
    public static final class CreateTable extends Stmt {
        final String name; final List<String> cols;
        CreateTable(String n, List<String> c) { name = n; cols = c; }
        @Override public void exec(Interp in, Env env) { in.lastIsExpr = false; env.real().define(name, new Table(cols)); }
    }
}
