package alef.studio;

import alef.AlefError;
import alef.Builtins;
import alef.Interp;
import alef.Table;
import alef.Text;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.text.*;
import java.awt.*;
import java.awt.datatransfer.Clipboard;
import java.awt.datatransfer.DataFlavor;
import java.awt.event.*;
import java.awt.font.TextAttribute;
import java.awt.geom.RoundRectangle2D;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.prefs.Preferences;

/** استوديو ألف (AStudio): محرر عربي من اليمين لليسار للغة ألف. */
public final class Studio extends JFrame {

    private final Preferences prefs = Preferences.userRoot().node("alef/studio");
    private final CodeEditor editor = new CodeEditor();
    private final Output output = new Output();
    private final JTabbedPane tables = Ui.tabs();
    private final CardLayout bottomCards = new CardLayout();
    private final JPanel bottomBody = new JPanel(bottomCards);
    private TabStrip bottomStrip;
    private final JLabel status = Ui.label("جاهز", Font.PLAIN, 13, () -> Theme.current.textDim);
    private final Dot statusDot = new Dot();
    private final JLabel position = Ui.label("", Font.PLAIN, 13, () -> Theme.current.textDim);
    private final JLabel fileLabel = Ui.label("", Font.PLAIN, 14, () -> Theme.current.textDim);
    private Ui.Button runButton, stopButton, themeButton;
    private JSplitPane vsplit, hsplit;
    private FindBar findBar;
    private File file;
    private boolean dirty;
    private volatile Interp running;
    private java.util.function.IntConsumer sideSelect;

    // ======================= التشغيل =======================

