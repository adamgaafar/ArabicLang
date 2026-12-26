package alef.studio;

import javax.swing.*;
import javax.swing.border.Border;
import javax.swing.border.EmptyBorder;
import javax.swing.plaf.basic.BasicScrollBarUI;
import javax.swing.plaf.basic.BasicSplitPaneDivider;
import javax.swing.plaf.basic.BasicSplitPaneUI;
import javax.swing.plaf.basic.BasicTabbedPaneUI;
import java.awt.*;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;

/** عناصر واجهة مسطحة مرسومة يدوياً (بدون مكتبات خارجية). */
final class Ui {
    private Ui() {}

    static String font = Font.DIALOG;

    static Font f(int style, float size) { return new Font(font, style, Math.round(size)); }

    static void aa(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
    }

    static void rtl(Component c) { c.applyComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT); }

    // ======================= الأيقونات =======================

    enum Ico { PLAY, STOP, NEW, OPEN, SAVE, BOOK, DATA, MOON, SUN, PLUS, MINUS, TRASH, SEARCH, EXPORT, CHEVRON, FN, SNIPPET, CHECK, ERROR, DOT, EXCEL, TEXT }

    /** أيقونة خطية تأخذ لونها من المكوّن (أو لون ثابت). */
    static final class Icon implements javax.swing.Icon {
        final Ico kind; final int size; final Color fixed;
        Icon(Ico k, int size) { this(k, size, null); }
        Icon(Ico k, int size, Color fixed) { kind = k; this.size = size; this.fixed = fixed; }
        public int getIconWidth() { return size; }
        public int getIconHeight() { return size; }
        public void paintIcon(Component c, Graphics g0, int x, int y) {
            Graphics2D g = (Graphics2D) g0.create();
            aa(g);
            Color col = fixed != null ? fixed : (c != null ? c.getForeground() : Color.GRAY);
            if (c != null && !c.isEnabled()) col = Theme.current.textFaint;
            g.setColor(col);
            g.translate(x, y);
            float s = size / 18f;
            g.scale(s, s);
            g.setStroke(new BasicStroke(1.7f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            draw(g);
            g.dispose();
        }
        private static void line(Graphics2D g, double x1, double y1, double x2, double y2) {
            g.draw(new java.awt.geom.Line2D.Double(x1, y1, x2, y2));
        }
        private void draw(Graphics2D g) {
            Path2D p = new Path2D.Float();
            switch (kind) {
                case PLAY: // مثلث يتجه لليسار (اتجاه القراءة العربية)
                    p.moveTo(14.5, 3.2); p.lineTo(14.5, 14.8); p.lineTo(3.5, 9); p.closePath();
                    g.fill(p); break;
                case STOP: g.fill(new RoundRectangle2D.Float(4, 4, 10, 10, 3, 3)); break;
                case NEW:
                    p.moveTo(10.5, 2.5); p.lineTo(4.5, 2.5); p.quadTo(3.5, 2.5, 3.5, 3.5); p.lineTo(3.5, 14.5); p.quadTo(3.5, 15.5, 4.5, 15.5);
                    p.lineTo(13.5, 15.5); p.quadTo(14.5, 15.5, 14.5, 14.5); p.lineTo(14.5, 6.5); p.closePath();
                    g.draw(p); line(g, 10, 3, 10, 7); line(g, 10, 7, 14, 7);
                    line(g, 9, 9.5, 9, 13); line(g, 7, 11, 11, 11); break;
                case OPEN:
                    p.moveTo(2.5, 5); p.quadTo(2.5, 3.5, 4, 3.5); p.lineTo(7, 3.5); p.lineTo(8.5, 5.2); p.lineTo(14, 5.2); p.quadTo(15.5, 5.2, 15.5, 6.7);
                    p.lineTo(15.5, 13.5); p.quadTo(15.5, 15, 14, 15); p.lineTo(4, 15); p.quadTo(2.5, 15, 2.5, 13.5); p.closePath();
                    g.draw(p); line(g, 3, 8, 15, 8); break;
                case SAVE:
                    line(g, 9, 2.5, 9, 11); line(g, 5.5, 7.5, 9, 11); line(g, 12.5, 8, 9, 11);
                    p.moveTo(3, 11); p.lineTo(3, 14); p.quadTo(3, 15.5, 4.5, 15.5); p.lineTo(13.5, 15.5); p.quadTo(15, 15.5, 15, 14); p.lineTo(15, 11);
                    g.draw(p); break;
                case EXPORT:
                    line(g, 9, 3, 9, 11); line(g, 5.5, 6.5, 9, 3); line(g, 12.5, 6.5, 9, 3);
                    p.moveTo(3, 11); p.lineTo(3, 14); p.quadTo(3, 15.5, 4.5, 15.5); p.lineTo(13.5, 15.5); p.quadTo(15, 15.5, 15, 14); p.lineTo(15, 11);
                    g.draw(p); break;
                case BOOK:
                    p.moveTo(9, 4.5); p.quadTo(6, 2.8, 2.5, 3.5); p.lineTo(2.5, 14); p.quadTo(6, 13.3, 9, 15); p.quadTo(12, 13.3, 15.5, 14);
                    p.lineTo(15.5, 3.5); p.quadTo(12, 2.8, 9, 4.5); p.closePath(); g.draw(p); line(g, 9, 4.5, 9, 15); break;
                case DATA: case EXCEL:
                    g.draw(new RoundRectangle2D.Float(2.5f, 3.5f, 13, 11, 3, 3));
                    line(g, 3, 7.3, 15, 7.3); line(g, 3, 11, 15, 11); line(g, 8, 4, 8, 14); break;
                case MOON:
                    p.moveTo(14.5, 10.5); p.curveTo(13.2, 13.5, 9.5, 15.2, 6.4, 13.8); p.curveTo(3, 12.3, 1.9, 8.2, 3.8, 5.2);
                    p.curveTo(4.8, 3.6, 6.4, 2.7, 8, 2.5); p.curveTo(6.3, 5.3, 7.2, 9.2, 10.2, 10.7); p.curveTo(11.6, 11.4, 13.2, 11.3, 14.5, 10.5); p.closePath();
                    g.draw(p); break;
                case SUN:
                    g.draw(new java.awt.geom.Ellipse2D.Float(5.5f, 5.5f, 7, 7));
                    for (int i = 0; i < 8; i++) {
                        double a = Math.PI * i / 4;
                        line(g, 9 + Math.cos(a) * 6.2, 9 + Math.sin(a) * 6.2, 9 + Math.cos(a) * 7.8, 9 + Math.sin(a) * 7.8);
                    }
                    break;
                case PLUS: line(g, 9, 4, 9, 14); line(g, 4, 9, 14, 9); break;
                case MINUS: line(g, 4, 9, 14, 9); break;
                case TRASH:
                    line(g, 3, 5, 15, 5); line(g, 7, 5, 7.5, 3); line(g, 7, 3, 11, 3); line(g, 11, 3, 11, 5);
                    p.moveTo(4.5, 5); p.lineTo(5.3, 14.3); p.quadTo(5.4, 15.5, 6.6, 15.5); p.lineTo(11.4, 15.5); p.quadTo(12.6, 15.5, 12.7, 14.3); p.lineTo(13.5, 5);
                    g.draw(p); break;
                case SEARCH:
                    g.draw(new java.awt.geom.Ellipse2D.Float(3, 3, 9, 9)); line(g, 11, 11, 15, 15); break;
                case CHEVRON: line(g, 5, 7, 9, 11); line(g, 9, 11, 13, 7); break;
                case FN:
                    g.setFont(new Font(Font.SERIF, Font.ITALIC | Font.BOLD, 15)); g.drawString("ƒ", 5, 14); break;
                case SNIPPET:
                    p.moveTo(7, 3); p.quadTo(5, 3, 5, 5); p.lineTo(5, 7.5); p.quadTo(5, 9, 3.5, 9); p.quadTo(5, 9, 5, 10.5); p.lineTo(5, 13); p.quadTo(5, 15, 7, 15);
                    g.draw(p);
                    p = new Path2D.Float();
                    p.moveTo(11, 3); p.quadTo(13, 3, 13, 5); p.lineTo(13, 7.5); p.quadTo(13, 9, 14.5, 9); p.quadTo(13, 9, 13, 10.5); p.lineTo(13, 13); p.quadTo(13, 15, 11, 15);
                    g.draw(p); break;
                case CHECK: line(g, 4, 9.5, 7.5, 13); line(g, 7, 13, 14, 5); break;
                case ERROR: g.draw(new java.awt.geom.Ellipse2D.Float(2.5f, 2.5f, 13, 13)); line(g, 9, 5.5, 9, 10); g.fillOval(8, 12, 2, 2); break;
                case DOT: g.fillOval(5, 5, 8, 8); break;
                case TEXT: line(g, 4, 5, 14, 5); line(g, 4, 9, 14, 9); line(g, 7, 13, 14, 13); break;
            }
        }
    }

    // ======================= الأزرار =======================

    enum Kind { PRIMARY, GHOST, SUBTLE, DANGER }

    /** زر مسطح بزوايا دائرية وحالات تمرير وضغط. */
    static class Button extends JButton {
        Kind kind;
        int radius = 9;
        Button(String text, Ico icon, Kind kind) {
            super(text);
            this.kind = kind;
            if (icon != null) setIcon(new Icon(icon, 17));
            setFont(f(Font.PLAIN, 14));
            setFocusable(false);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setRolloverEnabled(true);
            setIconTextGap(7);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setMargin(new Insets(0, 0, 0, 0));
            boolean iconOnly = text == null || text.isEmpty();
            setBorder(new EmptyBorder(7, iconOnly ? 8 : 13, 7, iconOnly ? 8 : 13));
            setHorizontalTextPosition(SwingConstants.LEADING);
            if (kind == Kind.PRIMARY) setFont(f(Font.BOLD, 14));
        }
        @Override protected void paintComponent(Graphics g0) {
            Theme t = Theme.current;
            Graphics2D g = (Graphics2D) g0.create();
            aa(g);
            ButtonModel m = getModel();
            Color bg = null, fg;
            boolean en = isEnabled();
            switch (kind) {
                case PRIMARY:
                    bg = !en ? t.hover : m.isPressed() ? t.accentPress : m.isRollover() ? t.accentHover : t.accent;
                    fg = en ? t.onAccent : t.textFaint; break;
                case DANGER:
                    bg = !en ? null : m.isPressed() ? Theme.alpha(t.err, 70) : m.isRollover() ? Theme.alpha(t.err, 45) : Theme.alpha(t.err, 26);
                    fg = en ? t.err : t.textFaint; break;
                case SUBTLE:
                    bg = m.isPressed() ? t.press : m.isRollover() ? t.hover : t.chip;
                    fg = en ? t.text : t.textFaint; break;
                default:
                    bg = m.isPressed() ? t.press : m.isRollover() ? t.hover : null;
                    fg = en ? t.text : t.textFaint;
            }
            if (bg != null) {
                g.setColor(bg);
                g.fill(new RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), radius * 2, radius * 2));
            }
            setForeground(fg);
            g.dispose();
            super.paintComponent(g0);
        }
    }

    // ======================= أشرطة التمرير =======================

    static final class ScrollUI extends BasicScrollBarUI {
        @Override protected void configureScrollBarColors() { }
        @Override protected JButton createDecreaseButton(int o) { return zero(); }
        @Override protected JButton createIncreaseButton(int o) { return zero(); }
        private JButton zero() { JButton b = new JButton(); Dimension d = new Dimension(0, 0); b.setPreferredSize(d); b.setMinimumSize(d); b.setMaximumSize(d); return b; }
        @Override protected void paintTrack(Graphics g, JComponent c, Rectangle r) { /* شفاف: تظهر خلفية اللوحة */ }
        @Override protected void paintThumb(Graphics g0, JComponent c, Rectangle r) {
            if (r.isEmpty() || !scrollbar.isEnabled()) return;
            Graphics2D g = (Graphics2D) g0.create();
            aa(g);
            Theme t = Theme.current;
            g.setColor(Theme.alpha(t.text, isDragging ? 110 : isThumbRollover() ? 80 : 45));
            boolean v = scrollbar.getOrientation() == Adjustable.VERTICAL;
            int pad = 3;
            if (v) g.fill(new RoundRectangle2D.Float(r.x + pad, r.y + 2, r.width - pad * 2, r.height - 4, r.width - pad * 2, r.width - pad * 2));
            else g.fill(new RoundRectangle2D.Float(r.x + 2, r.y + pad, r.width - 4, r.height - pad * 2, r.height - pad * 2, r.height - pad * 2));
            g.dispose();
        }
        @Override public Dimension getPreferredSize(JComponent c) {
            return scrollbar.getOrientation() == Adjustable.VERTICAL ? new Dimension(11, 48) : new Dimension(48, 11);
        }
    }

    static JScrollPane scroll(Component view) {
        JScrollPane sp = new JScrollPane(view);
        styleScroll(sp);
        return sp;
    }

    static void styleScroll(JScrollPane sp) {
        sp.setBorder(BorderFactory.createEmptyBorder());
        sp.setViewportBorder(null);
        sp.setOpaque(false);
        sp.getVerticalScrollBar().setUI(new ScrollUI());
        sp.getHorizontalScrollBar().setUI(new ScrollUI());
        sp.getVerticalScrollBar().setUnitIncrement(18);
        sp.getHorizontalScrollBar().setUnitIncrement(18);
        sp.getVerticalScrollBar().setOpaque(false);
        sp.getHorizontalScrollBar().setOpaque(false);
        JPanel corner = new JPanel();
        corner.setOpaque(false);
        sp.setCorner(JScrollPane.LOWER_RIGHT_CORNER, corner);
        sp.setCorner(JScrollPane.LOWER_LEFT_CORNER, new JPanel() {{ setOpaque(false); }});
    }

    /** لوحة تأخذ عرض منطقة التمرير (للقوائم الرأسية). */
    static class WidthPanel extends JPanel implements Scrollable {
        WidthPanel(LayoutManager lm) { super(lm); setOpaque(false); }
        public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
        public int getScrollableUnitIncrement(Rectangle r, int o, int d) { return 18; }
        public int getScrollableBlockIncrement(Rectangle r, int o, int d) { return r.height - 40; }
        public boolean getScrollableTracksViewportWidth() { return true; }
        public boolean getScrollableTracksViewportHeight() { return false; }
    }

    // ======================= التبويبات =======================

    static final class TabsUI extends BasicTabbedPaneUI {
        @Override protected void installDefaults() {
            super.installDefaults();
            tabInsets = new Insets(9, 16, 9, 16);
            selectedTabPadInsets = new Insets(0, 0, 0, 0);
            tabAreaInsets = new Insets(0, 10, 0, 10);
            contentBorderInsets = new Insets(0, 0, 0, 0);
        }
        @Override protected void paintTabArea(Graphics g, int placement, int sel) {
            Rectangle r = tabPane.getBounds();
            g.setColor(Theme.current.header);
            g.fillRect(0, 0, r.width, calculateTabAreaHeight(placement, runCount, maxTabHeight));
            g.setColor(Theme.current.border);
            int h = calculateTabAreaHeight(placement, runCount, maxTabHeight);
            g.fillRect(0, h - 1, r.width, 1);
            super.paintTabArea(g, placement, sel);
        }
        @Override protected void paintTabBackground(Graphics g, int p, int i, int x, int y, int w, int h, boolean sel) { }
        @Override protected void paintTabBorder(Graphics g0, int p, int i, int x, int y, int w, int h, boolean sel) {
            if (!sel) return;
            Graphics2D g = (Graphics2D) g0.create();
            aa(g);
            g.setColor(Theme.current.accent);
            g.fill(new RoundRectangle2D.Float(x + 8, y + h - 3, w - 16, 3, 3, 3));
            g.dispose();
        }
        @Override protected void paintFocusIndicator(Graphics g, int p, Rectangle[] rects, int i, Rectangle ir, Rectangle tr, boolean sel) { }
        @Override protected void paintContentBorder(Graphics g, int p, int sel) { }
        @Override protected void paintText(Graphics g0, int p, Font font, FontMetrics fm, int i, String title, Rectangle tr, boolean sel) {
            Graphics2D g = (Graphics2D) g0.create();
            aa(g);
            g.setFont(sel ? font.deriveFont(Font.BOLD) : font);
            g.setColor(sel ? Theme.current.text : Theme.current.textDim);
            g.drawString(title, tr.x, tr.y + fm.getAscent());
            g.dispose();
        }
        @Override protected int calculateTabWidth(int p, int i, FontMetrics fm) {
            return super.calculateTabWidth(p, i, fm) + 6;
        }
    }

    static JTabbedPane tabs() {
        JTabbedPane t = new JTabbedPane();
        t.setUI(new TabsUI());
        t.setFont(f(Font.PLAIN, 14));
        t.setOpaque(false);
        t.setFocusable(false);
        rtl(t);
        return t;
    }

    // ======================= المقسّم =======================

    static void styleSplit(JSplitPane sp) {
        sp.setBorder(BorderFactory.createEmptyBorder());
        sp.setOpaque(false);
        sp.setDividerSize(5);
        sp.setContinuousLayout(true);
        sp.setUI(new BasicSplitPaneUI() {
            @Override public BasicSplitPaneDivider createDefaultDivider() {
                return new BasicSplitPaneDivider(this) {
                    @Override public void setBorder(Border b) { }
                    @Override public void paint(Graphics g) {
                        g.setColor(Theme.current.bg);
                        g.fillRect(0, 0, getWidth(), getHeight());
                        g.setColor(Theme.current.border);
                        if (splitPane.getOrientation() == JSplitPane.HORIZONTAL_SPLIT) g.fillRect(getWidth() / 2, 0, 1, getHeight());
                        else g.fillRect(0, getHeight() / 2, getWidth(), 1);
                    }
                };
            }
        });
    }

    // ======================= حقل البحث =======================

    static final class SearchField extends JTextField {
        final String placeholder;
        SearchField(String placeholder) {
            this.placeholder = placeholder;
            setFont(f(Font.PLAIN, 14));
            setOpaque(false);
            setBorder(new EmptyBorder(8, 34, 8, 12));
            rtl(this);
            addFocusListener(new FocusAdapter() {
                @Override public void focusGained(FocusEvent e) { repaint(); }
                @Override public void focusLost(FocusEvent e) { repaint(); }
            });
        }
        @Override public void updateUI() { super.updateUI(); setOpaque(false); }
        @Override protected void paintComponent(Graphics g0) {
            Theme t = Theme.current;
            Graphics2D g = (Graphics2D) g0.create();
            aa(g);
            g.setColor(t.chip);
            g.fill(new RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), 18, 18));
            g.setColor(isFocusOwner() ? t.accent : t.border);
            g.draw(new RoundRectangle2D.Float(0.5f, 0.5f, getWidth() - 1, getHeight() - 1, 18, 18));
            new Icon(Ico.SEARCH, 15, t.textDim).paintIcon(this, g, 11, (getHeight() - 15) / 2);
            setForeground(t.text);
            setCaretColor(t.accent);
            setSelectionColor(t.selection);
            setSelectedTextColor(t.text);
            g.dispose();
            super.paintComponent(g0);
            if (getText().isEmpty()) {
                Graphics2D g2 = (Graphics2D) g0.create();
                aa(g2);
                g2.setFont(getFont());
                g2.setColor(t.textFaint);
                FontMetrics fm = g2.getFontMetrics();
                Insets in = getInsets();
                g2.drawString(placeholder, getWidth() - in.right - fm.stringWidth(placeholder), (getHeight() + fm.getAscent() - fm.getDescent()) / 2);
                g2.dispose();
            }
        }
    }

    // ======================= لوحة بزوايا دائرية =======================

    static class Card extends JPanel {
        int radius = 14;
        boolean border = true;
        java.util.function.Supplier<Color> fill = () -> Theme.current.surface;
        Card(LayoutManager lm) { super(lm); setOpaque(false); }
        @Override protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            aa(g);
            g.setColor(fill.get());
            g.fill(new RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), radius * 2, radius * 2));
            if (border) {
                g.setColor(Theme.current.border);
                g.draw(new RoundRectangle2D.Float(0.5f, 0.5f, getWidth() - 1, getHeight() - 1, radius * 2, radius * 2));
            }
            g.dispose();
        }
    }

    /** لوحة تأخذ لون خلفيتها من السمة عند الرسم. */
    static class Panel extends JPanel {
        final java.util.function.Supplier<Color> color;
        Panel(LayoutManager lm, java.util.function.Supplier<Color> color) { super(lm); this.color = color; setOpaque(true); }
        @Override public Color getBackground() { return color == null ? super.getBackground() : color.get(); }
    }

    static JLabel label(String text, int style, float size, java.util.function.Supplier<Color> color) {
        JLabel l = new JLabel(text) {
            @Override public Color getForeground() { return color == null ? super.getForeground() : color.get(); }
        };
        l.setFont(f(style, size));
        return l;
    }

    /** يضبط ألوان القوائم المنبثقة وتلميحات الأدوات حسب السمة. */
    static void applyDefaults() {
        Theme t = Theme.current;
        UIManager.put("ToolTip.background", t.dark ? new Color(0x1F2937) : new Color(0x111827));
        UIManager.put("ToolTip.foreground", Color.WHITE);
        UIManager.put("ToolTip.border", BorderFactory.createEmptyBorder(6, 10, 6, 10));
        UIManager.put("ToolTip.font", f(Font.PLAIN, 13));
        UIManager.put("PopupMenu.background", t.surface);
        UIManager.put("PopupMenu.border", BorderFactory.createLineBorder(t.borderStrong));
        UIManager.put("MenuItem.background", t.surface);
        UIManager.put("MenuItem.foreground", t.text);
        UIManager.put("MenuItem.selectionBackground", t.hover);
        UIManager.put("MenuItem.selectionForeground", t.text);
        UIManager.put("MenuItem.font", f(Font.PLAIN, 14));
        UIManager.put("Separator.foreground", t.border);
        UIManager.put("OptionPane.messageFont", f(Font.PLAIN, 14));
        UIManager.put("OptionPane.buttonFont", f(Font.PLAIN, 14));
        UIManager.put("ToolTip.background", new Color(0x111827));
        ToolTipManager.sharedInstance().setInitialDelay(350);
    }
}
