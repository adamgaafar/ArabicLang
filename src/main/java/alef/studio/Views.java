package alef.studio;

import alef.Ops;
import alef.Table;
import alef.Text;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.JTableHeader;
import javax.swing.table.TableCellRenderer;
import java.awt.*;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.util.List;
import java.util.Map;

/** عرض الجداول والرسوم البيانية داخل الاستوديو. */
final class Views {
    private Views() {}

    // ======================= الجداول =======================

    static JTable table(Table t) {
        Object[] cols = t.cols.toArray();
        final Class<?>[] types = new Class<?>[cols.length];
        for (int i = 0; i < cols.length; i++) {
            boolean num = true, any = false;
            for (Map<String, Object> r : t.rows) { Object v = r.get(t.cols.get(i)); if (v != null) { any = true; if (!Ops.isNum(v)) num = false; } }
            types[i] = num && any ? Double.class : String.class;
        }
        DefaultTableModel m = new DefaultTableModel(cols, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
            @Override public Class<?> getColumnClass(int c) { return types[c]; }
        };
        for (Map<String, Object> r : t.rows) {
            Object[] row = new Object[cols.length];
            for (int i = 0; i < cols.length; i++) {
                Object v = r.get(t.cols.get(i));
                row[i] = types[i] == Double.class ? (v == null ? null : (Object) Ops.dbl(v, "")) : (v == null ? null : Ops.str(v));
            }
            m.addRow(row);
        }
        JTable jt = new JTable(m) {
            @Override public Color getBackground() { return Theme.current.surface; }
            @Override public Color getForeground() { return Theme.current.text; }
            @Override public Color getSelectionBackground() { return Theme.current.selection; }
            @Override public Color getSelectionForeground() { return Theme.current.text; }
        };
        jt.setAutoCreateRowSorter(true);
        jt.setFont(Ui.f(Font.PLAIN, 15));
        jt.setRowHeight(32);
        jt.setShowGrid(false);
        jt.setIntercellSpacing(new Dimension(0, 0));
        jt.setFillsViewportHeight(true);
        jt.setFocusable(false);
        Ui.rtl(jt);
        CellR cell = new CellR();
        jt.setDefaultRenderer(Double.class, cell);
        jt.setDefaultRenderer(String.class, cell);
        jt.setDefaultRenderer(Object.class, cell);
        JTableHeader h = jt.getTableHeader();
        h.setDefaultRenderer(new HeadR());
        h.setReorderingAllowed(false);
        h.setPreferredSize(new Dimension(10, 36));
        Ui.rtl(h);
        return jt;
    }

    /** خلية: أرقام منسّقة، صفوف متناوبة، و«فارغ» باهت. */
    static final class CellR extends DefaultTableCellRenderer {
        @Override public Component getTableCellRendererComponent(JTable t, Object v, boolean sel, boolean focus, int row, int col) {
            super.getTableCellRendererComponent(t, v, sel, false, row, col);
            Theme th = Theme.current;
            setFont(Ui.f(Font.PLAIN, 15));
            setBorder(new EmptyBorder(0, 14, 0, 14));
            if (v == null) { setText("فارغ"); setForeground(th.textFaint); }
            else if (v instanceof Double) { setText(Ops.fmtNum(Ops.num((Double) v))); setForeground(th.text); }
            else setForeground(th.text);
            setHorizontalAlignment(v instanceof Double ? SwingConstants.LEFT : SwingConstants.RIGHT);
            setBackground(sel ? th.selection : (row % 2 == 1 ? th.tableAlt : th.surface));
            return this;
        }
    }