    public static void open(File f) {
        if (System.getProperty("alef.snapshot") != null) System.setProperty("awt.useSystemAAFontSettings", "on");
        System.setProperty("sun.java2d.noddraw", "true");
        try { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()); } catch (Exception ignored) { }
        SwingUtilities.invokeLater(() -> {
            Studio s = new Studio();
            if (f != null && f.exists()) s.load(f); else s.newFile(true);
            s.setVisible(true);
            s.layoutSplits();
            if (Integer.getInteger("alef.snapshot.side", 0) == 1) s.sideSelect.accept(1);
            String snap = System.getProperty("alef.snapshot");
            if (snap != null) s.snapshot(new File(snap), Boolean.getBoolean("alef.snapshot.run"), Integer.getInteger("alef.snapshot.tab", 0));
        });
    }

    public static void main(String[] args) { open(args.length > 0 ? new File(args[0]) : null); }

    private static String pickFont(String... names) {
        Set<String> have = new HashSet<>(Arrays.asList(GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames()));
        for (String n : names) if (have.contains(n)) return n;
        return Font.DIALOG;
    }

    private Studio() {
        super("استوديو ألف — AStudio");
        Ui.font = System.getProperty("alef.font") != null ? System.getProperty("alef.font")
                : pickFont("Segoe UI", "Tahoma", "Noto Sans Arabic", "Noto Naskh Arabic", "Arial", "DejaVu Sans");
        String th = System.getProperty("alef.theme", prefs.get("theme", "dark"));
        Theme.current = th.equals("light") ? Theme.LIGHT : Theme.DARK;
        Ui.applyDefaults();
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        String size = System.getProperty("alef.snapshot.size");
        if (size != null) { String[] p = size.split("x"); setSize(Integer.parseInt(p[0]), Integer.parseInt(p[1])); }
        else setSize(prefs.getInt("w", 1320), prefs.getInt("h", 880));
        setMinimumSize(new Dimension(900, 600));
        setLocationRelativeTo(null);
        List<Image> icons = new ArrayList<>();
        URL icon = Studio.class.getResource("icon.png");
        if (icon != null) icons.add(new ImageIcon(icon).getImage());
        if (!icons.isEmpty()) setIconImages(icons);
        editor.setFontSize(prefs.getFloat("font", 20f));

        Ui.Panel root = new Ui.Panel(new BorderLayout(), () -> Theme.current.bg);
        root.add(header(), BorderLayout.NORTH);

        vsplit = new JSplitPane(JSplitPane.VERTICAL_SPLIT, editorArea(), bottomArea());
        vsplit.setResizeWeight(0.6);
        Ui.styleSplit(vsplit);
        hsplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, vsplit, sidebar());
        hsplit.setResizeWeight(1.0);
        Ui.styleSplit(hsplit);
        Ui.Panel body = new Ui.Panel(new BorderLayout(), () -> Theme.current.bg);
        body.setBorder(new EmptyBorder(0, 10, 0, 0));
        body.add(hsplit, BorderLayout.CENTER);
        root.add(body, BorderLayout.CENTER);
        root.add(statusBar(), BorderLayout.SOUTH);
        setContentPane(root);

        editor.onChange(() -> { if (!dirty) { dirty = true; updateTitle(); } });
        editor.addCaretListener(e -> updatePosition());
        editor.setTransferHandler(new DropHandler(editor.getTransferHandler()));
        addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent e) {
                if (!confirmDiscard()) return;
                prefs.putInt("w", getWidth()); prefs.putInt("h", getHeight());
                dispose();
                System.exit(0);
            }
        });
        bindKeys();
        updatePosition();
    }

    private void layoutSplits() {
        hsplit.setDividerLocation(Math.max(500, hsplit.getWidth() - 310));
        vsplit.setDividerLocation((int) (vsplit.getHeight() * 0.58));
    }

    /** يحفظ صورة للنافذة (للتوثيق والفيديو). alef.snapshot.scale=2 لصورة عالية الدقة. */
    private void snapshot(File out, boolean run, int tab) {
        if (run) runProgram();
        Timer t = new Timer(run ? 2600 : 900, e -> {
            if (tab > 0) showBottom(tab);
            getRootPane().revalidate();
            Timer t2 = new Timer(600, e2 -> {
                try {
                    double scale = Double.parseDouble(System.getProperty("alef.snapshot.scale", "1"));
                    JRootPane rp = getRootPane();
                    java.awt.image.BufferedImage img = new java.awt.image.BufferedImage((int) (rp.getWidth() * scale), (int) (rp.getHeight() * scale), java.awt.image.BufferedImage.TYPE_INT_RGB);
                    Graphics2D g = img.createGraphics();
                    g.scale(scale, scale);
                    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                    rp.paint(g);
                    g.dispose();
                    javax.imageio.ImageIO.write(img, "png", out);
                } catch (Exception ex) { ex.printStackTrace(); }
                System.exit(0);
            });
            t2.setRepeats(false);
            t2.start();
        });
        t.setRepeats(false);
        t.start();
    }

    // ======================= الشريط العلوي =======================

    private JComponent header() {
        Ui.Panel bar = new Ui.Panel(new BorderLayout(), () -> Theme.current.header) {
            @Override protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                g.setColor(Theme.current.border);
                g.fillRect(0, getHeight() - 1, getWidth(), 1);
            }
        };
        bar.setBorder(new EmptyBorder(9, 16, 9, 12));

        JPanel brand = new JPanel(new FlowLayout(FlowLayout.LEADING, 10, 0));
        brand.setOpaque(false);
        URL icon = Studio.class.getResource("icon.png");
        if (icon != null) brand.add(new JLabel(new ImageIcon(new ImageIcon(icon).getImage().getScaledInstance(32, 32, Image.SCALE_SMOOTH))));
        JLabel name = Ui.label("استوديو ألف", Font.BOLD, 19, () -> Theme.current.text);
        brand.add(name);
        JLabel slash = Ui.label("/", Font.PLAIN, 18, () -> Theme.current.textFaint);
        brand.add(slash);
        brand.add(fileLabel);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEADING, 4, 0));
        actions.setOpaque(false);
        Ui.Button examples = tool("أمثلة", Ui.Ico.BOOK, "برامج جاهزة للتعلّم");
        examples.addActionListener(e -> examplesMenu().show(examples, 0, examples.getHeight() + 4));
        actions.add(examples);
        actions.add(tool("بيانات", Ui.Ico.DATA, "افتح ملف CSV أو Excel أو JSON واكتب كود قراءته", e -> openData()));
        actions.add(sep());
        actions.add(tool("", Ui.Ico.NEW, "ملف جديد (Ctrl+N)", e -> newFile(false)));
        actions.add(tool("", Ui.Ico.OPEN, "فتح (Ctrl+O)", e -> openFile()));
        actions.add(tool("", Ui.Ico.SAVE, "حفظ (Ctrl+S)", e -> save(false)));
        actions.add(sep());
        actions.add(tool("", Ui.Ico.MINUS, "تصغير الخط (Ctrl+-)", e -> zoom(-2)));
        actions.add(tool("", Ui.Ico.PLUS, "تكبير الخط (Ctrl+=)", e -> zoom(2)));
        themeButton = tool("", Theme.current.dark ? Ui.Ico.SUN : Ui.Ico.MOON, "تبديل السمة: فاتح / داكن", e -> toggleTheme());
        actions.add(themeButton);
        actions.add(sep());
        stopButton = new Ui.Button("إيقاف", Ui.Ico.STOP, Ui.Kind.DANGER);
        stopButton.setToolTipText("إيقاف البرنامج (Shift+F5)");
        stopButton.addActionListener(e -> stopProgram());
        stopButton.setEnabled(false);
        actions.add(stopButton);
        runButton = new Ui.Button("تشغيل", Ui.Ico.PLAY, Ui.Kind.PRIMARY);
        runButton.setToolTipText("تشغيل البرنامج (F5 أو Ctrl+Enter)");
        runButton.setBorder(new EmptyBorder(8, 18, 8, 16));
        runButton.addActionListener(e -> runProgram());
        actions.add(runButton);

        bar.add(brand, BorderLayout.LINE_START);
        bar.add(actions, BorderLayout.LINE_END);
        Ui.rtl(bar);
        return bar;
    }

    private Ui.Button tool(String text, Ui.Ico icon, String tip, ActionListener l) {
        Ui.Button b = tool(text, icon, tip);
        b.addActionListener(l);
        return b;
    }

    private Ui.Button tool(String text, Ui.Ico icon, String tip) {
        Ui.Button b = new Ui.Button(text, icon, Ui.Kind.GHOST);
        b.setToolTipText(tip);
        return b;
    }

    private JComponent sep() {
        JComponent s = new JComponent() {
            @Override protected void paintComponent(Graphics g) {
                g.setColor(Theme.current.border);
                g.fillRect(getWidth() / 2, 6, 1, getHeight() - 12);
            }
        };
        s.setPreferredSize(new Dimension(13, 34));
        return s;
    }

    private JPopupMenu examplesMenu() {
        JPopupMenu m = new JPopupMenu();
        m.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(Theme.current.borderStrong), new EmptyBorder(4, 0, 4, 0)));
        File dir = examplesDir();
        File[] files = dir == null ? null : dir.listFiles((d, n) -> n.endsWith(".alef") || n.endsWith(".alam"));
        if (files == null || files.length == 0) {
            JMenuItem none = new JMenuItem("لا توجد أمثلة");
            none.setEnabled(false);
            m.add(none);
        } else {
            Arrays.sort(files);
            for (File f : files) {
                String label = f.getName().replaceAll("\\.(alef|alam)$", "");
                try {
                    String first = Interp.readSource(f).split("\n", 2)[0].trim();
                    if (first.startsWith("#")) label = first.substring(1).trim();
                } catch (IOException ignored) { }
                JMenuItem it = new JMenuItem(label);
                it.setFont(Ui.f(Font.PLAIN, 15));
                it.setBorder(new EmptyBorder(8, 16, 8, 16));
                it.setBackground(Theme.current.surface);
                it.setForeground(Theme.current.text);
                it.addActionListener(e -> { if (confirmDiscard()) load(f); });
                m.add(it);
            }
        }
        Ui.rtl(m);
        return m;
    }

    static File appDir() {
        try {
            File loc = new File(Studio.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            return loc.isFile() ? loc.getParentFile() : loc;
        } catch (Exception e) { return new File("."); }
    }

    static File examplesDir() {
        File app = appDir();
        for (File c : new File[]{new File(app, "examples"), new File(app.getParentFile(), "examples"), new File("examples")})
            if (c.isDirectory()) return c;
        return null;
    }

    // ======================= المحرر =======================

    private JComponent editorArea() {
        Ui.Card card = new Ui.Card(new BorderLayout());
        card.fill = () -> Theme.current.editor;
        card.radius = 14;
        card.setBorder(new EmptyBorder(1, 1, 1, 1));
        JScrollPane sp = Ui.scroll(editor);
        sp.setRowHeaderView(new CodeEditor.Gutter(editor));
        sp.getViewport().setOpaque(false);
        sp.setOpaque(false);
        Ui.rtl(sp);
        findBar = new FindBar();
        card.add(findBar, BorderLayout.NORTH);
        JPanel clip = new JPanel(new BorderLayout()) {
            @Override protected void paintChildren(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.clip(new RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), 26, 26));
                super.paintChildren(g2);
                g2.dispose();
            }
        };
        clip.setOpaque(false);
        clip.add(sp, BorderLayout.CENTER);
        card.add(clip, BorderLayout.CENTER);
        JPanel wrap = new JPanel(new BorderLayout());
        wrap.setOpaque(false);
        wrap.setBorder(new EmptyBorder(10, 0, 4, 0));
        wrap.add(card);
        return wrap;
    }

    /** شريط البحث داخل الملف (Ctrl+F). */
    private final class FindBar extends JPanel {
        final Ui.SearchField field = new Ui.SearchField("ابحث في الملف...");
        final JLabel count = Ui.label("", Font.PLAIN, 13, () -> Theme.current.textDim);
        final List<Object> marks = new ArrayList<>();
        final List<Integer> hits = new ArrayList<>();
        int current = -1;

        FindBar() {
            super(new BorderLayout(8, 0));
            setOpaque(false);
            setBorder(new EmptyBorder(8, 10, 8, 10));
            field.setPreferredSize(new Dimension(320, 36));
            JPanel left = new JPanel(new FlowLayout(FlowLayout.LEADING, 4, 0));
            left.setOpaque(false);
            left.add(count);
            Ui.Button prev = new Ui.Button("السابق", null, Ui.Kind.SUBTLE);
            prev.addActionListener(e -> step(-1));
            Ui.Button next = new Ui.Button("التالي", null, Ui.Kind.SUBTLE);
            next.addActionListener(e -> step(1));
            Ui.Button close = new Ui.Button("", Ui.Ico.MINUS, Ui.Kind.GHOST);
            close.setToolTipText("إغلاق (Esc)");
            close.addActionListener(e -> close());
            left.add(next); left.add(prev); left.add(close);
            add(field, BorderLayout.LINE_START);
            add(left, BorderLayout.LINE_END);
            Ui.rtl(this);
            setVisible(false);
            field.getDocument().addDocumentListener(new DocumentListener() {
                public void insertUpdate(DocumentEvent e) { search(); }
                public void removeUpdate(DocumentEvent e) { search(); }
                public void changedUpdate(DocumentEvent e) { }
            });
            field.addKeyListener(new KeyAdapter() {
                @Override public void keyPressed(KeyEvent e) {
                    if (e.getKeyCode() == KeyEvent.VK_ENTER) step(e.isShiftDown() ? -1 : 1);
                    else if (e.getKeyCode() == KeyEvent.VK_ESCAPE) close();
                }
            });
        }

        void open() {
            setVisible(true);
            String sel = editor.getSelectedText();
            if (sel != null && !sel.contains("\n")) field.setText(sel);
            field.requestFocusInWindow();
            field.selectAll();
            search();
            revalidate();
        }

        void close() { clear(); setVisible(false); editor.requestFocusInWindow(); revalidate(); }

        void clear() { for (Object m : marks) editor.getHighlighter().removeHighlight(m); marks.clear(); hits.clear(); current = -1; }

        void search() {
            clear();
            String q = field.getText();
            if (q.isEmpty()) { count.setText(""); return; }
            String text;
            try { text = editor.getDocument().getText(0, editor.getDocument().getLength()); } catch (BadLocationException e) { return; }
            String nt = Text.norm(text), nq = Text.norm(q);
            // نبحث بلا حساسية للهمزات والتشكيل عندما لا يتغير طول النص بالتوحيد
            boolean same = nt.length() == text.length();
            String hay = same ? nt : text, needle = same ? nq : q;
            Highlighter.HighlightPainter p = new DefaultHighlighter.DefaultHighlightPainter(Theme.alpha(Theme.current.warn, 90));
            int i = 0;
            while ((i = hay.indexOf(needle, i)) >= 0 && hits.size() < 2000) {
                hits.add(i);
                try { marks.add(editor.getHighlighter().addHighlight(i, i + q.length(), p)); } catch (BadLocationException ignored) { }
                i += Math.max(1, needle.length());
            }
            count.setText(hits.isEmpty() ? "لا نتائج" : Text.arabicDigits(String.valueOf(hits.size())) + " نتيجة");
            if (!hits.isEmpty()) { current = -1; step(1); }
        }

        void step(int d) {
            if (hits.isEmpty()) return;
            current = (current + d + hits.size()) % hits.size();
            int at = hits.get(current);
            editor.select(at, at + field.getText().length());
            count.setText(Text.arabicDigits((current + 1) + " من " + hits.size()));
        }
    }

    // ======================= المخرجات =======================

    /** لوحة المخرجات: نص ملوّن وجداول ورسوم داخلها. */
    private final class Output extends JTextPane {
        Output() {
            setEditable(false);
            setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
            getDocument().putProperty("i18n", Boolean.TRUE);
            getDocument().putProperty(TextAttribute.RUN_DIRECTION, TextAttribute.RUN_DIRECTION_RTL);
            setFont(Ui.f(Font.PLAIN, 16));
            setBorder(new EmptyBorder(14, 18, 24, 18));
        }
        @Override public Color getBackground() { return Theme.current.surface; }
        @Override public Color getForeground() { return Theme.current.text; }
        @Override public Color getSelectionColor() { return Theme.current.selection; }
        @Override protected void paintComponent(Graphics g0) {
            super.paintComponent(g0);
            if (getDocument().getLength() == 0) {
                Graphics2D g = (Graphics2D) g0.create();
                Ui.aa(g);
                Theme t = Theme.current;
                String a = "اضغط «تشغيل» أو F5 لترى النتائج هنا";
                String b = "الجداول والرسوم البيانية تظهر هنا مباشرة";
                g.setFont(Ui.f(Font.BOLD, 16));
                FontMetrics fm = g.getFontMetrics();
                int cy = Math.max(70, getVisibleRect().height / 2);
                new Ui.Icon(Ui.Ico.PLAY, 30, Theme.alpha(t.accent, 160)).paintIcon(this, g, (getWidth() - 30) / 2, cy - 64);
                g.setColor(t.textDim);
                g.drawString(a, (getWidth() - fm.stringWidth(a)) / 2, cy);
                g.setFont(Ui.f(Font.PLAIN, 14));
                fm = g.getFontMetrics();
                g.setColor(t.textFaint);
                g.drawString(b, (getWidth() - fm.stringWidth(b)) / 2, cy + 26);
                g.dispose();
            }
        }
    }

    private JComponent bottomArea() {
        JPanel wrap = new JPanel(new BorderLayout());
        wrap.setOpaque(false);
        wrap.setBorder(new EmptyBorder(4, 0, 6, 0));
        Ui.Card card = new Ui.Card(new BorderLayout());
        card.radius = 14;
        card.setBorder(new EmptyBorder(1, 1, 1, 1));

        bottomStrip = new TabStrip(new String[]{"المخرجات", "الجداول"}, this::showBottom);
        JPanel stripBar = new JPanel(new BorderLayout());
        stripBar.setOpaque(false);
        stripBar.setBorder(new EmptyBorder(4, 10, 0, 8));
        stripBar.add(bottomStrip, BorderLayout.LINE_START);
        JPanel acts = new JPanel(new FlowLayout(FlowLayout.LEADING, 2, 2));
        acts.setOpaque(false);
        Ui.Button csv = tool("CSV", Ui.Ico.EXPORT, "حفظ الجدول المعروض في تبويب «الجداول» كملف CSV", e -> exportTable(false));
        Ui.Button xlsx = tool("Excel", Ui.Ico.EXPORT, "حفظ الجدول المعروض في تبويب «الجداول» كملف Excel", e -> exportTable(true));
        Ui.Button clear = tool("", Ui.Ico.TRASH, "مسح المخرجات", e -> clearOutput());
        acts.add(csv); acts.add(xlsx); acts.add(clear);
        stripBar.add(acts, BorderLayout.LINE_END);
        Ui.rtl(stripBar);

        JScrollPane outScroll = Ui.scroll(output);
        Ui.rtl(outScroll);
        bottomBody.setOpaque(false);
        bottomBody.add(outScroll, "0");
        JPanel tablesPanel = new JPanel(new BorderLayout());
        tablesPanel.setOpaque(false);
        tablesPanel.add(tables, BorderLayout.CENTER);
        bottomBody.add(tablesPanel, "1");

        JPanel clip = new JPanel(new BorderLayout()) {
            @Override protected void paintChildren(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.clip(new RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), 26, 26));
                super.paintChildren(g2);
                g2.dispose();
            }
        };
        clip.setOpaque(false);
        clip.add(stripBar, BorderLayout.NORTH);
        clip.add(bottomBody, BorderLayout.CENTER);
        card.add(clip);
        wrap.add(card);
        return wrap;
    }

    private void showBottom(int i) {
        bottomCards.show(bottomBody, String.valueOf(i));
        bottomStrip.select(i);
    }

    /** تبويبات مسطحة بخط سفلي. */
    static final class TabStrip extends JPanel {
        final List<Ui.Button> buttons = new ArrayList<>();
        int selected = 0;
        final String[] base;
        TabStrip(String[] titles, java.util.function.IntConsumer onSelect) {
            super(new FlowLayout(FlowLayout.LEADING, 2, 0));
            setOpaque(false);
            base = titles;
            for (int i = 0; i < titles.length; i++) {
                final int k = i;
                Ui.Button b = new Ui.Button(titles[i], null, Ui.Kind.GHOST) {
                    @Override protected void paintComponent(Graphics g0) {
                        boolean sel = k == selected;
                        setFont(Ui.f(sel ? Font.BOLD : Font.PLAIN, 14));
                        super.paintComponent(g0);
                        setForeground(sel ? Theme.current.text : Theme.current.textDim);
                        if (sel) {
                            Graphics2D g = (Graphics2D) g0.create();
                            Ui.aa(g);
                            g.setColor(Theme.current.accent);
                            g.fill(new RoundRectangle2D.Float(10, getHeight() - 3, getWidth() - 20, 3, 3, 3));
                            g.dispose();
                        }
                    }
                };
                b.radius = 7;
                b.setBorder(new EmptyBorder(9, 14, 10, 14));
                b.addActionListener(e -> onSelect.accept(k));
                buttons.add(b);
                add(b);
            }
        }
        void select(int i) { selected = i; repaint(); }
        void badge(int i, int n) { buttons.get(i).setText(n > 0 ? base[i] + " (" + Text.arabicDigits(String.valueOf(n)) + ")" : base[i]); }
    }

    // ======================= الشريط الجانبي =======================

    private JComponent sidebar() {
        Ui.Panel side = new Ui.Panel(new BorderLayout(), () -> Theme.current.sidebar) {
            @Override protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                g.setColor(Theme.current.border);
                g.fillRect(0, 0, 1, getHeight());
            }
        };
        side.setPreferredSize(new Dimension(310, 400));
        side.setMinimumSize(new Dimension(220, 200));
        CardLayout cards = new CardLayout();
        JPanel body = new JPanel(cards);
        body.setOpaque(false);
        body.add(functionsPanel(), "0");
        body.add(snippetsPanel(), "1");
        TabStrip[] strip = new TabStrip[1];
        sideSelect = i -> { cards.show(body, String.valueOf(i)); strip[0].select(i); };
        strip[0] = new TabStrip(new String[]{"الدوال", "قوالب جاهزة"}, sideSelect);
        JPanel top = new JPanel(new BorderLayout());
        top.setOpaque(false);
        top.setBorder(new EmptyBorder(8, 8, 0, 8));
        top.add(strip[0], BorderLayout.LINE_START);
        Ui.rtl(top);
        side.add(top, BorderLayout.NORTH);
        side.add(body, BorderLayout.CENTER);
        return side;
    }

    private JComponent functionsPanel() {
        JPanel p = new JPanel(new BorderLayout(0, 10));
        p.setOpaque(false);
        p.setBorder(new EmptyBorder(10, 12, 12, 12));
        Ui.SearchField search = new Ui.SearchField("ابحث عن دالة...");
        DefaultListModel<String> model = new DefaultListModel<>();
        JList<String> list = new JList<String>(model) {
            @Override public Color getBackground() { return Theme.current.sidebar; }
        };
        list.setFixedCellHeight(-1);
        Ui.rtl(list);
        final Map<String, String> docs = Builtins.docs();
        final Map<String, List<String>> cats = Builtins.categories();
        list.setCellRenderer(new ListCellRenderer<String>() {
            final JPanel cell = new JPanel(new BorderLayout(0, 1));
            final JLabel name = new JLabel(), doc = new JLabel(), head = new JLabel();
            { cell.add(name, BorderLayout.NORTH); cell.add(doc, BorderLayout.CENTER); Ui.rtl(cell); name.setHorizontalAlignment(SwingConstants.RIGHT); doc.setHorizontalAlignment(SwingConstants.RIGHT); head.setHorizontalAlignment(SwingConstants.RIGHT); }
            public Component getListCellRendererComponent(JList<? extends String> l, String v, int i, boolean sel, boolean f) {
                Theme t = Theme.current;
                if (v.startsWith("§")) {
                    head.setText(v.substring(1));
                    head.setFont(Ui.f(Font.BOLD, 12));
                    head.setForeground(t.textFaint);
                    head.setBorder(new EmptyBorder(i == 0 ? 2 : 14, 8, 4, 8));
                    head.setOpaque(false);
                    return head;
                }
                cell.setOpaque(true);
                cell.setBackground(sel ? t.hover : t.sidebar);
                cell.setBorder(new EmptyBorder(6, 10, 6, 10));
                name.setText(v);
                name.setFont(Ui.f(Font.BOLD, 14));
                name.setForeground(sel ? t.accent : t.fn);
                String d = docs.getOrDefault(v, "");
                int cut = d.indexOf(':');
                String shortDoc = cut > 0 ? d.substring(0, cut) : d;
                if (shortDoc.length() > 42) shortDoc = shortDoc.substring(0, 40) + "…";
                doc.setText(shortDoc);
                doc.setFont(Ui.f(Font.PLAIN, 12));
                doc.setForeground(t.textDim);
                return cell;
            }
        });
        Runnable fill = () -> {
            model.clear();
            String q = Text.norm(search.getText().trim());
            for (Map.Entry<String, List<String>> c : cats.entrySet()) {
                List<String> hits = new ArrayList<>();
                for (String n : c.getValue())
                    if (q.isEmpty() || Text.norm(n).contains(q) || Text.norm(docs.getOrDefault(n, "")).contains(q)) hits.add(n);
                if (hits.isEmpty()) continue;
                model.addElement("§" + c.getKey());
                for (String h : hits) model.addElement(h);
            }
        };
        fill.run();
        search.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { fill.run(); }
            public void removeUpdate(DocumentEvent e) { fill.run(); }
            public void changedUpdate(DocumentEvent e) { fill.run(); }
        });

        Ui.Card info = new Ui.Card(new BorderLayout(0, 8));
        info.radius = 12;
        info.setBorder(new EmptyBorder(12, 14, 12, 14));
        JLabel title = Ui.label("اختر دالة لترى شرحها", Font.BOLD, 15, () -> Theme.current.text);
        JTextArea body = new JTextArea(3, 20) {
            @Override public Color getForeground() { return Theme.current.textDim; }
        };
        body.setLineWrap(true); body.setWrapStyleWord(true); body.setEditable(false); body.setOpaque(false);
        body.setFont(Ui.f(Font.PLAIN, 13));
        body.setText("انقر مرتين على أي دالة لإدراجها في المحرر.");
        Ui.Button insert = new Ui.Button("إدراج في المحرر", null, Ui.Kind.SUBTLE);
        insert.setEnabled(false);
        JPanel ib = new JPanel(new FlowLayout(FlowLayout.LEADING, 0, 0));
        ib.setOpaque(false);
        ib.add(insert);
        info.add(title, BorderLayout.NORTH);
        info.add(body, BorderLayout.CENTER);
        info.add(ib, BorderLayout.SOUTH);
        Ui.rtl(info);

        Runnable doInsert = () -> {
            String k = list.getSelectedValue();
            if (k == null || k.startsWith("§")) return;
            boolean fn = Builtins.get(k) instanceof alef.Callable;
            editor.replaceSelection(fn ? k + "()" : k);
            if (fn) editor.setCaretPosition(editor.getCaretPosition() - 1);
            editor.requestFocusInWindow();
        };
        insert.addActionListener(e -> doInsert.run());
        list.addListSelectionListener(e -> {
            String k = list.getSelectedValue();
            if (k == null) return;
            if (k.startsWith("§")) { list.clearSelection(); return; }
            title.setText(k);
            body.setText(docs.get(k));
            insert.setEnabled(true);
        });
        list.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) { if (e.getClickCount() == 2) doInsert.run(); }
        });
        JScrollPane sp = Ui.scroll(list);
        sp.setOpaque(false);
        sp.getViewport().setOpaque(false);
        Ui.rtl(sp);
        p.add(search, BorderLayout.NORTH);
        p.add(sp, BorderLayout.CENTER);
        p.add(info, BorderLayout.SOUTH);
        return p;
    }

    static final String[][] SNIPPETS = {
            {"قراءة ملف CSV", "يقرأ جدولاً من ملف ويعرضه", "البيانات = اقرأ_csv(\"ملف.csv\")\nاعرض(البيانات)\n"},
            {"قراءة ملف Excel", "يقرأ أول ورقة (أو ورقة باسمها)", "البيانات = اقرأ_excel(\"ملف.xlsx\")\nاعرض(البيانات)\n"},
            {"استعلام وتصفية", "اختر الأعمدة والصفوف المطلوبة", "اختر *\nمن البيانات\nحيث العمود > ١٠\nرتب حسب العمود تنازليا\nحد ١٠\n"},
            {"تجميع وإحصاء", "عدد ومجموع ومتوسط لكل مجموعة", "اختر الفئة، عدد() باسم العدد، مجموع(القيمة) باسم المجموع، متوسط(القيمة) باسم المتوسط\nمن البيانات\nجمع حسب الفئة\nرتب حسب المجموع تنازليا\n"},
            {"ربط جدولين", "مثل JOIN في SQL", "اختر أ.الاسم، ب.المدينة\nمن الجدول1 باسم أ\nاربط الجدول2 باسم ب على أ.الرقم == ب.الرقم\n"},
            {"رسم بالأعمدة", "قيمة لكل تسمية", "ارسم(النتيجة، \"التسمية\"، \"القيمة\")\n"},
            {"رسم دائري", "نسبة كل جزء من الكل", "ارسم(النتيجة، \"التسمية\"، \"القيمة\"، \"دائري\")\n"},
            {"رسم خطي", "التغير عبر الزمن", "ارسم(النتيجة، \"الشهر\"، \"القيمة\"، \"خطي\")\n"},
            {"تقرير وتصدير", "HTML للطباعة وملف Excel", "صدر_html(النتيجة، \"تقرير.html\"، \"عنوان التقرير\")\nاحفظ_excel(النتيجة، \"النتيجة.xlsx\")\n"},
            {"جدول جديد وتعديله", "إنشاء وإضافة وتحديث وحذف", "أنشئ جدول المنتجات (الاسم، السعر)\nأضف إلى المنتجات [\"قهوة\"، ٨٥]\nحدث المنتجات اجعل السعر = السعر * ١٫١ حيث الاسم == \"قهوة\"\nاحذف من المنتجات حيث السعر < ١٠\n"},
            {"حلقة على الصفوف", "لكل صف في الجدول", "لكل صف في البيانات {\n    اطبع(صف.الاسم)\n}\n"},
            {"شرط", "اذا … وإلا", "اذا س > ١٠ {\n    اطبع(\"كبير\")\n} وإلا {\n    اطبع(\"صغير\")\n}\n"},
            {"دالة", "دالة بمعاملات وقيمة مرجعة", "دالة الضريبة(المبلغ، النسبة = ٠٫١٤) {\n    ارجع المبلغ * النسبة\n}\n"},
            {"معالجة الأخطاء", "حاول … امسك", "حاول {\n    البيانات = اقرأ_csv(\"ملف.csv\")\n} امسك خطأ {\n    اطبع(\"تعذّرت القراءة:\", خطأ)\n}\n"},
    };

    private JComponent snippetsPanel() {
        JPanel list = new JPanel();
        list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));
        list.setOpaque(false);
        list.setBorder(new EmptyBorder(10, 12, 12, 12));
        for (String[] s : SNIPPETS) {
            Ui.Card c = new Ui.Card(new BorderLayout(0, 3)) {
                boolean over;
                {
                    addMouseListener(new MouseAdapter() {
                        @Override public void mouseEntered(MouseEvent e) { over = true; repaint(); }
                        @Override public void mouseExited(MouseEvent e) { over = false; repaint(); }
                        @Override public void mouseClicked(MouseEvent e) { insertSnippet(s[2]); }
                    });
                    fill = () -> over ? Theme.current.hover : Theme.current.surface;
                }
            };
            c.radius = 10;
            c.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            c.setBorder(new EmptyBorder(10, 12, 10, 12));
            c.setToolTipText("انقر للإدراج في المحرر");
            JLabel t = Ui.label(s[0], Font.BOLD, 14, () -> Theme.current.text);
            JLabel d = Ui.label(s[1], Font.PLAIN, 12, () -> Theme.current.textDim);
            t.setHorizontalAlignment(SwingConstants.RIGHT);
            d.setHorizontalAlignment(SwingConstants.RIGHT);
            c.add(t, BorderLayout.NORTH);
            c.add(d, BorderLayout.CENTER);
            c.setAlignmentX(Component.CENTER_ALIGNMENT);
            c.setMaximumSize(new Dimension(Integer.MAX_VALUE, 64));
            Ui.rtl(c);
            list.add(c);
            list.add(Box.createVerticalStrut(8));
        }
        JPanel holder = new Ui.WidthPanel(new BorderLayout());
        holder.add(list, BorderLayout.NORTH);
        JScrollPane sp = Ui.scroll(holder);
        sp.setOpaque(false);
        sp.getViewport().setOpaque(false);
        Ui.rtl(sp);
        return sp;
    }

    private void insertSnippet(String code) {
        try {
            int p = editor.getCaretPosition();
            Element line = editor.getDocument().getDefaultRootElement().getElement(editor.lineOf(p));
            String cur = editor.getDocument().getText(line.getStartOffset(), line.getEndOffset() - line.getStartOffset()).trim();
            if (!cur.isEmpty()) {
                editor.setCaretPosition(Math.min(editor.getDocument().getLength(), line.getEndOffset() - 1));
                code = "\n" + code;
            }
            editor.replaceSelection(code);
        } catch (BadLocationException ignored) { }
        editor.requestFocusInWindow();
    }

    // ======================= شريط الحالة =======================

    private JComponent statusBar() {
        Ui.Panel sb = new Ui.Panel(new BorderLayout(), () -> Theme.current.header) {
            @Override protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                g.setColor(Theme.current.border);
                g.fillRect(0, 0, getWidth(), 1);
            }
        };
        sb.setBorder(new EmptyBorder(6, 16, 6, 16));
        JPanel left = new JPanel(new FlowLayout(FlowLayout.LEADING, 8, 0));
        left.setOpaque(false);
        left.add(statusDot);
        left.add(status);
        JPanel right = new JPanel(new FlowLayout(FlowLayout.LEADING, 18, 0));
        right.setOpaque(false);
        right.add(position);
        right.add(Ui.label("من اليمين لليسار", Font.PLAIN, 13, () -> Theme.current.textFaint));
        right.add(Ui.label("UTF-8", Font.PLAIN, 13, () -> Theme.current.textFaint));
        right.add(Ui.label("ألف " + Interp.VERSION, Font.PLAIN, 13, () -> Theme.current.textFaint));
        sb.add(left, BorderLayout.LINE_START);
        sb.add(right, BorderLayout.LINE_END);
        Ui.rtl(sb);
        return sb;
    }

    /** نقطة الحالة: جاهز، يعمل، خطأ. */
    private static final class Dot extends JComponent {
        int state = 0; // ٠ جاهز ١ يعمل ٢ نجح ٣ خطأ
        Dot() { setPreferredSize(new Dimension(10, 18)); }
        @Override protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            Ui.aa(g);
            Theme t = Theme.current;
            g.setColor(state == 1 ? t.accent : state == 2 ? t.ok : state == 3 ? t.err : t.textFaint);
            g.fillOval(1, getHeight() / 2 - 4, 8, 8);
            g.dispose();
        }
    }

    private void setStatus(String s, int state) { status.setText(s); statusDot.state = state; statusDot.repaint(); }

    private void updatePosition() {
        int c = editor.getCaretPosition();
        Element root = editor.getDocument().getDefaultRootElement();
        int line = root.getElementIndex(c);
        int col = c - root.getElement(line).getStartOffset();
        position.setText(Text.arabicDigits("السطر " + (line + 1) + "، العمود " + (col + 1)));
    }

    // ======================= المفاتيح =======================

    private void bindKeys() {
        JRootPane rp = getRootPane();
        InputMap im = rp.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW);
        ActionMap am = rp.getActionMap();
        int ctrl = Toolkit.getDefaultToolkit().getMenuShortcutKeyMask();
        bind(im, am, KeyStroke.getKeyStroke(KeyEvent.VK_F5, 0), "run", this::runProgram);
        bind(im, am, KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, ctrl), "run2", this::runProgram);
        bind(im, am, KeyStroke.getKeyStroke(KeyEvent.VK_F5, InputEvent.SHIFT_DOWN_MASK), "stop", this::stopProgram);
        bind(im, am, KeyStroke.getKeyStroke(KeyEvent.VK_S, ctrl), "save", () -> save(false));
        bind(im, am, KeyStroke.getKeyStroke(KeyEvent.VK_S, ctrl | InputEvent.SHIFT_DOWN_MASK), "saveas", () -> save(true));
        bind(im, am, KeyStroke.getKeyStroke(KeyEvent.VK_O, ctrl), "open", this::openFile);
        bind(im, am, KeyStroke.getKeyStroke(KeyEvent.VK_N, ctrl), "new", () -> newFile(false));
        bind(im, am, KeyStroke.getKeyStroke(KeyEvent.VK_F, ctrl), "find", () -> findBar.open());
        bind(im, am, KeyStroke.getKeyStroke(KeyEvent.VK_Z, ctrl), "undo", () -> { if (editor.undo.canUndo()) editor.undo.undo(); });
        bind(im, am, KeyStroke.getKeyStroke(KeyEvent.VK_Y, ctrl), "redo", () -> { if (editor.undo.canRedo()) editor.undo.redo(); });
        bind(im, am, KeyStroke.getKeyStroke(KeyEvent.VK_EQUALS, ctrl), "zoomin", () -> zoom(2));
        bind(im, am, KeyStroke.getKeyStroke(KeyEvent.VK_PLUS, ctrl), "zoomin2", () -> zoom(2));
        bind(im, am, KeyStroke.getKeyStroke(KeyEvent.VK_MINUS, ctrl), "zoomout", () -> zoom(-2));
    }

    private void bind(InputMap im, ActionMap am, KeyStroke ks, String name, Runnable r) {
        im.put(ks, name);
        am.put(name, new AbstractAction() { public void actionPerformed(ActionEvent e) { r.run(); } });
    }

    private void zoom(int d) {
        editor.setFontSize(editor.fontSize + d);
        output.setFont(Ui.f(Font.PLAIN, Math.max(12, editor.fontSize - 4)));
        prefs.putFloat("font", editor.fontSize);
    }

    private void toggleTheme() {
        Theme.current = Theme.current.dark ? Theme.LIGHT : Theme.DARK;
        prefs.put("theme", Theme.current.dark ? "dark" : "light");
        Ui.applyDefaults();
        themeButton.setIcon(new Ui.Icon(Theme.current.dark ? Ui.Ico.SUN : Ui.Ico.MOON, 17));
        editor.applyTheme();
        restyleOutput();
        getRootPane().repaint();
        setStatus("السمة: " + Theme.current.name, statusDot.state);
    }

    /** يعيد تلوين النص الملوّن في المخرجات بعد تغيير السمة. */
    private void restyleOutput() {
        StyledDocument d = output.getStyledDocument();
        for (int i = 0; i < d.getLength(); ) {
            Element el = d.getCharacterElement(i);
            Object kind = el.getAttributes().getAttribute("alef.kind");
            if (kind != null) {
                SimpleAttributeSet a = new SimpleAttributeSet();
                StyleConstants.setForeground(a, colorFor((String) kind));
                d.setCharacterAttributes(el.getStartOffset(), el.getEndOffset() - el.getStartOffset(), a, false);
            }
            i = el.getEndOffset();
        }
        output.repaint();
    }

    private static Color colorFor(String kind) {
        Theme t = Theme.current;
        switch (kind) {
            case "err": return t.err;
            case "in": return t.fn;
            case "dim": return t.textFaint;
            case "ok": return t.ok;
            default: return t.text;
        }
    }

    // ======================= الملفات =======================

    static final String WELCOME =
            "# مرحباً بك في استوديو ألف!\n" +
            "# اكتب برنامجك من اليمين لليسار، ثم اضغط «تشغيل» أو F5\n\n" +
            "الاسم = \"العالم\"\n" +
            "اطبع(\"مرحباً يا {الاسم}!\")\n\n" +
            "الطلاب = جدول([\n" +
            "    {\"الاسم\": \"علي\"، \"المدينة\": \"القاهرة\"، \"الدرجة\": ٩٠}،\n" +
            "    {\"الاسم\": \"سارة\"، \"المدينة\": \"جدة\"، \"الدرجة\": ٩٥}،\n" +
            "    {\"الاسم\": \"عمر\"، \"المدينة\": \"القاهرة\"، \"الدرجة\": ٧٠}،\n" +
            "    {\"الاسم\": \"ليلى\"، \"المدينة\": \"دبي\"، \"الدرجة\": ٨٥}\n" +
            "])\n\n" +
            "اختر الاسم، الدرجة\n" +
            "من الطلاب\n" +
            "حيث الدرجة > ٦٠\n" +
            "رتب حسب الدرجة تنازليا\n\n" +
            "ارسم(الطلاب، \"الاسم\"، \"الدرجة\")\n\n" +
            "المدن = اختر المدينة، عدد() باسم الطلاب من الطلاب جمع حسب المدينة\n" +
            "ارسم(المدن، \"المدينة\"، \"الطلاب\"، \"دائري\")\n";

    private void newFile(boolean welcome) {
        if (!welcome && !confirmDiscard()) return;
        file = null;
        editor.setCode(welcome ? WELCOME : "");
        dirty = false;
        updateTitle();
    }

    private void load(File f) {
        try {
            editor.setCode(Interp.readSource(f).replace("\r\n", "\n"));
            file = f;
            dirty = false;
            updateTitle();
            setStatus("فُتح " + f.getName(), 0);
        } catch (IOException e) {
            JOptionPane.showMessageDialog(this, "تعذّر فتح الملف: " + e.getMessage(), "خطأ", JOptionPane.ERROR_MESSAGE);
        }
    }

    private File baseDir() {
        if (file != null) return file.getAbsoluteFile().getParentFile();
        File ex = examplesDir();
        return ex != null ? ex : new File(System.getProperty("user.home"));
    }

    private JFileChooser chooser(File dir) {
        JFileChooser fc = new JFileChooser(dir);
        fc.applyComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        return fc;
    }

    private void openFile() {
        if (!confirmDiscard()) return;
        JFileChooser fc = chooser(baseDir());
        fc.setFileFilter(new FileNameExtensionFilter("برامج ألف (*.alef)", "alef", "alam"));
        if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) load(fc.getSelectedFile());
    }

    private boolean save(boolean as) {
        File target = file;
        if (as || target == null) {
            JFileChooser fc = chooser(baseDir());
            fc.setFileFilter(new FileNameExtensionFilter("برامج ألف (*.alef)", "alef", "alam"));
            if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return false;
            target = fc.getSelectedFile();
            if (!target.getName().contains(".")) target = new File(target.getPath() + ".alef");
        }
        try {
            Files.write(target.toPath(), editor.getText().getBytes(StandardCharsets.UTF_8));
            file = target;
            dirty = false;
            updateTitle();
            setStatus("حُفظ " + target.getName(), 2);
            return true;
        } catch (IOException e) {
            JOptionPane.showMessageDialog(this, "تعذّر الحفظ: " + e.getMessage(), "خطأ", JOptionPane.ERROR_MESSAGE);
            return false;
        }
    }

    private boolean confirmDiscard() {
        if (!dirty) return true;
        int r = JOptionPane.showConfirmDialog(this, "هل تريد حفظ التغييرات؟", "استوديو ألف", JOptionPane.YES_NO_CANCEL_OPTION);
        if (r == JOptionPane.CANCEL_OPTION || r == JOptionPane.CLOSED_OPTION) return false;
        if (r == JOptionPane.YES_OPTION) return save(false);
        return true;
    }

    private void updateTitle() {
        String n = file == null ? "بدون عنوان" : file.getName();
        fileLabel.setText((dirty ? "● " : "") + n);
        setTitle((dirty ? "● " : "") + n + " — استوديو ألف");
    }

    /** يفتح ملف بيانات ويكتب كود قراءته. */
    private void openData() {
        JFileChooser fc = chooser(baseDir());
        fc.setFileFilter(new FileNameExtensionFilter("ملفات البيانات (CSV, Excel, JSON)", "csv", "xlsx", "json", "tsv", "txt"));
        if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) insertDataCode(fc.getSelectedFile());
    }

    private void insertDataCode(File f) {
        String path = f.getAbsolutePath();
        File base = baseDir();
        try {
            String b = base.getCanonicalPath() + File.separator;
            String p = f.getCanonicalPath();
            if (p.startsWith(b)) path = p.substring(b.length());
        } catch (IOException ignored) { }
        path = path.replace('\\', '/');
        String lower = f.getName().toLowerCase();
        String fn = lower.endsWith(".xlsx") ? "اقرأ_excel" : lower.endsWith(".json") ? "اقرأ_json" : "اقرأ_csv";
        String var = f.getName().replaceAll("\\.[^.]+$", "").replaceAll("[^\\p{L}\\p{N}_]", "_");
        if (var.isEmpty() || !Character.isLetter(var.charAt(0)) || !var.matches(".*[\\u0600-\\u06FF].*")) var = "البيانات";
        insertSnippet(var + " = " + fn + "(\"" + path + "\")\nاعرض(" + var + ")\n");
        setStatus("أُضيف كود قراءة " + f.getName() + ". اضغط F5 للتشغيل", 0);
    }

    /** سحب ملف وإفلاته: برنامج ألف يُفتح، وملف بيانات يُكتب كود قراءته. */
    private final class DropHandler extends TransferHandler {
        final TransferHandler base;
        DropHandler(TransferHandler base) { this.base = base; }
        @Override public boolean canImport(TransferSupport s) {
            return s.isDataFlavorSupported(DataFlavor.javaFileListFlavor) || base.canImport(s);
        }
        @Override @SuppressWarnings("unchecked") public boolean importData(TransferSupport s) {
            if (s.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
                try {
                    List<File> files = (List<File>) s.getTransferable().getTransferData(DataFlavor.javaFileListFlavor);
                    for (File f : files) {
                        String n = f.getName().toLowerCase();
                        if (n.endsWith(".alef") || n.endsWith(".alam")) { if (confirmDiscard()) load(f); return true; }
                        insertDataCode(f);
                    }
                    return true;
                } catch (Exception e) { return false; }
            }
            return base.importData(s);
        }
        @Override public int getSourceActions(JComponent c) { return base.getSourceActions(c); }
        @Override public void exportToClipboard(JComponent c, Clipboard clip, int action) { base.exportToClipboard(c, clip, action); }
    }

    // ======================= تشغيل البرنامج =======================

    private void clearOutput() {
        output.setText("");
        tables.removeAll();
        bottomStrip.badge(1, 0);
    }

    private void runProgram() {
        if (running != null) return;
        clearOutput();
        editor.errorLine = -1;
        editor.repaint();
        showBottom(0);
        final String src = editor.getText();
        final Interp in;
        try {
            in = new Interp(new PrintStream(new PaneStream(), true, "UTF-8"));
        } catch (java.io.UnsupportedEncodingException e) { return; }
        in.rtl = true;
        in.baseDir = baseDir();
        in.input = prompt -> {
            final String[] r = {null};
            try {
                SwingUtilities.invokeAndWait(() -> {
                    Object v = JOptionPane.showInputDialog(Studio.this, prompt == null || prompt.isEmpty() ? "أدخل قيمة:" : prompt, "إدخال", JOptionPane.QUESTION_MESSAGE);
                    r[0] = v == null ? null : v.toString();
                });
            } catch (Exception ignored) { }
            if (r[0] != null) append((prompt == null ? "" : prompt) + r[0] + "\n", "in");
            return r[0];
        };
        in.display = new Interp.Display() {
            public void table(Table t) { SwingUtilities.invokeLater(() -> { insertInline(Views.inlineTable(t)); addTable(t); }); }
            public void chart(String kind, List<String> labels, List<Double> values) {
                SwingUtilities.invokeLater(() -> insertInline(new Views.Chart(kind, labels, values)));
            }
        };
        running = in;
        runButton.setEnabled(false);
        stopButton.setEnabled(true);
        setStatus("يعمل...", 1);
        final long start = System.currentTimeMillis();
        Thread th = new Thread(null, () -> {
            String msg = null; int line = -1;
            boolean stopped = false;
            try {
                in.run(src, file != null ? file.getPath() : "<المحرر>");
            } catch (AlefError e) {
                msg = e.format(src); line = e.line;
            } catch (Interp.StopSignal e) {
                msg = "أُوقف التنفيذ"; stopped = true;
            } catch (Interp.ExitSignal e) {
                msg = null;
            } catch (StackOverflowError e) {
                msg = "خطأ: تجاوز عمق الاستدعاء الحد الأقصى";
            } catch (Throwable e) {
                msg = "خطأ داخلي: " + e;
            }
            in.out.flush();
            final String m = msg; final int ln = line; final boolean st = stopped;
            final long ms = System.currentTimeMillis() - start;
            SwingUtilities.invokeLater(() -> {
                if (m != null) append(m + "\n", "err");
                if (ln > 0) markError(ln);
                running = null;
                runButton.setEnabled(true);
                stopButton.setEnabled(false);
                String time = Text.arabicDigits(String.valueOf(ms));
                if (m == null) {
                    append("انتهى التنفيذ في " + time + " مللي ثانية\n", "dim");
                    setStatus("نجح التشغيل · " + time + " مللي ثانية", 2);
                } else setStatus(st ? "أُوقف التنفيذ" : "توقف التنفيذ بسبب خطأ" + (ln > 0 ? " في السطر " + Text.arabicDigits(String.valueOf(ln)) : ""), 3);
            });
        }, "alef-run", 1L << 29);
        th.setDaemon(true);
        th.start();
    }

    private void stopProgram() {
        Interp in = running;
        if (in != null) in.stopRequested = true;
    }

    private void markError(int line) {
        Element root = editor.getDocument().getDefaultRootElement();
        if (line <= 0 || line > root.getElementCount()) return;
        editor.errorLine = line;
        editor.setCaretPosition(root.getElement(line - 1).getStartOffset());
        editor.repaint();
    }

    private void append(String s, String kind) {
        StyledDocument d = output.getStyledDocument();
        SimpleAttributeSet a = new SimpleAttributeSet();
        if (kind != null) {
            a.addAttribute("alef.kind", kind);
            StyleConstants.setForeground(a, colorFor(kind));
            if (kind.equals("dim")) StyleConstants.setFontSize(a, 13);
        }
        StyleConstants.setAlignment(a, StyleConstants.ALIGN_RIGHT);
        try {
            int start = d.getLength();
            d.insertString(start, s, a);
            d.setParagraphAttributes(start, s.length(), a, false);
        } catch (BadLocationException ignored) { }
        output.setCaretPosition(d.getLength());
    }

    /** يحوّل مخرجات البرنامج إلى لوحة المخرجات. */
    private final class PaneStream extends OutputStream {
        private final ByteArrayOutputStream buf = new ByteArrayOutputStream();
        @Override public synchronized void write(int b) { buf.write(b); }
        @Override public synchronized void write(byte[] b, int off, int len) { buf.write(b, off, len); }
        @Override public synchronized void flush() {
            if (buf.size() == 0) return;
            final String s = new String(buf.toByteArray(), StandardCharsets.UTF_8);
            buf.reset();
            SwingUtilities.invokeLater(() -> append(s, "text"));
        }
    }

    // ======================= الجداول =======================

    private void addTable(Table t) {
        JTable jt = Views.table(t);
        JScrollPane sp = Ui.scroll(jt);
        Ui.rtl(sp);
        sp.putClientProperty("alef.table", t);
        tables.addTab("جدول " + Text.arabicDigits(String.valueOf(tables.getTabCount() + 1)), sp);
        bottomStrip.badge(1, tables.getTabCount());
    }

    private void insertInline(JComponent c) {
        StyledDocument d = output.getStyledDocument();
        SimpleAttributeSet a = new SimpleAttributeSet();
        StyleConstants.setComponent(a, c);
        SimpleAttributeSet para = new SimpleAttributeSet();
        StyleConstants.setAlignment(para, StyleConstants.ALIGN_RIGHT);
        StyleConstants.setSpaceAbove(para, 6);
        StyleConstants.setSpaceBelow(para, 10);
        try {
            int start = d.getLength();
            d.insertString(start, " ", a);
            d.insertString(d.getLength(), "\n", null);
            d.setParagraphAttributes(start, 2, para, false);
        } catch (BadLocationException ignored) { }
        output.setCaretPosition(d.getLength());
    }

    private void exportTable(boolean excel) {
        Component c = tables.getSelectedComponent();
        if (!(c instanceof JScrollPane)) { setStatus("لا يوجد جدول لحفظه. شغّل برنامجاً يعرض جدولاً أولاً", 0); return; }
        Table t = (Table) ((JScrollPane) c).getClientProperty("alef.table");
        JFileChooser fc = chooser(baseDir());
        fc.setFileFilter(excel ? new FileNameExtensionFilter("Excel", "xlsx") : new FileNameExtensionFilter("CSV", "csv"));
        if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
        File f = fc.getSelectedFile();
        String ext = excel ? ".xlsx" : ".csv";
        if (!f.getName().toLowerCase().endsWith(ext)) f = new File(f.getPath() + ext);
        try {
            if (excel) {
                Map<String, Table> one = new java.util.LinkedHashMap<>();
                one.put("ورقة1", t);
                alef.Xlsx.write(one, f);
            } else Files.write(f.toPath(), ("\uFEFF" + alef.Data.toCsv(t)).getBytes(StandardCharsets.UTF_8));
            setStatus("حُفظ الجدول في " + f.getName(), 2);
        } catch (IOException e) {
            JOptionPane.showMessageDialog(this, "تعذّر الحفظ: " + e.getMessage(), "خطأ", JOptionPane.ERROR_MESSAGE);
        }
    }
}
