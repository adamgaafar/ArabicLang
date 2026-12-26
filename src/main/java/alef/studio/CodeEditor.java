package alef.studio;

import alef.Builtins;
import alef.Lexer;
import alef.Text;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.event.UndoableEditEvent;
import javax.swing.text.*;
import javax.swing.undo.UndoManager;
import java.awt.*;
import java.awt.event.*;
import java.awt.font.TextAttribute;
import java.awt.geom.RoundRectangle2D;
import java.util.*;
import java.util.List;

/** محرر شفرة ألف: من اليمين لليسار، مع التلوين والإكمال التلقائي. */
final class CodeEditor extends JTextPane {

    static final Set<String> QUERY_WORDS = new HashSet<>();
    static final String[] QUERY_DISPLAY = {"اختر", "من", "حيث", "جمع حسب", "رتب حسب", "تنازليا", "تصاعديا", "حد", "تخطى", "بشرط", "باسم",
            "اربط", "اربط يسار", "على", "مميز", "أضف إلى", "حدث", "اجعل", "احذف من", "أنشئ جدول", "كرر", "مرات", "بين", "يشبه"};
    static {
        for (String w : new String[]{"اختر", "من", "حيث", "رتب", "حسب", "تصاعديا", "تنازليا", "تصاعدي", "تنازلي", "حد", "تخطى",
                "جمع", "صنف", "بشرط", "باسم", "اربط", "يسار", "على", "مميز", "أضف", "إلى", "حدث", "اجعل", "احذف", "أنشئ", "جدول",
                "في", "بين", "يشبه", "كرر", "مرات", "مرة"}) QUERY_WORDS.add(Text.norm(w));
    }

    final UndoManager undo = new UndoManager();
    float fontSize = 20f;
    int errorLine = -1;
    private boolean highlighting;
    private final javax.swing.Timer timer;
    private Runnable onChange = () -> { };
    private final Completion completion;

