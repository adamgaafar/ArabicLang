package alang.studio;

import alang.AlangError;
import alang.Builtins;
import alang.Interp;
import alang.Lexer;
import alang.Ops;
import alang.Table;
import alang.Text;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.border.MatteBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.event.UndoableEditEvent;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.text.*;
import javax.swing.undo.UndoManager;
import java.awt.*;
import java.awt.event.*;
import java.awt.font.TextAttribute;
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

/** استوديو ألف (AStudio): محرر برمجة عربي من اليمين لليسار. */
public final class Studio extends JFrame {

    // ---------------- الألوان ----------------
    static final Color BG = new Color(0xFBFAF7);
    static final Color PANEL = new Color(0xF1EFE9);
    static final Color ACCENT = new Color(0x1E6FD9);
    static final Color C_KW = new Color(0x0F766E);
    static final Color C_QUERY = new Color(0x7C3AED);
    static final Color C_FN = new Color(0x1D4ED8);
    static final Color C_STR = new Color(0xA16207);
    static final Color C_NUM = new Color(0xC2410C);
    static final Color C_COMMENT = new Color(0x8A8F98);
    static final Color C_TEXT = new Color(0x1F2933);
    static final Color C_ERR = new Color(0xB91C1C);

    static final Set<String> QUERY_WORDS = new HashSet<>();
    static {
        for (String w : new String[]{"اختر", "من", "حيث", "رتب", "حسب", "تصاعديا", "تنازليا", "تصاعدي", "تنازلي", "حد", "تخطى",
                "جمع", "صنف", "بشرط", "باسم", "اربط", "يسار", "على", "مميز", "أضف", "إلى", "حدث", "اجعل", "احذف", "أنشئ", "جدول",
                "في", "بين", "يشبه", "كرر", "مرات", "مرة"}) QUERY_WORDS.add(Text.norm(w));
    }

    private final JTextPane editor = new JTextPane();
    private final JTextPane output = new JTextPane();
    private final JTabbedPane bottomTabs = new JTabbedPane();
    private final JTabbedPane tables = new JTabbedPane();
    private final JLabel status = new JLabel("جاهز");
    private final JLabel position = new JLabel("");
    private final UndoManager undo = new UndoManager();
    private JSplitPane vsplit;
    private final Timer highlightTimer;
    private JButton runButton, stopButton;
    private File file;
    private boolean dirty = false;
    private boolean highlighting = false;
    private volatile Interp running;
    private float fontSize = 20f;
    private final String editorFont, monoFont;
    private Object errorHighlight;