    static final class HeadR extends DefaultTableCellRenderer {
        @Override public Component getTableCellRendererComponent(JTable t, Object v, boolean sel, boolean focus, int row, int col) {
            super.getTableCellRendererComponent(t, v, false, false, row, col);
            Theme th = Theme.current;
            setFont(Ui.f(Font.BOLD, 14));
            setForeground(th.textDim);
            setBackground(th.tableHead);
            setHorizontalAlignment(t.getColumnClass(col) == Double.class ? SwingConstants.LEFT : SwingConstants.RIGHT);
            setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, th.border), new EmptyBorder(0, 14, 0, 14)));
            return this;
        }
    }

    /** جدول داخل المخرجات: بطاقة بحجم محتواها. */
    static JComponent inlineTable(Table t) {
        JTable jt = table(t);
        FontMetrics fm = jt.getFontMetrics(Ui.f(Font.PLAIN, 15));
        FontMetrics hm = jt.getFontMetrics(Ui.f(Font.BOLD, 14));
        int w = 0;
        TableCellRenderer r = jt.getDefaultRenderer(Object.class);
        for (int i = 0; i < jt.getColumnCount(); i++) {
            int cw = hm.stringWidth(jt.getColumnName(i)) + 40;
            for (int row = 0; row < Math.min(200, jt.getRowCount()); row++) {
                Object v = jt.getValueAt(row, i);
                String s = v == null ? "فارغ" : v instanceof Double ? Ops.fmtNum(Ops.num((Double) v)) : v.toString();
                cw = Math.max(cw, fm.stringWidth(s) + 34);
            }
            cw = Math.min(cw, 340);
            jt.getColumnModel().getColumn(i).setPreferredWidth(cw);
            w += cw;
        }
        jt.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        int visible = Math.min(jt.getRowCount(), 12);
        JScrollPane sp = Ui.scroll(jt);
        sp.getViewport().setBackground(Theme.current.surface);
        Ui.rtl(sp);
        int h = 36 + Math.max(1, visible) * 32;
        if (jt.getRowCount() > 12) w += 12;
        sp.setPreferredSize(new Dimension(Math.min(w, 900), h));

        Ui.Card card = new Ui.Card(new BorderLayout());
        card.radius = 12;
        card.setBorder(new EmptyBorder(1, 1, 1, 1));
        JPanel clip = new JPanel(new BorderLayout()) {
            @Override protected void paintChildren(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.clip(new RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), 22, 22));
                super.paintChildren(g2);
                g2.dispose();
            }
        };
        clip.setOpaque(false);
        clip.add(sp, BorderLayout.CENTER);
        JLabel foot = Ui.label(rowsText(t), Font.PLAIN, 12, () -> Theme.current.textDim);
        foot.setBorder(new EmptyBorder(6, 14, 7, 14));
        foot.setHorizontalAlignment(SwingConstants.RIGHT);
        clip.add(foot, BorderLayout.SOUTH);
        card.add(clip, BorderLayout.CENTER);
        Dimension d = new Dimension(sp.getPreferredSize().width + 2, h + foot.getPreferredSize().height + 2);
        card.setPreferredSize(d);
        card.setMaximumSize(d);
        card.setAlignmentY(0.85f);
        return card;
    }

    static String rowsText(Table t) {
        int n = t.size();
        String rows = n == 1 ? "صف واحد" : n == 2 ? "صفان" : Text.arabicDigits(String.valueOf(n)) + (n % 100 >= 3 && n % 100 <= 10 ? " صفوف" : " صفاً");
        if (n == 0) rows = "لا توجد صفوف";
        int c = t.cols.size();
        String cols = c == 1 ? "عمود واحد" : c == 2 ? "عمودان" : Text.arabicDigits(String.valueOf(c)) + (c % 100 >= 3 && c % 100 <= 10 ? " أعمدة" : " عموداً");
        return rows + " · " + cols;
    }

    // ======================= الرسوم البيانية =======================

    static final class Chart extends JComponent {
        final String kind; final List<String> labels; final List<Double> values;
        Chart(String kind, List<String> labels, List<Double> values) {
            this.kind = kind; this.labels = labels; this.values = values;
            int n = Math.max(1, labels.size());
            Dimension d;
            if (kind.equals("دائري")) d = new Dimension(640, Math.max(260, 60 + 30 * Math.min(n, 12)));
            else if (kind.equals("خطي")) d = new Dimension(700, 320);
            else d = new Dimension(660, 32 + 38 * n);
            setPreferredSize(d);
            setMaximumSize(d);
            setAlignmentY(0.85f);
        }

        @Override protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            Ui.aa(g);
            Theme t = Theme.current;
            g.setColor(t.surface);
            g.fill(new RoundRectangle2D.Float(0, 0, getWidth() - 1, getHeight() - 1, 24, 24));
            g.setColor(t.border);
            g.draw(new RoundRectangle2D.Float(0.5f, 0.5f, getWidth() - 2, getHeight() - 2, 24, 24));
            if (kind.equals("دائري")) pie(g, t);
            else if (kind.equals("خطي")) line(g, t);
            else bars(g, t);
            g.dispose();
        }

        private double max() {
            double m = 0;
            for (Double v : values) if (v != null) m = Math.max(m, Math.abs(v));
            return m;
        }

        private static String fmt(Double v) { return v == null ? "فارغ" : Ops.fmtNum(Ops.num(v)); }

        private void bars(Graphics2D g, Theme t) {
            g.setFont(Ui.f(Font.PLAIN, 15));
            FontMetrics fm = g.getFontMetrics();
            int labelW = 0;
            for (String s : labels) labelW = Math.max(labelW, fm.stringWidth(s));
            labelW = Math.min(labelW, 220);
            double max = max();
            int right = getWidth() - 20, barRight = right - labelW - 14, barMaxW = barRight - 90;
            for (int i = 0; i < labels.size(); i++) {
                int y = 16 + i * 38;
                String lab = labels.get(i);
                g.setColor(t.text);
                g.drawString(lab, right - fm.stringWidth(lab), y + 22);
                g.setColor(Theme.alpha(t.textFaint, 40));
                g.fill(new RoundRectangle2D.Float(barRight - barMaxW, y + 7, barMaxW, 20, 10, 10));
                Double v = values.get(i);
                int w = (v == null || max == 0) ? 0 : (int) Math.round(Math.abs(v) / max * barMaxW);
                if (w > 0) {
                    g.setPaint(new GradientPaint(barRight, 0, t.accent, barRight - barMaxW, 0, t.chart[1]));
                    g.fill(new RoundRectangle2D.Float(barRight - w, y + 7, Math.max(w, 6), 20, 10, 10));
                }
                String vs = fmt(v);
                g.setColor(t.text);
                g.setFont(Ui.f(Font.BOLD, 14));
                g.drawString(vs, barRight - w - 10 - g.getFontMetrics().stringWidth(vs), y + 22);
                g.setFont(Ui.f(Font.PLAIN, 15));
            }
        }

        private void pie(Graphics2D g, Theme t) {
            double total = 0;
            for (Double v : values) if (v != null && v > 0) total += v;
            int size = Math.min(getHeight() - 40, 220);
            int cx = 30, cy = (getHeight() - size) / 2;
            double start = 90;
            for (int i = 0; i < values.size(); i++) {
                Double v = values.get(i);
                if (v == null || v <= 0 || total == 0) continue;
                double ext = -v / total * 360;
                g.setColor(t.chart[i % t.chart.length]);
                g.fill(new Arc2D.Double(cx, cy, size, size, start, ext, Arc2D.PIE));
                start += ext;
            }
            g.setColor(t.surface);
            int hole = (int) (size * 0.58);
            g.fill(new Ellipse2D.Double(cx + (size - hole) / 2.0, cy + (size - hole) / 2.0, hole, hole));
            g.setColor(t.text);
            g.setFont(Ui.f(Font.BOLD, 20));
            String tot = Ops.fmtNum(Ops.num(total));
            FontMetrics fm = g.getFontMetrics();
            g.drawString(tot, cx + (size - fm.stringWidth(tot)) / 2, cy + size / 2 + 2);
            g.setFont(Ui.f(Font.PLAIN, 12));
            g.setColor(t.textDim);
            fm = g.getFontMetrics();
            g.drawString("المجموع", cx + (size - fm.stringWidth("المجموع")) / 2, cy + size / 2 + 20);

            g.setFont(Ui.f(Font.PLAIN, 15));
            fm = g.getFontMetrics();
            int right = getWidth() - 24;
            int n = Math.min(labels.size(), 12);
            int y0 = (getHeight() - n * 30) / 2;
            for (int i = 0; i < n; i++) {
                int y = y0 + i * 30;
                g.setColor(t.chart[i % t.chart.length]);
                g.fill(new RoundRectangle2D.Float(right - 12, y + 6, 12, 12, 4, 4));
                g.setColor(t.text);
                String lab = labels.get(i);
                g.drawString(lab, right - 22 - fm.stringWidth(lab), y + 17);
                Double v = values.get(i);
                String pct = v == null || total == 0 ? "" : Text.arabicDigits(String.valueOf(Math.round(v / total * 1000) / 10.0).replace(".0", "")) + "٪";
                g.setColor(t.textDim);
                g.drawString(pct, right - 300, y + 17);
            }
        }

        private void line(Graphics2D g, Theme t) {
            int left = 64, right = getWidth() - 28, top = 28, bottom = getHeight() - 46;
            double max = 0, min = 0;
            for (Double v : values) if (v != null) { max = Math.max(max, v); min = Math.min(min, v); }
            if (max == min) max = min + 1;
            double step = nice((max - min) / 4);
            max = Math.ceil(max / step) * step;
            min = Math.floor(min / step) * step;
            g.setFont(Ui.f(Font.PLAIN, 12));
            FontMetrics fm = g.getFontMetrics();
            for (double v = min; v <= max + 1e-9; v += step) {
                int y = (int) (bottom - (v - min) / (max - min) * (bottom - top));
                g.setColor(Theme.alpha(t.textFaint, 45));
                g.drawLine(left, y, right, y);
                g.setColor(t.textDim);
                String s = Ops.fmtNum(Ops.num(v));
                g.drawString(s, left - 10 - fm.stringWidth(s), y + 4);
            }
            int n = values.size();
            if (n == 0) return;
            // من اليمين لليسار: أول قيمة على اليمين
            double dx = n == 1 ? 0 : (right - left) / (double) (n - 1);
            Path2D path = new Path2D.Double(), area = new Path2D.Double();
            boolean started = false;
            int lastX = right;
            for (int i = 0; i < n; i++) {
                Double v = values.get(i);
                double x = n == 1 ? (left + right) / 2.0 : right - i * dx;
                if (v == null) continue;
                double y = bottom - (v - min) / (max - min) * (bottom - top);
                if (!started) { path.moveTo(x, y); area.moveTo(x, bottom); area.lineTo(x, y); started = true; }
                else { path.lineTo(x, y); area.lineTo(x, y); }
                lastX = (int) x;
            }
            area.lineTo(lastX, bottom);
            area.closePath();
            g.setPaint(new GradientPaint(0, top, Theme.alpha(t.accent, 90), 0, bottom, Theme.alpha(t.accent, 0)));
            g.fill(area);
            g.setColor(t.accent);
            g.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(path);
            g.setFont(Ui.f(Font.PLAIN, 13));
            fm = g.getFontMetrics();
            int every = Math.max(1, (int) Math.ceil(n / 12.0));
            for (int i = 0; i < n; i++) {
                Double v = values.get(i);
                double x = n == 1 ? (left + right) / 2.0 : right - i * dx;
                if (v != null) {
                    double y = bottom - (v - min) / (max - min) * (bottom - top);
                    g.setColor(t.surface);
                    g.fill(new Ellipse2D.Double(x - 6, y - 6, 12, 12));
                    g.setColor(t.accent);
                    g.setStroke(new BasicStroke(2.5f));
                    g.draw(new Ellipse2D.Double(x - 5, y - 5, 10, 10));
                }
                if (i % every == 0) {
                    String lab = labels.get(i);
                    g.setColor(t.textDim);
                    g.drawString(lab, (int) (x - fm.stringWidth(lab) / 2.0), bottom + 24);
                }
            }
        }

        private static double nice(double x) {
            if (x <= 0) return 1;
            double e = Math.pow(10, Math.floor(Math.log10(x)));
            double f = x / e;
            return (f <= 1 ? 1 : f <= 2 ? 2 : f <= 5 ? 5 : 10) * e;
        }
    }
}
