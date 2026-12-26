package alang;

import java.util.List;

/** أي شيء يمكن استدعاؤه: دالة مستخدم أو دالة مدمجة. */
public interface Callable {
    Object call(Interp in, List<Object> args, Node site);
    String name();

    /** دالة مدمجة مكتوبة بجافا. */
    final class Builtin implements Callable {
        public interface Fn { Object apply(Interp in, List<Object> a, Node site); }

        final String name;
        final int min, max;
        final Fn fn;
        public final String doc;

        public Builtin(String name, int min, int max, String doc, Fn fn) {
            this.name = name; this.min = min; this.max = max; this.fn = fn; this.doc = doc;
        }

        @Override public Object call(Interp in, List<Object> args, Node site) {
            if (args.size() < min || (max >= 0 && args.size() > max)) {
                String expect = min == max ? String.valueOf(min) : (max < 0 ? "على الأقل " + min : "من " + min + " إلى " + max);
                throw new AlangError("الدالة «" + name + "» تحتاج " + expect + " من المعاملات، لكنها استلمت " + args.size());
            }
            return fn.apply(in, args, site);
        }

        @Override public String name() { return name; }
    }

    /** دالة يكتبها المستخدم بـ «دالة» أو بالسهم =>. */
    final class Func implements Callable {
        final String name;
        final List<String> params;
        final List<Node.Expr> defaults;
        final Node.Block body;
        final Node.Expr exprBody;
        final Env closure;

        Func(String name, List<String> params, List<Node.Expr> defaults, Node.Block body, Node.Expr exprBody, Env closure) {
            this.name = name; this.params = params; this.defaults = defaults; this.body = body; this.exprBody = exprBody; this.closure = closure;
        }

        @Override public String name() { return name == null ? "بدون اسم" : name; }

        @Override public Object call(Interp in, List<Object> args, Node site) {
            if (args.size() > params.size())
                throw new AlangError("الدالة «" + name() + "» تأخذ " + params.size() + " من المعاملات، لكنها استلمت " + args.size());
            Env env = new Env(closure);
            for (int i = 0; i < params.size(); i++) {
                Object v;
                if (i < args.size()) v = args.get(i);
                else if (defaults.get(i) != null) v = defaults.get(i).eval(in, env);
                else throw new AlangError("الدالة «" + name() + "» تحتاج قيمة للمعامل \"" + params.get(i) + "\"");
                env.define(params.get(i), v);
            }
            if (++in.depth > Interp.MAX_DEPTH) {
                in.depth = 0;
                throw new AlangError("تجاوز عمق الاستدعاء الحد الأقصى (" + Interp.MAX_DEPTH + "). هل توجد دالة تستدعي نفسها بلا نهاية؟");
            }
            try {
                if (exprBody != null) return exprBody.eval(in, env);
                try {
                    body.execIn(in, env);
                } catch (Interp.ReturnSignal r) {
                    return r.value;
                }
                return null;
            } catch (AlangError e) {
                if (site != null && e.trace.size() < 20) e.trace.add("داخل الدالة «" + name() + "» المستدعاة في السطر " + site.line);
                throw e;
            } finally {
                if (in.depth > 0) in.depth--;
            }
        }
    }
}