    public static void open(File f) {
        if (System.getProperty("alang.snapshot") != null) System.setProperty("awt.useSystemAAFontSettings", "on");
        try { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()); } catch (Exception ignored) { }
        SwingUtilities.invokeLater(() -> {
            Studio s = new Studio();
            if (f != null && f.exists()) s.load(f); else s.newFile(true);
            s.setVisible(true);
            s.vsplit.setDividerLocation((int) (s.vsplit.getHeight() * 0.56));
            String snap = System.getProperty("alang.snapshot");
            if (snap != null) s.snapshot(new File(snap), Boolean.getBoolean("alang.snapshot.run"), Integer.getInteger("alang.snapshot.tab", 0));
        });
    }

    /** يحفظ صورة للنافذة (للتوثيق والفيديو). */
    private void snapshot(File out, boolean run, int tab) {
        if (run) runProgram();
        Timer t = new Timer(run ? 2500 : 900, e -> {
            try {
                if (tab > 0 && bottomTabs.getTabCount() > tab) bottomTabs.setSelectedIndex(tab);
                getRootPane().revalidate();
                Timer t2 = new Timer(500, e2 -> {
                    try {
                        JRootPane rp = getRootPane();
                        java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(rp.getWidth(), rp.getHeight(), java.awt.image.BufferedImage.TYPE_INT_RGB);
                        Graphics2D g = img.createGraphics();
                        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB);
                        rp.paint(g);
                        g.dispose();
                        javax.imageio.ImageIO.write(img, "png", out);
                    } catch (Exception ex) { ex.printStackTrace(); }
                    System.exit(0);
                });
                t2.setRepeats(false);
                t2.start();
            } catch (Exception ex) { ex.printStackTrace(); System.exit(1); }
        });
        t.setRepeats(false);
        t.start();
    }

    public static void main(String[] args) { open(args.length > 0 ? new File(args[0]) : null); }

    private static String pickFont(String... names) {
        Set<String> have = new HashSet<>(Arrays.asList(GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames()));
        for (String n : names) if (have.contains(n)) return n;
        return Font.DIALOG;
    }

    private Studio() {
        super("AStudio — استوديو ألف");
        editorFont = System.getProperty("alang.font") != null ? System.getProperty("alang.font") : pickFont("Segoe UI", "Tahoma", "Noto Naskh Arabic", "Arial", "DejaVu Sans");
        monoFont = pickFont("Courier New", "DejaVu Sans Mono", "Monospaced");
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        setSize(1280, 860);
        setLocationRelativeTo(null);
        URL icon = Studio.class.getResource("icon.png");
        if (icon != null) setIconImage(new ImageIcon(icon).getImage());

        highlightTimer = new Timer(120, e -> highlight());
        highlightTimer.setRepeats(false);

        setupEditor();
        setupOutput();

        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(BG);
        root.add(toolbar(), BorderLayout.NORTH);

        JScrollPane edScroll = new JScrollPane(editor);
        edScroll.setBorder(BorderFactory.createEmptyBorder());
        edScroll.setRowHeaderView(new LineNumbers(editor));
        edScroll.applyComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        edScroll.getVerticalScrollBar().setUnitIncrement(16);

        bottomTabs.addTab("المخرجات", new JScrollPane(output));
        JPanel tablesPanel = new JPanel(new BorderLayout());
        JButton exportBtn = new JButton("حفظ الجدول المعروض كـ CSV");
        exportBtn.addActionListener(e -> exportTable());
        JPanel tb = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        tb.add(exportBtn);
        tablesPanel.add(tb, BorderLayout.NORTH);
        tablesPanel.add(tables, BorderLayout.CENTER);
        bottomTabs.addTab("الجداول", tablesPanel);
        bottomTabs.applyComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        bottomTabs.setFont(new Font(editorFont, Font.PLAIN, 14));
        tables.setFont(new Font(editorFont, Font.PLAIN, 13));

        vsplit = new JSplitPane(JSplitPane.VERTICAL_SPLIT, edScroll, bottomTabs);
        vsplit.setResizeWeight(0.62);
        vsplit.setBorder(BorderFactory.createEmptyBorder());

        JSplitPane hsplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, reference(), vsplit);
        hsplit.setResizeWeight(0.0);
        hsplit.setDividerLocation(290);
        hsplit.setBorder(BorderFactory.createEmptyBorder());
        root.add(hsplit, BorderLayout.CENTER);

        JPanel sb = new JPanel(new BorderLayout());
        sb.setBorder(new EmptyBorder(4, 12, 4, 12));
        sb.setBackground(PANEL);
        status.setFont(new Font(editorFont, Font.PLAIN, 13));
        position.setFont(new Font(editorFont, Font.PLAIN, 13));
        sb.add(status, BorderLayout.LINE_START);
        sb.add(position, BorderLayout.LINE_END);
        root.add(sb, BorderLayout.SOUTH);
        sb.applyComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        // ملاحظة: لا نقلب اتجاه المقسّمات (JSplitPane) حتى لا تنعكس أماكن الألواح
        setContentPane(root);

        addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent e) { if (confirmDiscard()) { dispose(); System.exit(0); } }
        });
        bindKeys();
    }

    // ---------------- المحرر ----------------

    private void setupEditor() {
        StyledDocument doc = editor.getStyledDocument();
        doc.putProperty("i18n", Boolean.TRUE);
        doc.putProperty(TextAttribute.RUN_DIRECTION, TextAttribute.RUN_DIRECTION_RTL);
        editor.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        editor.setFont(new Font(editorFont, Font.PLAIN, (int) fontSize));
        editor.setBackground(Color.WHITE);
        editor.setForeground(C_TEXT);
        editor.setCaretColor(ACCENT);
        editor.setSelectionColor(new Color(0xCCEFEA));
        editor.setMargin(new Insets(12, 16, 12, 16));
        doc.addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { changed(); }
            public void removeUpdate(DocumentEvent e) { changed(); }
            public void changedUpdate(DocumentEvent e) { }
        });
        doc.addUndoableEditListener((UndoableEditEvent e) -> {
            if (highlighting) return;
            if (e.getEdit() instanceof AbstractDocument.DefaultDocumentEvent
                    && ((AbstractDocument.DefaultDocumentEvent) e.getEdit()).getType() == DocumentEvent.EventType.CHANGE) return;
            undo.addEdit(e.getEdit());
        });
        editor.addCaretListener(e -> updatePosition());
        editor.addKeyListener(new KeyAdapter() {
            @Override public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER && e.getModifiers() == 0) { autoIndent(); e.consume(); }
                else if (e.getKeyCode() == KeyEvent.VK_TAB && e.getModifiers() == 0) { editor.replaceSelection("    "); e.consume(); }
            }
        });
    }

    private void changed() {
        if (highlighting) return;
        if (!dirty) { dirty = true; updateTitle(); }
        clearErrorMark();
        highlightTimer.restart();
    }

    private void autoIndent() {
        try {
            int caret = editor.getCaretPosition();
            Document d = editor.getDocument();
            Element root = d.getDefaultRootElement();
            Element line = root.getElement(root.getElementIndex(caret));
            String text = d.getText(line.getStartOffset(), caret - line.getStartOffset());
            StringBuilder ind = new StringBuilder();
            for (char c : text.toCharArray()) { if (c == ' ' || c == '\t') ind.append(c); else break; }
            String t = text.trim();
            if (t.endsWith("{") || t.endsWith("}")) ind.append("    ");
            editor.replaceSelection("\n" + ind);
        } catch (BadLocationException ignored) { }
    }

    private void updatePosition() {
        int c = editor.getCaretPosition();
        Element root = editor.getDocument().getDefaultRootElement();
        int line = root.getElementIndex(c);
        int col = c - root.getElement(line).getStartOffset();
        position.setText(alang.Text.arabicDigits("السطر " + (line + 1) + "، العمود " + (col + 1)));
    }

    /** تلوين الشفرة. */
    private void highlight() {
        StyledDocument doc = editor.getStyledDocument();
        String text;
        try { text = doc.getText(0, doc.getLength()); } catch (BadLocationException e) { return; }
        highlighting = true;
        try {
            SimpleAttributeSet base = new SimpleAttributeSet();
            StyleConstants.setForeground(base, C_TEXT);
            StyleConstants.setFontFamily(base, editorFont);
            StyleConstants.setFontSize(base, (int) fontSize);
            doc.setCharacterAttributes(0, text.length(), base, true);
            SimpleAttributeSet para = new SimpleAttributeSet();
            StyleConstants.setAlignment(para, StyleConstants.ALIGN_RIGHT);
            StyleConstants.setLineSpacing(para, 0.15f);
            doc.setParagraphAttributes(0, text.length(), para, false);
            int i = 0, n = text.length();
            while (i < n) {
                char c = text.charAt(i);
                if (c == '#' || (c == '/' && i + 1 < n && text.charAt(i + 1) == '/')) {
                    int e = text.indexOf('\n', i); if (e < 0) e = n;
                    paint(doc, i, e, C_COMMENT, false, true); i = e; continue;
                }
                if (c == '/' && i + 1 < n && text.charAt(i + 1) == '*') {
                    int e = text.indexOf("*/", i + 2); e = e < 0 ? n : e + 2;
                    paint(doc, i, e, C_COMMENT, false, true); i = e; continue;
                }
                if (c == '"' || c == '«' || c == '\'') {
                    char close = c == '«' ? '»' : c;
                    int e = i + 1;
                    while (e < n && text.charAt(e) != close && text.charAt(e) != '\n') { if (text.charAt(e) == '\\') e++; e++; }
                    e = Math.min(n, e + 1);
                    paint(doc, i, e, C_STR, false, false); i = e; continue;
                }
                if (Text.isDigit(c)) {
                    int e = i;
                    while (e < n && (Text.isDigit(text.charAt(e)) || text.charAt(e) == '.' || text.charAt(e) == '٫')) e++;
                    paint(doc, i, e, C_NUM, false, false); i = e; continue;
                }
                if (Character.isLetter(c) || c == '_') {
                    int e = i;
                    while (e < n && (Character.isLetterOrDigit(text.charAt(e)) || text.charAt(e) == '_' || Text.isMark(text.charAt(e)) || text.charAt(e) == 'ـ')) e++;
                    String w = Text.norm(text.substring(i, e));
                    if (Lexer.KEYWORDS.containsKey(w)) paint(doc, i, e, C_KW, true, false);
                    else if (QUERY_WORDS.contains(w)) paint(doc, i, e, C_QUERY, true, false);
                    else if (Builtins.get(w) instanceof alang.Callable) {
                        int k = e; while (k < n && text.charAt(k) == ' ') k++;
                        if (k < n && text.charAt(k) == '(') paint(doc, i, e, C_FN, false, false);
                    }
                    i = e; continue;
                }
                i++;
            }
        } finally { highlighting = false; }
    }

    private void paint(StyledDocument doc, int s, int e, Color c, boolean bold, boolean italic) {
        SimpleAttributeSet a = new SimpleAttributeSet();
        StyleConstants.setForeground(a, c);
        if (bold) StyleConstants.setBold(a, true);
        if (italic) StyleConstants.setItalic(a, true);
        doc.setCharacterAttributes(s, e - s, a, false);
    }

    private void setupOutput() {
        output.setEditable(false);
        output.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        output.getDocument().putProperty("i18n", Boolean.TRUE);
        output.getDocument().putProperty(TextAttribute.RUN_DIRECTION, TextAttribute.RUN_DIRECTION_RTL);
        output.setFont(new Font(editorFont, Font.PLAIN, 17));
        output.setBackground(new Color(0xF7F6F2));
        output.setMargin(new Insets(10, 14, 10, 14));
    }

    // ---------------- شريط الأدوات ----------------

    private JComponent toolbar() {
        JPanel bar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 8));
        bar.setBackground(PANEL);
        bar.setBorder(new MatteBorder(0, 0, 1, 0, new Color(0xE2DED5)));
        JLabel logo = new JLabel("  ألف  ");
        logo.setFont(new Font(editorFont, Font.BOLD, 22));
        logo.setForeground(ACCENT);
        URL icon = Studio.class.getResource("icon.png");
        if (icon != null) logo.setIcon(new ImageIcon(new ImageIcon(icon).getImage().getScaledInstance(30, 30, Image.SCALE_SMOOTH)));
        bar.add(logo);
        runButton = button("تشغيل (F5)", e -> runProgram());
        runButton.setIcon(new Glyph(0, Color.WHITE));
        runButton.setIconTextGap(8);
        runButton.setBackground(ACCENT);
        runButton.setForeground(Color.WHITE);
        runButton.setOpaque(true);
        runButton.setBorderPainted(false);
        bar.add(runButton);
        stopButton = button("إيقاف", e -> stopProgram());
        stopButton.setIcon(new Glyph(1, C_ERR));
        stopButton.setIconTextGap(8);
        stopButton.setEnabled(false);
        bar.add(stopButton);
        bar.add(sep());
        bar.add(button("جديد", e -> newFile(false)));
        bar.add(button("فتح", e -> openFile()));
        bar.add(button("حفظ", e -> save(false)));
        bar.add(button("حفظ باسم", e -> save(true)));
        bar.add(sep());
        JButton examples = button("أمثلة", null);
        examples.setIcon(new Glyph(2, C_TEXT));
        examples.addActionListener(e -> examplesMenu().show(examples, examples.getWidth(), examples.getHeight()));
        bar.add(examples);
        bar.add(sep());
        bar.add(button("أ+", e -> zoom(2)));
        bar.add(button("أ−", e -> zoom(-2)));
        bar.add(sep());
        bar.add(button("مسح المخرجات", e -> { output.setText(""); tables.removeAll(); }));
        bar.applyComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        return bar;
    }

    private JButton button(String text, ActionListener l) {
        JButton b = new JButton(text);
        b.setFont(new Font(editorFont, Font.PLAIN, 14));
        b.setFocusable(false);
        if (l != null) b.addActionListener(l);
        return b;
    }

    private JComponent sep() {
        JSeparator s = new JSeparator(SwingConstants.VERTICAL);
        s.setPreferredSize(new Dimension(1, 24));
        return s;
    }

    private JPopupMenu examplesMenu() {
        JPopupMenu m = new JPopupMenu();
        m.applyComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        File dir = examplesDir();
        File[] files = dir == null ? null : dir.listFiles((d, n) -> n.endsWith(".alam"));
        if (files == null || files.length == 0) {
            JMenuItem none = new JMenuItem("لا توجد أمثلة");
            none.setEnabled(false);
            m.add(none);
            return m;
        }
        Arrays.sort(files);
        for (File f : files) {
            String label = f.getName().replace(".alam", "");
            try {
                String first = Interp.readSource(f).split("\n", 2)[0].trim();
                if (first.startsWith("#")) label = first.substring(1).trim();
            } catch (IOException ignored) { }
            JMenuItem it = new JMenuItem(label);
            it.setFont(new Font(editorFont, Font.PLAIN, 15));
            it.addActionListener(e -> { if (confirmDiscard()) load(f); });
            m.add(it);
        }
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

    /** لوحة المرجع: كل الدوال مع وصفها، والنقر المزدوج يدرجها. */
    private JComponent reference() {
        JPanel p = new JPanel(new BorderLayout(0, 6));
        p.setBorder(new EmptyBorder(10, 10, 10, 10));
        p.setBackground(PANEL);
        JLabel title = new JLabel("مرجع الدوال");
        title.setFont(new Font(editorFont, Font.BOLD, 16));
        JTextField search = new JTextField();
        search.setFont(new Font(editorFont, Font.PLAIN, 14));
        search.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        DefaultListModel<String> model = new DefaultListModel<>();
        JList<String> list = new JList<>(model);
        list.setFont(new Font(editorFont, Font.PLAIN, 14));
        list.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        final Map<String, String> docs = Builtins.docs();
        Runnable fill = () -> {
            model.clear();
            String q = Text.norm(search.getText().trim());
            for (Map.Entry<String, String> e : docs.entrySet())
                if (q.isEmpty() || Text.norm(e.getKey()).contains(q) || Text.norm(e.getValue()).contains(q)) model.addElement(e.getKey());
        };
        fill.run();
        search.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { fill.run(); }
            public void removeUpdate(DocumentEvent e) { fill.run(); }
            public void changedUpdate(DocumentEvent e) { fill.run(); }
        });
        JTextArea doc = new JTextArea(4, 20);
        doc.setLineWrap(true); doc.setWrapStyleWord(true); doc.setEditable(false);
        doc.setFont(new Font(editorFont, Font.PLAIN, 14));
        doc.setBackground(Color.WHITE);
        doc.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        list.addListSelectionListener(e -> { String k = list.getSelectedValue(); if (k != null) doc.setText(k + "\n" + docs.get(k)); });
        list.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && list.getSelectedValue() != null) {
                    String k = list.getSelectedValue();
                    editor.replaceSelection(Builtins.get(k) instanceof alang.Callable ? k + "()" : k);
                    if (Builtins.get(k) instanceof alang.Callable) editor.setCaretPosition(editor.getCaretPosition() - 1);
                    editor.requestFocusInWindow();
                }
            }
        });
        JPanel top = new JPanel(new BorderLayout(0, 6));
        top.setOpaque(false);
        top.add(title, BorderLayout.NORTH);
        top.add(search, BorderLayout.CENTER);
        p.add(top, BorderLayout.NORTH);
        p.add(new JScrollPane(list), BorderLayout.CENTER);
        p.add(new JScrollPane(doc), BorderLayout.SOUTH);
        p.setPreferredSize(new Dimension(280, 400));
        p.applyComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        return p;
    }

    private void bindKeys() {
        JRootPane rp = getRootPane();
        InputMap im = rp.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW);
        ActionMap am = rp.getActionMap();
        int ctrl = Toolkit.getDefaultToolkit().getMenuShortcutKeyMask();
        bind(im, am, KeyStroke.getKeyStroke(KeyEvent.VK_F5, 0), "run", this::runProgram);
        bind(im, am, KeyStroke.getKeyStroke(KeyEvent.VK_S, ctrl), "save", () -> save(false));
        bind(im, am, KeyStroke.getKeyStroke(KeyEvent.VK_O, ctrl), "open", this::openFile);
        bind(im, am, KeyStroke.getKeyStroke(KeyEvent.VK_N, ctrl), "new", () -> newFile(false));
        bind(im, am, KeyStroke.getKeyStroke(KeyEvent.VK_Z, ctrl), "undo", () -> { if (undo.canUndo()) undo.undo(); });
        bind(im, am, KeyStroke.getKeyStroke(KeyEvent.VK_Y, ctrl), "redo", () -> { if (undo.canRedo()) undo.redo(); });
        bind(im, am, KeyStroke.getKeyStroke(KeyEvent.VK_EQUALS, ctrl), "zoomin", () -> zoom(2));
        bind(im, am, KeyStroke.getKeyStroke(KeyEvent.VK_MINUS, ctrl), "zoomout", () -> zoom(-2));
    }

    private void bind(InputMap im, ActionMap am, KeyStroke ks, String name, Runnable r) {
        im.put(ks, name);
        am.put(name, new AbstractAction() { public void actionPerformed(ActionEvent e) { r.run(); } });
    }

    private void zoom(int d) {
        fontSize = Math.max(12, Math.min(40, fontSize + d));
        editor.setFont(new Font(editorFont, Font.PLAIN, (int) fontSize));
        output.setFont(new Font(editorFont, Font.PLAIN, (int) Math.max(12, fontSize - 3)));
        highlight();
    }

    // ---------------- الملفات ----------------

    static final String WELCOME =
            "# مرحباً بك في استوديو ألف!\n" +
            "# اكتب برنامجك هنا ثم اضغط «تشغيل» أو F5\n\n" +
            "الاسم = \"العالم\"\n" +
            "اطبع(\"مرحباً يا {الاسم}!\")\n\n" +
            "الطلاب = جدول([\n" +
            "    {\"الاسم\": \"علي\"، \"المدينة\": \"القاهرة\"، \"الدرجة\": ٩٠}،\n" +
            "    {\"الاسم\": \"سارة\"، \"المدينة\": \"جدة\"، \"الدرجة\": ٩٥}،\n" +
            "    {\"الاسم\": \"عمر\"، \"المدينة\": \"القاهرة\"، \"الدرجة\": ٧٠}،\n" +
            "    {\"الاسم\": \"ليلى\"، \"المدينة\": \"جدة\"، \"الدرجة\": ٤٥}\n" +
            "])\n\n" +
            "اختر الاسم، الدرجة\n" +
            "من الطلاب\n" +
            "حيث الدرجة > ٦٠\n" +
            "رتب حسب الدرجة تنازليا\n\n" +
            "اختر المدينة، عدد() باسم الطلاب، متوسط(الدرجة) باسم المعدل\n" +
            "من الطلاب\n" +
            "جمع حسب المدينة\n\n" +
            "ارسم(الطلاب، \"الاسم\"، \"الدرجة\")\n";

    private void newFile(boolean welcome) {
        if (!welcome && !confirmDiscard()) return;
        file = null;
        setText(welcome ? WELCOME : "");
        dirty = false;
        updateTitle();
    }

    private void setText(String s) {
        editor.setText(s);
        undo.discardAllEdits();
        highlight();
        editor.setCaretPosition(0);
    }

    private void load(File f) {
        try {
            setText(Interp.readSource(f).replace("\r\n", "\n"));
            file = f;
            dirty = false;
            updateTitle();
            status.setText("فُتح " + f.getName());
        } catch (IOException e) {
            JOptionPane.showMessageDialog(this, "تعذّر فتح الملف: " + e.getMessage(), "خطأ", JOptionPane.ERROR_MESSAGE);
        }
    }

    private JFileChooser chooser() {
        JFileChooser fc = new JFileChooser(file != null ? file.getParentFile() : (examplesDir() != null ? examplesDir() : new File(System.getProperty("user.home"))));
        fc.setFileFilter(new FileNameExtensionFilter("برامج ألف (*.alam)", "alam"));
        fc.applyComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        return fc;
    }

    private void openFile() {
        if (!confirmDiscard()) return;
        JFileChooser fc = chooser();
        if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) load(fc.getSelectedFile());
    }

    private boolean save(boolean as) {
        File target = file;
        if (as || target == null) {
            JFileChooser fc = chooser();
            if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return false;
            target = fc.getSelectedFile();
            if (!target.getName().contains(".")) target = new File(target.getPath() + ".alam");
        }
        try {
            Files.write(target.toPath(), editor.getText().getBytes(StandardCharsets.UTF_8));
            file = target;
            dirty = false;
            updateTitle();
            status.setText("حُفظ " + target.getName());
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
        setTitle((dirty ? "● " : "") + (file == null ? "بدون عنوان" : file.getName()) + " — AStudio استوديو ألف");
    }

    // ---------------- التشغيل ----------------

    private void runProgram() {
        if (running != null) return;
        output.setText("");
        tables.removeAll();
        clearErrorMark();
        bottomTabs.setSelectedIndex(0);
        final String src = editor.getText();
        final Interp in;
        try {
            in = new Interp(new PrintStream(new PaneStream(false), true, "UTF-8"));
        } catch (java.io.UnsupportedEncodingException e) { return; }
        in.rtl = true;
        in.baseDir = file != null ? file.getAbsoluteFile().getParentFile() : (examplesDir() != null ? examplesDir() : new File(System.getProperty("user.home")));
        in.input = prompt -> {
            final String[] r = {null};
            try {
                SwingUtilities.invokeAndWait(() -> {
                    Object v = JOptionPane.showInputDialog(Studio.this, prompt == null || prompt.isEmpty() ? "أدخل قيمة:" : prompt, "إدخال", JOptionPane.QUESTION_MESSAGE);
                    r[0] = v == null ? null : v.toString();
                });
            } catch (Exception ignored) { }
            if (r[0] != null) append((prompt == null ? "" : prompt) + r[0] + "\n", C_FN);
            return r[0];
        };
        in.display = new Interp.Display() {
            public void table(Table t) { SwingUtilities.invokeLater(() -> { insertInline(tableView(t, true)); addTable(t); }); }
            public void chart(List<String> labels, List<Double> values) { SwingUtilities.invokeLater(() -> insertInline(new Chart(labels, values, editorFont))); }
        };
        running = in;
        runButton.setEnabled(false);
        stopButton.setEnabled(true);
        status.setText("يعمل...");
        final long start = System.currentTimeMillis();
        Thread th = new Thread(null, () -> {
            String msg; Color color;
            try {
                in.run(src, file != null ? file.getPath() : "<المحرر>");
                msg = null; color = null;
            } catch (AlangError e) {
                msg = e.format(src); color = C_ERR;
                final int line = e.line;
                SwingUtilities.invokeLater(() -> markError(line));
            } catch (Interp.StopSignal e) {
                msg = "■ أُوقف التنفيذ"; color = C_ERR;
            } catch (Interp.ExitSignal e) {
                msg = null; color = null;
            } catch (StackOverflowError e) {
                msg = "خطأ: تجاوز عمق الاستدعاء الحد الأقصى"; color = C_ERR;
            } catch (Throwable e) {
                msg = "خطأ داخلي: " + e; color = C_ERR;
            }
            in.out.flush();
            final String m = msg; final Color c = color;
            final long ms = System.currentTimeMillis() - start;
            SwingUtilities.invokeLater(() -> {
                if (m != null) append(m + "\n", c);
                running = null;
                runButton.setEnabled(true);
                stopButton.setEnabled(false);
                status.setText(m == null ? "انتهى التنفيذ بنجاح في " + Text.arabicDigits(String.valueOf(ms)) + " مللي ثانية" : (c == C_ERR ? "توقف التنفيذ بسبب خطأ" : "انتهى"));
                if (tables.getTabCount() > 0 && output.getDocument().getLength() == 0) bottomTabs.setSelectedIndex(1);
            });
        }, "alang-run", 1L << 29);
        th.setDaemon(true);
        th.start();
    }

    private void stopProgram() {
        Interp in = running;
        if (in != null) in.stopRequested = true;
    }

    private void markError(int line) {
        if (line <= 0) return;
        Element root = editor.getDocument().getDefaultRootElement();
        if (line > root.getElementCount()) return;
        Element el = root.getElement(line - 1);
        try {
            clearErrorMark();
            errorHighlight = editor.getHighlighter().addHighlight(el.getStartOffset(), Math.max(el.getStartOffset(), el.getEndOffset() - 1),
                    new DefaultHighlighter.DefaultHighlightPainter(new Color(0xFDE2E2)));
            editor.setCaretPosition(el.getStartOffset());
        } catch (BadLocationException ignored) { }
    }

    private void clearErrorMark() {
        if (errorHighlight != null) { editor.getHighlighter().removeHighlight(errorHighlight); errorHighlight = null; }
    }

    private void append(String s, Color c) {
        StyledDocument d = output.getStyledDocument();
        SimpleAttributeSet a = new SimpleAttributeSet();
        if (c != null) StyleConstants.setForeground(a, c);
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
        private final boolean err;
        PaneStream(boolean err) { this.err = err; }
        @Override public synchronized void write(int b) { buf.write(b); }
        @Override public synchronized void write(byte[] b, int off, int len) { buf.write(b, off, len); }
        @Override public synchronized void flush() {
            if (buf.size() == 0) return;
            final String s = new String(buf.toByteArray(), StandardCharsets.UTF_8);
            buf.reset();
            SwingUtilities.invokeLater(() -> append(s, err ? C_ERR : null));
        }
    }

    // ---------------- الجداول ----------------

    private void addTable(Table t) {
        JScrollPane sp = tableView(t, false);
        sp.putClientProperty("alang.table", t);
        tables.addTab("جدول " + Text.arabicDigits(String.valueOf(tables.getTabCount() + 1)) + " (" + Text.arabicDigits(String.valueOf(t.size())) + ")", sp);
    }

    /** يدرج مكوّناً (جدول أو رسم) داخل لوحة المخرجات. */
    private void insertInline(JComponent c) {
        StyledDocument d = output.getStyledDocument();
        SimpleAttributeSet a = new SimpleAttributeSet();
        StyleConstants.setComponent(a, c);
        SimpleAttributeSet para = new SimpleAttributeSet();
        StyleConstants.setAlignment(para, StyleConstants.ALIGN_RIGHT);
        StyleConstants.setSpaceAbove(para, 4);
        StyleConstants.setSpaceBelow(para, 8);
        try {
            int start = d.getLength();
            d.insertString(start, " ", a);
            d.insertString(d.getLength(), "\n", null);
            d.setParagraphAttributes(start, 2, para, false);
        } catch (BadLocationException ignored) { }
        output.setCaretPosition(d.getLength());
    }

    private JScrollPane tableView(Table t, boolean inline) {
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
                row[i] = types[i] == Double.class ? (v == null ? null : (Object) Ops.dbl(v, "")) : (v == null ? "" : Ops.str(v));
            }
            m.addRow(row);
        }
        JTable jt = new JTable(m);
        jt.setAutoCreateRowSorter(true);
        jt.setFont(new Font(editorFont, Font.PLAIN, 15));
        jt.setRowHeight(28);
        jt.getTableHeader().setFont(new Font(editorFont, Font.BOLD, 15));
        jt.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        jt.setGridColor(new Color(0xE5E7EB));
        DefaultTableCellRenderer numR = new DefaultTableCellRenderer() {
            @Override protected void setValue(Object v) { setText(v == null ? "" : Ops.fmtNum(Ops.num((Double) v))); }
        };
        numR.setHorizontalAlignment(SwingConstants.LEFT);
        jt.setDefaultRenderer(Double.class, numR);
        DefaultTableCellRenderer strR = new DefaultTableCellRenderer();
        strR.setHorizontalAlignment(SwingConstants.RIGHT);
        jt.setDefaultRenderer(String.class, strR);
        JScrollPane sp = new JScrollPane(jt);
        sp.applyComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        if (inline) {
            jt.setFillsViewportHeight(true);
            int w = 0;
            FontMetrics fm = jt.getFontMetrics(jt.getFont());
            FontMetrics hm = jt.getFontMetrics(jt.getTableHeader().getFont());
            for (int i = 0; i < cols.length; i++) {
                int cw = hm.stringWidth(String.valueOf(cols[i])) + 36;
                for (int r = 0; r < Math.min(200, m.getRowCount()); r++) {
                    Object v = m.getValueAt(r, i);
                    String txt = v == null ? "" : (v instanceof Double ? Ops.fmtNum(Ops.num((Double) v)) : v.toString());
                    cw = Math.max(cw, fm.stringWidth(txt) + 28);
                }
                cw = Math.min(cw, 320);
                jt.getColumnModel().getColumn(i).setPreferredWidth(cw);
                w += cw;
            }
            jt.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
            int visible = Math.min(m.getRowCount(), 12);
            int h = jt.getTableHeader().getPreferredSize().height + Math.max(1, visible) * jt.getRowHeight() + 4;
            if (m.getRowCount() > 12) w += 18;
            Dimension dim = new Dimension(Math.min(w + 4, 900), h);
            sp.setPreferredSize(dim);
            sp.setMaximumSize(dim);
            sp.setBorder(BorderFactory.createLineBorder(new Color(0xD6D3CC)));
            sp.setAlignmentY(0.8f);
        }
        return sp;
    }

    private void exportTable() {
        Component c = tables.getSelectedComponent();
        if (!(c instanceof JScrollPane)) { status.setText("لا يوجد جدول لحفظه"); return; }
        Table t = (Table) ((JScrollPane) c).getClientProperty("alang.table");
        JFileChooser fc = new JFileChooser(file != null ? file.getParentFile() : new File(System.getProperty("user.home")));
        fc.setFileFilter(new FileNameExtensionFilter("CSV", "csv"));
        fc.applyComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
        File f = fc.getSelectedFile();
        if (!f.getName().toLowerCase().endsWith(".csv")) f = new File(f.getPath() + ".csv");
        try {
            Files.write(f.toPath(), ("\uFEFF" + alang.Data.toCsv(t)).getBytes(StandardCharsets.UTF_8));
            status.setText("حُفظ الجدول في " + f.getName());
        } catch (IOException e) {
            JOptionPane.showMessageDialog(this, "تعذّر الحفظ: " + e.getMessage(), "خطأ", JOptionPane.ERROR_MESSAGE);
        }
    }

    /** رسم بياني بالأعمدة الأفقية من اليمين لليسار. */
    static final class Chart extends JComponent {
        final List<String> labels; final List<Double> values; final String font;
        Chart(List<String> l, List<Double> v, String font) {
            labels = l; values = v; this.font = font;
            setPreferredSize(new Dimension(620, 24 + 34 * Math.max(1, l.size())));
            setMaximumSize(getPreferredSize());
            setAlignmentY(0.8f);
        }
        @Override protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setColor(Color.WHITE);
            g.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 12, 12);
            g.setColor(new Color(0xE2DED5));
            g.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 12, 12);
            Font f = new Font(font, Font.PLAIN, 15);
            g.setFont(f);
            FontMetrics fm = g.getFontMetrics();
            int labelW = 0;
            for (String s : labels) labelW = Math.max(labelW, fm.stringWidth(s));
            labelW = Math.min(labelW, 200);
            double max = 0;
            for (Double v : values) if (v != null) max = Math.max(max, Math.abs(v));
            int right = getWidth() - 16, barRight = right - labelW - 12, barMaxW = barRight - 70;
            for (int i = 0; i < labels.size(); i++) {
                int y = 14 + i * 34;
                String lab = labels.get(i);
                g.setColor(C_TEXT);
                g.drawString(lab, right - fm.stringWidth(lab), y + 20);
                Double v = values.get(i);
                int w = (v == null || max == 0) ? 0 : (int) Math.round(Math.abs(v) / max * barMaxW);
                g.setColor(new Color(0x1E6FD9));
                g.fillRoundRect(barRight - w, y + 4, Math.max(w, 2), 22, 8, 8);
                String vs = v == null ? "فارغ" : Ops.fmtNum(Ops.num(v));
                g.setColor(new Color(0x52525B));
                g.drawString(vs, barRight - w - 8 - fm.stringWidth(vs), y + 20);
            }
            g.dispose();
        }
    }

    /** أيقونات مرسومة: ٠ تشغيل، ١ إيقاف، ٢ قائمة. */
    static final class Glyph implements Icon {
        final int kind; final Color color;
        Glyph(int k, Color c) { kind = k; color = c; }
        public int getIconWidth() { return 12; }
        public int getIconHeight() { return 12; }
        public void paintIcon(Component c, Graphics g, int x, int y) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(c.isEnabled() ? color : Color.GRAY);
            if (kind == 0) g2.fillPolygon(new int[]{x + 11, x + 1, x + 11}, new int[]{y, y + 6, y + 12}, 3);
            else if (kind == 1) g2.fillRoundRect(x + 1, y + 1, 10, 10, 3, 3);
            else g2.fillPolygon(new int[]{x + 1, x + 11, x + 6}, new int[]{y + 4, y + 4, y + 10}, 3);
            g2.dispose();
        }
    }

    // ---------------- أرقام الأسطر ----------------

    static final class LineNumbers extends JComponent {
        private final JTextPane ed;
        LineNumbers(JTextPane ed) {
            this.ed = ed;
            setBackground(new Color(0xF4F2EC));
            setOpaque(true);
            setBorder(new MatteBorder(0, 1, 0, 0, new Color(0xE2DED5)));
            ed.getDocument().addDocumentListener(new DocumentListener() {
                public void insertUpdate(DocumentEvent e) { refresh(); }
                public void removeUpdate(DocumentEvent e) { refresh(); }
                public void changedUpdate(DocumentEvent e) { refresh(); }
            });
            ed.addCaretListener(e -> repaint());
            ed.addComponentListener(new ComponentAdapter() { @Override public void componentResized(ComponentEvent e) { refresh(); } });
        }
        private void refresh() { SwingUtilities.invokeLater(() -> { revalidate(); repaint(); }); }
        @Override public Dimension getPreferredSize() {
            int lines = ed.getDocument().getDefaultRootElement().getElementCount();
            FontMetrics fm = getFontMetrics(numFont());
            return new Dimension(fm.stringWidth(Text.arabicDigits(String.valueOf(Math.max(99, lines)))) + 24, ed.getPreferredSize().height);
        }
        private Font numFont() { return new Font(ed.getFont().getFamily(), Font.PLAIN, Math.max(11, ed.getFont().getSize() - 4)); }
        @Override protected void paintComponent(Graphics g) {
            g.setColor(getBackground());
            Rectangle clip = g.getClipBounds();
            g.fillRect(clip.x, clip.y, clip.width, clip.height);
            ((Graphics2D) g).setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setFont(numFont());
            FontMetrics fm = g.getFontMetrics();
            Element root = ed.getDocument().getDefaultRootElement();
            int caretLine = root.getElementIndex(ed.getCaretPosition());
            for (int i = 0; i < root.getElementCount(); i++) {
                Rectangle r = rect(root.getElement(i).getStartOffset());
                if (r == null) continue;
                if (r.y + r.height < clip.y) continue;
                if (r.y > clip.y + clip.height) break;
                String s = Text.arabicDigits(String.valueOf(i + 1));
                g.setColor(i == caretLine ? ACCENT : new Color(0xA8A29E));
                int y = r.y + (r.height + fm.getAscent() - fm.getDescent()) / 2;
                g.drawString(s, (getWidth() - fm.stringWidth(s)) / 2, y);
            }
        }
        @SuppressWarnings("deprecation")
        private Rectangle rect(int off) {
            try {
                try {
                    java.lang.reflect.Method m = JTextComponent.class.getMethod("modelToView2D", int.class);
                    Object r = m.invoke(ed, off);
                    return r == null ? null : ((java.awt.geom.Rectangle2D) r).getBounds();
                } catch (NoSuchMethodException e) {
                    return ed.modelToView(off);
                }
            } catch (Exception e) { return null; }
        }
    }
}