    CodeEditor() {
        StyledDocument doc = getStyledDocument();
        doc.putProperty("i18n", Boolean.TRUE);
        doc.putProperty(TextAttribute.RUN_DIRECTION, TextAttribute.RUN_DIRECTION_RTL);
        setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        setOpaque(false);
        setBorder(new EmptyBorder(14, 18, 40, 14));
        setFont(Ui.f(Font.PLAIN, fontSize));
        setDragEnabled(false);
        ToolTipManager.sharedInstance().registerComponent(this);
        timer = new javax.swing.Timer(110, e -> highlight());
        timer.setRepeats(false);
        completion = new Completion();
        doc.addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { changed(e); }
            public void removeUpdate(DocumentEvent e) { changed(e); }
            public void changedUpdate(DocumentEvent e) { }
        });
        doc.addUndoableEditListener((UndoableEditEvent e) -> {
            if (highlighting) return;
            if (e.getEdit() instanceof AbstractDocument.DefaultDocumentEvent
                    && ((AbstractDocument.DefaultDocumentEvent) e.getEdit()).getType() == DocumentEvent.EventType.CHANGE) return;
            undo.addEdit(e.getEdit());
        });
        addCaretListener(e -> repaint());
        addKeyListener(new Keys());
        addFocusListener(new FocusAdapter() { @Override public void focusLost(FocusEvent e) { completion.hide(); } });
        applyTheme();
    }

    void onChange(Runnable r) { onChange = r; }

    /** يفتح قائمة الإكمال (Ctrl+Space). */
    void complete() { completion.show(true); }

    @Override public Color getBackground() { return Theme.current.editor; }

    private void changed(DocumentEvent e) {
        if (highlighting) return;
        errorLine = -1;
        onChange.run();
        timer.restart();
    }

    void applyTheme() {
        Theme t = Theme.current;
        setForeground(t.text);
        setCaretColor(t.accent);
        setSelectionColor(t.selection);
        setSelectedTextColor(t.text);
        highlight();
        repaint();
    }

    void setFontSize(float s) {
        fontSize = Math.max(12, Math.min(44, s));
        setFont(Ui.f(Font.PLAIN, fontSize));
        highlight();
    }

    void setCode(String s) {
        setText(s);
        undo.discardAllEdits();
        highlight();
        setCaretPosition(0);
    }

    int lineOf(int offset) { return getDocument().getDefaultRootElement().getElementIndex(offset); }

    @SuppressWarnings("deprecation")
    Rectangle rect(int off) {
        try {
            try {
                java.lang.reflect.Method m = JTextComponent.class.getMethod("modelToView2D", int.class);
                Object r = m.invoke(this, off);
                return r == null ? null : ((java.awt.geom.Rectangle2D) r).getBounds();
            } catch (NoSuchMethodException e) { return modelToView(off); }
        } catch (Exception e) { return null; }
    }

    @SuppressWarnings("deprecation")
    int offsetAt(Point p) {
        try {
            java.lang.reflect.Method m = JTextComponent.class.getMethod("viewToModel2D", java.awt.geom.Point2D.class);
            return (Integer) m.invoke(this, p);
        } catch (Exception e) { return viewToModel(p); }
    }

    // ---------------- الرسم ----------------

    @Override protected void paintComponent(Graphics g0) {
        Theme t = Theme.current;
        Graphics2D g = (Graphics2D) g0.create();
        g.setColor(t.editor);
        g.fillRect(0, 0, getWidth(), getHeight());
        Element root = getDocument().getDefaultRootElement();
        band(g, root, lineOf(getCaretPosition()), t.currentLine);
        if (errorLine > 0 && errorLine <= root.getElementCount()) band(g, root, errorLine - 1, t.errorLine);
        g.dispose();
        super.paintComponent(g0);
    }

    private void band(Graphics2D g, Element root, int line, Color c) {
        if (line < 0 || line >= root.getElementCount()) return;
        Element el = root.getElement(line);
        Rectangle a = rect(el.getStartOffset());
        Rectangle b = rect(Math.max(el.getStartOffset(), el.getEndOffset() - 1));
        if (a == null) return;
        int y1 = Math.min(a.y, b == null ? a.y : b.y), y2 = Math.max(a.y + a.height, b == null ? 0 : b.y + b.height);
        g.setColor(c);
        g.fillRect(0, y1, getWidth(), y2 - y1);
    }

    @Override public boolean getScrollableTracksViewportWidth() { return true; }

    // ---------------- التلميحات ----------------

    @Override public String getToolTipText(MouseEvent e) {
        int off = offsetAt(e.getPoint());
        String w = wordAt(off);
        if (w == null) return null;
        Map<String, String> docs = Builtins.docs();
        String doc = docs.get(w);
        if (doc == null) for (Map.Entry<String, String> en : docs.entrySet()) if (Text.norm(en.getKey()).equals(Text.norm(w))) { w = en.getKey(); doc = en.getValue(); break; }
        return doc == null ? null : w + "  —  " + doc;
    }

    private String wordAt(int off) {
        try {
            String s = getDocument().getText(0, getDocument().getLength());
            if (off < 0 || off > s.length()) return null;
            int a = off, b = off;
            while (a > 0 && isWord(s.charAt(a - 1))) a--;
            while (b < s.length() && isWord(s.charAt(b))) b++;
            return a == b ? null : s.substring(a, b);
        } catch (BadLocationException e) { return null; }
    }

    static boolean isWord(char c) { return Character.isLetterOrDigit(c) || c == '_' || Text.isMark(c) || c == 'ـ'; }

    // ---------------- التلوين ----------------

    void highlight() {
        StyledDocument doc = getStyledDocument();
        String text;
        try { text = doc.getText(0, doc.getLength()); } catch (BadLocationException e) { return; }
        Theme t = Theme.current;
        highlighting = true;
        try {
            SimpleAttributeSet base = new SimpleAttributeSet();
            StyleConstants.setForeground(base, t.text);
            StyleConstants.setFontFamily(base, Ui.font);
            StyleConstants.setFontSize(base, (int) fontSize);
            doc.setCharacterAttributes(0, text.length(), base, true);
            SimpleAttributeSet para = new SimpleAttributeSet();
            StyleConstants.setAlignment(para, StyleConstants.ALIGN_RIGHT);
            StyleConstants.setLineSpacing(para, 0.18f);
            doc.setParagraphAttributes(0, text.length(), para, false);
            int i = 0, n = text.length();
            while (i < n) {
                char c = text.charAt(i);
                if (c == '#' || (c == '/' && i + 1 < n && text.charAt(i + 1) == '/')) {
                    int e = text.indexOf('\n', i); if (e < 0) e = n;
                    paint(doc, i, e, t.comment, false, true); i = e; continue;
                }
                if (c == '/' && i + 1 < n && text.charAt(i + 1) == '*') {
                    int e = text.indexOf("*/", i + 2); e = e < 0 ? n : e + 2;
                    paint(doc, i, e, t.comment, false, true); i = e; continue;
                }
                if (c == '"' || c == '«' || c == '\'') {
                    char close = c == '«' ? '»' : c;
                    int e = i + 1;
                    while (e < n && text.charAt(e) != close && text.charAt(e) != '\n') { if (text.charAt(e) == '\\') e++; e++; }
                    e = Math.min(n, e + 1);
                    paint(doc, i, e, t.str, false, false);
                    if (c != '\'') { // {تعبير} داخل النص
                        int k = i;
                        while ((k = text.indexOf('{', k)) >= 0 && k < e) {
                            int end = text.indexOf('}', k);
                            if (end < 0 || end >= e) break;
                            paint(doc, k, end + 1, t.text, false, false);
                            k = end + 1;
                        }
                    }
                    i = e; continue;
                }
                if (Text.isDigit(c)) {
                    int e = i;
                    while (e < n && (Text.isDigit(text.charAt(e)) || text.charAt(e) == '.' || text.charAt(e) == '٫')) e++;
                    paint(doc, i, e, t.num, false, false); i = e; continue;
                }
                if (Character.isLetter(c) || c == '_') {
                    int e = i;
                    while (e < n && isWord(text.charAt(e))) e++;
                    String w = Text.norm(text.substring(i, e));
                    if (Lexer.KEYWORDS.containsKey(w)) paint(doc, i, e, t.kw, true, false);
                    else if (QUERY_WORDS.contains(w)) paint(doc, i, e, t.query, true, false);
                    else if (Builtins.get(w) instanceof alef.Callable) {
                        int k = e; while (k < n && text.charAt(k) == ' ') k++;
                        if (k < n && text.charAt(k) == '(') paint(doc, i, e, t.fn, false, false);
                    }
                    i = e; continue;
                }
                i++;
            }
        } finally { highlighting = false; }
    }

    private static void paint(StyledDocument doc, int s, int e, Color c, boolean bold, boolean italic) {
        SimpleAttributeSet a = new SimpleAttributeSet();
        StyleConstants.setForeground(a, c);
        if (bold) StyleConstants.setBold(a, true);
        if (italic) StyleConstants.setItalic(a, true);
        doc.setCharacterAttributes(s, e - s, a, false);
    }

    // ---------------- لوحة المفاتيح ----------------

    private static final String OPEN = "([{\"«", CLOSE = ")]}\"»";

    private final class Keys extends KeyAdapter {
        @Override public void keyPressed(KeyEvent e) {
            if (completion.visible()) {
                switch (e.getKeyCode()) {
                    case KeyEvent.VK_DOWN: completion.move(1); e.consume(); return;
                    case KeyEvent.VK_UP: completion.move(-1); e.consume(); return;
                    case KeyEvent.VK_ENTER: case KeyEvent.VK_TAB: completion.accept(); e.consume(); return;
                    case KeyEvent.VK_ESCAPE: completion.hide(); e.consume(); return;
                    default: break;
                }
            }
            int mods = e.getModifiersEx();
            boolean ctrl = (mods & (InputEvent.CTRL_DOWN_MASK | InputEvent.META_DOWN_MASK)) != 0;
            if (e.getKeyCode() == KeyEvent.VK_ENTER && mods == 0) { newline(); e.consume(); }
            else if (e.getKeyCode() == KeyEvent.VK_TAB && mods == 0) { indent(true); e.consume(); }
            else if (e.getKeyCode() == KeyEvent.VK_TAB && (mods & InputEvent.SHIFT_DOWN_MASK) != 0) { indent(false); e.consume(); }
            else if (e.getKeyCode() == KeyEvent.VK_BACK_SPACE && mods == 0 && deletePair()) e.consume();
            else if (ctrl && e.getKeyCode() == KeyEvent.VK_SLASH) { toggleComment(); e.consume(); }
            else if (ctrl && e.getKeyCode() == KeyEvent.VK_D) { duplicateLine(); e.consume(); }
            else if (ctrl && e.getKeyCode() == KeyEvent.VK_SPACE) { completion.show(true); e.consume(); }
        }

        @Override public void keyTyped(KeyEvent e) {
            char c = e.getKeyChar();
            if ((e.getModifiersEx() & (InputEvent.CTRL_DOWN_MASK | InputEvent.ALT_DOWN_MASK | InputEvent.META_DOWN_MASK)) != 0) return;
            int open = OPEN.indexOf(c), close = CLOSE.indexOf(c);
            String next = charAfter();
            if (close >= 0 && next.equals(String.valueOf(c)) && getSelectionStart() == getSelectionEnd()) {
                setCaretPosition(getCaretPosition() + 1);
                e.consume();
                return;
            }
            if (open >= 0 && (next.isEmpty() || Character.isWhitespace(next.charAt(0)) || CLOSE.indexOf(next.charAt(0)) >= 0 || next.equals("،"))) {
                String sel = getSelectedText();
                if (c == '"' && quoteCountOnLineIsOdd()) return;
                replaceSelection(c + (sel == null ? "" : sel) + CLOSE.charAt(open));
                setCaretPosition(getCaretPosition() - 1);
                e.consume();
                return;
            }
            SwingUtilities.invokeLater(() -> {
                if (isWord(c)) completion.show(false); else completion.hide();
            });
        }
    }

    private String charAfter() {
        try {
            int p = getCaretPosition();
            return p < getDocument().getLength() ? getDocument().getText(p, 1) : "";
        } catch (BadLocationException e) { return ""; }
    }

    private boolean quoteCountOnLineIsOdd() {
        try {
            Element el = getDocument().getDefaultRootElement().getElement(lineOf(getCaretPosition()));
            String before = getDocument().getText(el.getStartOffset(), getCaretPosition() - el.getStartOffset());
            int q = 0;
            for (char ch : before.toCharArray()) if (ch == '"') q++;
            return q % 2 == 1;
        } catch (BadLocationException e) { return false; }
    }

    private boolean deletePair() {
        try {
            int p = getCaretPosition();
            if (p == 0 || p >= getDocument().getLength() || getSelectionStart() != getSelectionEnd()) return false;
            String s = getDocument().getText(p - 1, 2);
            int i = OPEN.indexOf(s.charAt(0));
            if (i >= 0 && CLOSE.charAt(i) == s.charAt(1)) { getDocument().remove(p - 1, 2); return true; }
        } catch (BadLocationException ignored) { }
        return false;
    }

    private void newline() {
        try {
            int caret = getCaretPosition();
            Document d = getDocument();
            Element line = d.getDefaultRootElement().getElement(lineOf(caret));
            String text = d.getText(line.getStartOffset(), caret - line.getStartOffset());
            StringBuilder ind = new StringBuilder();
            for (char ch : text.toCharArray()) { if (ch == ' ' || ch == '\t') ind.append(ch); else break; }
            String tr = text.trim();
            String next = charAfter();
            if (tr.endsWith("{") || tr.endsWith("}") && !tr.startsWith("}")) {
                if (next.equals("}") || next.equals("{")) {
                    replaceSelection("\n" + ind + "    \n" + ind);
                    setCaretPosition(getCaretPosition() - 1 - ind.length());
                    return;
                }
                ind.append("    ");
            }
            replaceSelection("\n" + ind);
        } catch (BadLocationException ignored) { }
    }

    private int[] selectedLines() {
        int a = lineOf(getSelectionStart()), b = lineOf(Math.max(getSelectionStart(), getSelectionEnd() - (getSelectionEnd() > getSelectionStart() ? 1 : 0)));
        return new int[]{a, b};
    }

    private void indent(boolean in) {
        if (getSelectionStart() == getSelectionEnd() && in) { replaceSelection("    "); return; }
        int[] ls = selectedLines();
        Element root = getDocument().getDefaultRootElement();
        try {
            for (int i = ls[1]; i >= ls[0]; i--) {
                int s = root.getElement(i).getStartOffset();
                if (in) getDocument().insertString(s, "    ", null);
                else {
                    String head = getDocument().getText(s, Math.min(4, root.getElement(i).getEndOffset() - s));
                    int k = 0; while (k < head.length() && head.charAt(k) == ' ') k++;
                    if (k > 0) getDocument().remove(s, k);
                }
            }
        } catch (BadLocationException ignored) { }
    }

    void toggleComment() {
        int[] ls = selectedLines();
        Element root = getDocument().getDefaultRootElement();
        try {
            boolean all = true;
            for (int i = ls[0]; i <= ls[1]; i++) {
                Element el = root.getElement(i);
                String s = getDocument().getText(el.getStartOffset(), el.getEndOffset() - el.getStartOffset()).trim();
                if (!s.isEmpty() && !s.startsWith("#")) all = false;
            }
            for (int i = ls[1]; i >= ls[0]; i--) {
                Element el = root.getElement(i);
                String s = getDocument().getText(el.getStartOffset(), el.getEndOffset() - el.getStartOffset());
                int k = 0; while (k < s.length() && s.charAt(k) == ' ') k++;
                if (all) {
                    if (s.startsWith("# ", k)) getDocument().remove(el.getStartOffset() + k, 2);
                    else if (s.startsWith("#", k)) getDocument().remove(el.getStartOffset() + k, 1);
                } else if (!s.trim().isEmpty()) getDocument().insertString(el.getStartOffset() + k, "# ", null);
            }
        } catch (BadLocationException ignored) { }
    }

    private void duplicateLine() {
        Element el = getDocument().getDefaultRootElement().getElement(lineOf(getCaretPosition()));
        try {
            String s = getDocument().getText(el.getStartOffset(), el.getEndOffset() - el.getStartOffset());
            if (!s.endsWith("\n")) s = "\n" + s;
            getDocument().insertString(el.getEndOffset() - (s.startsWith("\n") ? 1 : 0), s, null);
        } catch (BadLocationException ignored) { }
    }

    // ---------------- الإكمال التلقائي ----------------

    private final class Completion {
        private JWindow win;
        private final DefaultListModel<String[]> model = new DefaultListModel<>();
        private final JList<String[]> list = new JList<>(model);
        private int wordStart;

        Completion() {
            list.setCellRenderer(new ListCellRenderer<String[]>() {
                final JPanel p = new JPanel(new BorderLayout(10, 0));
                final JLabel name = new JLabel(), kind = new JLabel();
                { p.add(name, BorderLayout.LINE_START); p.add(kind, BorderLayout.LINE_END); p.setBorder(new EmptyBorder(5, 12, 5, 12)); Ui.rtl(p); }
                public Component getListCellRendererComponent(JList<? extends String[]> l, String[] v, int i, boolean sel, boolean f) {
                    Theme t = Theme.current;
                    p.setBackground(sel ? t.selection : t.surface);
                    name.setText(v[0]);
                    name.setFont(Ui.f(Font.PLAIN, 15));
                    name.setForeground(v[1].equals("دالة") ? t.fn : v[1].equals("كلمة") ? t.kw : v[1].equals("استعلام") ? t.query : t.text);
                    kind.setText(v[1]);
                    kind.setFont(Ui.f(Font.PLAIN, 12));
                    kind.setForeground(t.textFaint);
                    return p;
                }
            });
            list.setFocusable(false);
            list.addMouseListener(new MouseAdapter() {
                @Override public void mouseClicked(MouseEvent e) { if (e.getClickCount() >= 1) accept(); }
            });
        }

        boolean visible() { return win != null && win.isVisible(); }

        void hide() { if (win != null) win.setVisible(false); }

        void move(int d) {
            int i = list.getSelectedIndex() + d;
            if (i < 0) i = model.size() - 1;
            if (i >= model.size()) i = 0;
            list.setSelectedIndex(i);
            list.ensureIndexIsVisible(i);
        }

        void show(boolean force) {
            String text;
            try { text = getDocument().getText(0, getDocument().getLength()); } catch (BadLocationException e) { return; }
            int caret = getCaretPosition();
            int a = caret;
            while (a > 0 && isWord(text.charAt(a - 1))) a--;
            String prefix = text.substring(a, caret);
            if (!force && prefix.length() < 2) { hide(); return; }
            if (inStringOrComment(text, a)) { hide(); return; }
            wordStart = a;
            String np = Text.norm(prefix);
            model.clear();
            LinkedHashMap<String, String> found = new LinkedHashMap<>();
            for (String k : QUERY_DISPLAY) if (Text.norm(k).startsWith(np) && !Text.norm(k).equals(np)) found.put(k, "استعلام");
            for (String k : new TreeSet<>(Lexer.KEYWORDS.values())) if (Text.norm(k).startsWith(np) && !Text.norm(k).equals(np)) found.putIfAbsent(k, "كلمة");
            for (String k : Builtins.names()) if (Text.norm(k).startsWith(np) && !Text.norm(k).equals(np)) found.putIfAbsent(k, Builtins.get(k) instanceof alef.Callable ? "دالة" : "ثابت");
            // المتغيرات في الملف
            Set<String> vars = new TreeSet<>();
            int i = 0;
            while (i < text.length()) {
                if (isWord(text.charAt(i)) && !Character.isDigit(text.charAt(i))) {
                    int e = i; while (e < text.length() && isWord(text.charAt(e))) e++;
                    String w = text.substring(i, e);
                    if (i != a && w.length() > 1 && Text.norm(w).startsWith(np) && !Text.norm(w).equals(np)) vars.add(w);
                    i = e;
                } else i++;
            }
            for (String v : vars) found.putIfAbsent(v, "متغير");
            if (found.isEmpty()) { hide(); return; }
            int count = 0;
            for (Map.Entry<String, String> en : found.entrySet()) { if (count++ >= 40) break; model.addElement(new String[]{en.getKey(), en.getValue()}); }
            list.setSelectedIndex(0);
            if (win == null) {
                Window owner = SwingUtilities.getWindowAncestor(CodeEditor.this);
                win = new JWindow(owner);
                win.setFocusableWindowState(false);
                Ui.Card card = new Ui.Card(new BorderLayout());
                card.radius = 10;
                card.setBorder(new EmptyBorder(5, 5, 5, 5));
                JScrollPane sp = Ui.scroll(list);
                card.add(sp, BorderLayout.CENTER);
                win.setContentPane(card);
                try { win.setBackground(new Color(0, 0, 0, 0)); } catch (Exception ignored) { }
            }
            list.setBackground(Theme.current.surface);
            Rectangle r = rect(caret);
            if (r == null) return;
            Point p = new Point(r.x, r.y + r.height + 4);
            SwingUtilities.convertPointToScreen(p, CodeEditor.this);
            int w = 300, h = Math.min(model.size(), 8) * 31 + 12;
            win.setSize(w, h);
            win.setLocation(p.x - w + 20, p.y);
            win.setVisible(true);
            win.repaint();
        }

        void accept() {
            String[] v = list.getSelectedValue();
            if (v == null) { hide(); return; }
            hide();
            try {
                int caret = getCaretPosition();
                getDocument().remove(wordStart, caret - wordStart);
                boolean fn = v[1].equals("دالة");
                String ins = v[0] + (fn && !charAfter().equals("(") ? "()" : "");
                getDocument().insertString(wordStart, ins, null);
                if (fn && ins.endsWith("()")) setCaretPosition(wordStart + ins.length() - 1);
            } catch (BadLocationException ignored) { }
        }

        private boolean inStringOrComment(String text, int pos) {
            int ls = text.lastIndexOf('\n', pos - 1) + 1;
            boolean str = false;
            for (int i = ls; i < pos; i++) {
                char c = text.charAt(i);
                if (!str && c == '#') return true;
                if (c == '"') str = !str;
            }
            return str;
        }
    }

    // ---------------- أرقام الأسطر ----------------

    static final class Gutter extends JComponent {
        private final CodeEditor ed;
        Gutter(CodeEditor ed) {
            this.ed = ed;
            setOpaque(true);
            ed.getDocument().addDocumentListener(new DocumentListener() {
                public void insertUpdate(DocumentEvent e) { refresh(); }
                public void removeUpdate(DocumentEvent e) { refresh(); }
                public void changedUpdate(DocumentEvent e) { refresh(); }
            });
            ed.addCaretListener(e -> repaint());
            ed.addComponentListener(new ComponentAdapter() { @Override public void componentResized(ComponentEvent e) { refresh(); } });
        }
        private void refresh() { SwingUtilities.invokeLater(() -> { revalidate(); repaint(); }); }
        private Font numFont() { return Ui.f(Font.PLAIN, Math.max(11, ed.fontSize - 5)); }
        @Override public Dimension getPreferredSize() {
            int lines = ed.getDocument().getDefaultRootElement().getElementCount();
            FontMetrics fm = getFontMetrics(numFont());
            return new Dimension(fm.stringWidth(Text.arabicDigits(String.valueOf(Math.max(99, lines)))) + 34, ed.getPreferredSize().height);
        }
        @Override protected void paintComponent(Graphics g0) {
            Theme t = Theme.current;
            Graphics2D g = (Graphics2D) g0;
            Ui.aa(g);
            Rectangle clip = g.getClipBounds();
            g.setColor(t.gutter);
            g.fillRect(clip.x, clip.y, clip.width, clip.height);
            g.setFont(numFont());
            FontMetrics fm = g.getFontMetrics();
            Element root = ed.getDocument().getDefaultRootElement();
            int caretLine = ed.lineOf(ed.getCaretPosition());
            for (int i = 0; i < root.getElementCount(); i++) {
                Rectangle r = ed.rect(root.getElement(i).getStartOffset());
                if (r == null) continue;
                if (r.y + r.height < clip.y) continue;
                if (r.y > clip.y + clip.height) break;
                if (i == caretLine) { g.setColor(t.currentLine); g.fillRect(0, r.y, getWidth(), r.height); }
                String s = Text.arabicDigits(String.valueOf(i + 1));
                int y = r.y + (r.height + fm.getAscent() - fm.getDescent()) / 2;
                if (i + 1 == ed.errorLine) {
                    g.setColor(t.err);
                    g.fill(new RoundRectangle2D.Float(getWidth() / 2f - 12, r.y + r.height / 2f - 10, 24, 20, 10, 10));
                    g.setColor(Color.WHITE);
                } else g.setColor(i == caretLine ? t.text : t.textFaint);
                g.drawString(s, (getWidth() - fm.stringWidth(s)) / 2, y);
            }
        }
    }

    static List<String> lines(String s) { return Arrays.asList(s.split("\n", -1)); }
}
