package alang;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** تنسيق الجداول والرسوم البيانية للعرض. */
public final class Format {
    private Format() {}

    private static String cell(Object v) {
        String s = v == null ? "فارغ" : Ops.str(v);
        s = s.replace("\r", "").replace("\n", " ↵ ").replace("\t", " ");
        if (Text.width(s) > 40) s = s.substring(0, 38) + "…";
        return s;
    }

    public static String table(Table t, int maxRows, boolean rtl) {
        if (t.cols.isEmpty()) return "(جدول فارغ بدون أعمدة)";
        int n = t.cols.size();
        int shown = maxRows < 0 ? t.size() : Math.min(maxRows, t.size());
        int[] w = new int[n];
        boolean[] numeric = new boolean[n];
        List<String[]> cells = new ArrayList<>();
        for (int i = 0; i < n; i++) { w[i] = Text.width(t.cols.get(i)); numeric[i] = true; }
        for (int r = 0; r < shown; r++) {
            Map<String, Object> row = t.rows.get(r);
            String[] c = new String[n];
            for (int i = 0; i < n; i++) {
                Object v = row.get(t.cols.get(i));
                c[i] = cell(v);
                if (v != null && !Ops.isNum(v)) numeric[i] = false;
                w[i] = Math.max(w[i], Text.width(c[i]));
            }
            cells.add(c);
        }
        String tl = rtl ? "┐" : "┌", tr = rtl ? "┌" : "┐", bl = rtl ? "┘" : "└", br = rtl ? "└" : "┘";
        String ml = rtl ? "┤" : "├", mr = rtl ? "├" : "┤";
        StringBuilder b = new StringBuilder();
        b.append(line(tl, "┬", tr, w)).append('\n');
        b.append("│");
        for (int i = 0; i < n; i++) b.append(' ').append(Text.padEnd(t.cols.get(i), w[i])).append(" │");
        b.append('\n').append(line(ml, "┼", mr, w)).append('\n');
        for (String[] c : cells) {
            b.append("│");
            for (int i = 0; i < n; i++) b.append(' ').append(numeric[i] && !rtl ? Text.padStart(c[i], w[i]) : Text.padEnd(c[i], w[i])).append(" │");
            b.append('\n');
        }
        b.append(line(bl, "┴", br, w)).append('\n');
        if (shown < t.size()) b.append("يُعرض أول ").append(shown).append(" من ").append(Text.count(t.size(), "صف واحد", "صفين", "صفوف", "صفاً"));
        else b.append(Text.count(t.size(), "صف واحد", "صفان", "صفوف", "صفاً"));
        return b.toString();
    }

    private static String line(String l, String m, String r, int[] w) {
        StringBuilder b = new StringBuilder(l);
        for (int i = 0; i < w.length; i++) {
            b.append(Text.repeat("─", w[i] + 2));
            b.append(i == w.length - 1 ? r : m);
        }
        return b.toString();
    }

    private static final String[] PARTS = {"", "▏", "▎", "▍", "▌", "▋", "▊", "▉"};

    /** رسم أعمدة أفقي في الطرفية. */
    public static String bars(List<String> labels, List<Double> values, int width) {
        double max = 0;
        for (Double v : values) if (v != null) max = Math.max(max, Math.abs(v));
        int lw = 0;
        for (String l : labels) lw = Math.max(lw, Text.width(l));
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < labels.size(); i++) {
            Double v = values.get(i);
            double units = (v == null || max == 0) ? 0 : Math.abs(v) / max * width;
            int full = (int) units;
            int part = (int) Math.round((units - full) * 8);
            if (part == 8) { full++; part = 0; }
            b.append(Text.padEnd(labels.get(i), lw)).append(" │")
             .append(Text.repeat("█", full)).append(PARTS[part])
             .append(' ').append(v == null ? "فارغ" : Ops.fmtNum(Ops.num(v)));
            if (i < labels.size() - 1) b.append('\n');
        }
        return b.toString();
    }

    private static String esc(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    /** تقرير HTML من اليمين لليسار، جاهز للطباعة والمشاركة. */
    public static String html(Table t, String title) {
        StringBuilder b = new StringBuilder();
        b.append("<!DOCTYPE html>\n<html lang=\"ar\" dir=\"rtl\">\n<head>\n<meta charset=\"utf-8\">\n<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">\n");
        b.append("<title>").append(esc(title)).append("</title>\n<style>\n");
        b.append("body{font-family:'Segoe UI',Tahoma,'Noto Naskh Arabic',sans-serif;margin:40px;color:#1f2933;background:#f7f8fa}\n");
        b.append("h1{font-size:26px;margin:0 0 6px}.meta{color:#6b7280;margin-bottom:24px;font-size:14px}\n");
        b.append("table{border-collapse:collapse;background:#fff;min-width:50%;box-shadow:0 1px 3px rgba(0,0,0,.08);border-radius:10px;overflow:hidden}\n");
        b.append("th{background:#0f766e;color:#fff;font-weight:600;padding:12px 18px;text-align:right}\n");
        b.append("td{padding:10px 18px;border-top:1px solid #e5e7eb}td.n{direction:ltr;text-align:left;font-variant-numeric:tabular-nums}\n");
        b.append("tr:nth-child(even) td{background:#f9fafb}.foot{margin-top:16px;color:#6b7280;font-size:13px}\n");
        b.append("@media print{body{background:#fff;margin:0}table{box-shadow:none}}\n</style>\n</head>\n<body>\n");
        b.append("<h1>").append(esc(title)).append("</h1>\n<div class=\"meta\">").append(Text.count(t.size(), "صف واحد", "صفان", "صفوف", "صفاً")).append(" · أُنشئ بلغة ألف</div>\n");
        b.append("<table>\n<thead><tr>");
        for (String c : t.cols) b.append("<th>").append(esc(c)).append("</th>");
        b.append("</tr></thead>\n<tbody>\n");
        for (Map<String, Object> r : t.rows) {
            b.append("<tr>");
            for (String c : t.cols) {
                Object v = r.get(c);
                b.append(Ops.isNum(v) ? "<td class=\"n\">" : "<td>").append(v == null ? "" : esc(Ops.str(v))).append("</td>");
            }
            b.append("</tr>\n");
        }
        b.append("</tbody>\n</table>\n<div class=\"foot\">Alang · لغة ألف للبيانات</div>\n</body>\n</html>\n");
        return b.toString();
    }
}
