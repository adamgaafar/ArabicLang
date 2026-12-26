package alef;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/** قراءة وكتابة ملفات Excel (.xlsx) بدون أي مكتبات خارجية. */
public final class Xlsx {
    private Xlsx() {}

    // ======================= القراءة =======================

    /** يقرأ ورقة (بالاسم أو الرقم من ١، أو الأولى إذا كانت null) إلى جدول؛ الصف الأول عناوين. */
    public static Table read(File f, Object sheet) throws IOException {
        Map<String, byte[]> parts = unzip(f);
        List<String> shared = sharedStrings(parts.get("xl/sharedStrings.xml"));
        Set<Integer> dateStyles = dateStyles(parts.get("xl/styles.xml"));
        String sheetPath = sheetPath(parts, sheet);
        byte[] xml = parts.get(sheetPath);
        if (xml == null) throw new AlefError("لم أجد الورقة " + (sheet == null ? "الأولى" : Ops.repr(sheet)) + " في الملف «" + f.getName() + "»");
        List<Map<Integer, Object>> rows = sheetRows(xml, shared, dateStyles);

        Table t = new Table();
        if (rows.isEmpty()) return t;
        Map<Integer, Object> head = rows.get(0);
        int maxCol = 0;
        for (Map<Integer, Object> r : rows) for (int c : r.keySet()) maxCol = Math.max(maxCol, c);
        List<String> names = new ArrayList<>();
        Set<String> used = new HashSet<>();
        for (int c = 0; c <= maxCol; c++) {
            Object h = head.get(c);
            String n = h == null || Ops.str(h).trim().isEmpty() ? "عمود" + (c + 1) : Ops.str(h).trim();
            String base = n; int k = 2;
            while (used.contains(n)) n = base + "_" + k++;
            used.add(n);
            names.add(n);
            t.addColumn(n);
        }
        for (int i = 1; i < rows.size(); i++) {
            Map<Integer, Object> r = rows.get(i);
            if (r.isEmpty()) continue;
            Map<String, Object> row = new LinkedHashMap<>();
            for (int c = 0; c <= maxCol; c++) row.put(names.get(c), r.get(c));
            t.addRow(row);
        }
        return t;
    }

    /** أسماء الأوراق في الملف. */
    public static List<String> sheetNames(File f) throws IOException {
        Map<String, byte[]> parts = unzip(f);
        List<String> names = new ArrayList<>();
        for (String[] s : sheets(parts)) names.add(s[0]);
        return names;
    }

    private static Map<String, byte[]> unzip(File f) throws IOException {
        Map<String, byte[]> parts = new HashMap<>();
        try (ZipInputStream z = new ZipInputStream(new FileInputStream(f))) {
            ZipEntry e;
            byte[] buf = new byte[8192];
            while ((e = z.getNextEntry()) != null) {
                ByteArrayOutputStream b = new ByteArrayOutputStream();
                int n;
                while ((n = z.read(buf)) > 0) b.write(buf, 0, n);
                parts.put(e.getName().replace('\\', '/'), b.toByteArray());
            }
        } catch (java.util.zip.ZipException e) {
            throw new AlefError("الملف «" + f.getName() + "» ليس ملف Excel صالحاً (.xlsx). الملفات القديمة .xls غير مدعومة: احفظها من Excel بصيغة .xlsx أو CSV");
        }
        if (!parts.containsKey("xl/workbook.xml"))
            throw new AlefError("الملف «" + f.getName() + "» ليس ملف Excel صالحاً (.xlsx)");
        return parts;
    }

    private static XMLStreamReader xml(byte[] data) {
        try {
            XMLInputFactory f = XMLInputFactory.newInstance();
            f.setProperty(XMLInputFactory.SUPPORT_DTD, false);
            f.setProperty(XMLInputFactory.IS_NAMESPACE_AWARE, false);
            return f.createXMLStreamReader(new ByteArrayInputStream(data), "UTF-8");
        } catch (XMLStreamException e) { throw new AlefError("ملف Excel تالف: " + e.getMessage()); }
    }

    private static String local(String name) { int i = name.indexOf(':'); return i < 0 ? name : name.substring(i + 1); }

    private static String attr(XMLStreamReader r, String name) {
        for (int i = 0; i < r.getAttributeCount(); i++) {
            String n = r.getAttributeLocalName(i);
            if (n.equals(name) || local(n).equals(name)) return r.getAttributeValue(i);
        }
        return null;
    }

    /** [اسم الورقة، المسار] بالترتيب. */
    private static List<String[]> sheets(Map<String, byte[]> parts) {
        Map<String, String> rels = new HashMap<>();
        byte[] relXml = parts.get("xl/_rels/workbook.xml.rels");
        if (relXml != null) {
            XMLStreamReader r = xml(relXml);
            try {
                while (r.hasNext()) {
                    if (r.next() == XMLStreamConstants.START_ELEMENT && local(r.getLocalName()).equals("Relationship")) {
                        String target = attr(r, "Target");
                        if (target == null) continue;
                        if (target.startsWith("/")) target = target.substring(1);
                        else if (!target.startsWith("xl/")) target = "xl/" + target;
                        rels.put(attr(r, "Id"), target);
                    }
                }
            } catch (XMLStreamException e) { throw new AlefError("ملف Excel تالف: " + e.getMessage()); }
        }
        List<String[]> out = new ArrayList<>();
        XMLStreamReader r = xml(parts.get("xl/workbook.xml"));
        try {
            int i = 1;
            while (r.hasNext()) {
                if (r.next() == XMLStreamConstants.START_ELEMENT && local(r.getLocalName()).equals("sheet")) {
                    String id = attr(r, "id");
                    String path = id != null && rels.containsKey(id) ? rels.get(id) : "xl/worksheets/sheet" + i + ".xml";
                    out.add(new String[]{attr(r, "name"), path});
                    i++;
                }
            }
        } catch (XMLStreamException e) { throw new AlefError("ملف Excel تالف: " + e.getMessage()); }
        return out;
    }

    private static String sheetPath(Map<String, byte[]> parts, Object sheet) {
        List<String[]> all = sheets(parts);
        if (all.isEmpty()) return "xl/worksheets/sheet1.xml";
        if (sheet == null) return all.get(0)[1];
        if (Ops.isNum(sheet)) {
            int i = (int) Ops.lng(sheet, "رقم الورقة");
            if (i < 1 || i > all.size()) throw new AlefError("رقم الورقة " + i + " غير موجود، الملف فيه " + all.size() + " ورقة");
            return all.get(i - 1)[1];
        }
        String want = Text.norm(Ops.str(sheet).trim());
        List<String> names = new ArrayList<>();
        for (String[] s : all) { if (Text.norm(s[0].trim()).equals(want)) return s[1]; names.add(s[0]); }
        throw new AlefError("لا توجد ورقة باسم " + Ops.repr(sheet) + ". الأوراق الموجودة: " + String.join("، ", names));
    }

    private static List<String> sharedStrings(byte[] data) {
        List<String> out = new ArrayList<>();
        if (data == null) return out;
        XMLStreamReader r = xml(data);
        try {
            StringBuilder cur = null;
            boolean inT = false, inRph = false;
            while (r.hasNext()) {
                int ev = r.next();
                if (ev == XMLStreamConstants.START_ELEMENT) {
                    String n = local(r.getLocalName());
                    if (n.equals("si")) cur = new StringBuilder();
                    else if (n.equals("t")) inT = true;
                    else if (n.equals("rPh")) inRph = true;
                } else if (ev == XMLStreamConstants.END_ELEMENT) {
                    String n = local(r.getLocalName());
                    if (n.equals("si")) { out.add(cur == null ? "" : cur.toString()); cur = null; }
                    else if (n.equals("t")) inT = false;
                    else if (n.equals("rPh")) inRph = false;
                } else if ((ev == XMLStreamConstants.CHARACTERS || ev == XMLStreamConstants.CDATA) && inT && !inRph && cur != null) {
                    cur.append(r.getText());
                }
            }
        } catch (XMLStreamException e) { throw new AlefError("ملف Excel تالف: " + e.getMessage()); }
        return out;
    }

    /** أرقام أنماط الخلايا التي تمثل تواريخ. */
    private static Set<Integer> dateStyles(byte[] data) {
        Set<Integer> out = new HashSet<>();
        if (data == null) return out;
        Set<Integer> dateFmts = new HashSet<>();
        for (int i = 14; i <= 22; i++) dateFmts.add(i);
        for (int i = 45; i <= 47; i++) dateFmts.add(i);
        XMLStreamReader r = xml(data);
        try {
            boolean inXfs = false;
            int idx = 0;
            while (r.hasNext()) {
                int ev = r.next();
                if (ev == XMLStreamConstants.START_ELEMENT) {
                    String n = local(r.getLocalName());
                    if (n.equals("numFmt")) {
                        String code = attr(r, "formatCode");
                        String id = attr(r, "numFmtId");
                        if (code != null && id != null) {
                            String c = code.replaceAll("\"[^\"]*\"", "").replaceAll("\\[[^\\]]*\\]", "").toLowerCase();
                            if (c.matches(".*[dy].*") || (c.contains("m") && !c.contains("0") && !c.contains("#"))) dateFmts.add(Integer.parseInt(id));
                        }
                    } else if (n.equals("cellXfs")) { inXfs = true; idx = 0; }
                    else if (n.equals("xf") && inXfs) {
                        String id = attr(r, "numFmtId");
                        if (id != null && dateFmts.contains(Integer.parseInt(id))) out.add(idx);
                        idx++;
                    }
                } else if (ev == XMLStreamConstants.END_ELEMENT && local(r.getLocalName()).equals("cellXfs")) inXfs = false;
            }
        } catch (XMLStreamException | NumberFormatException e) { /* نتجاهل الأنماط التالفة */ }
        return out;
    }

    private static int colIndex(String ref) {
        int c = 0;
        for (int i = 0; i < ref.length(); i++) {
            char ch = ref.charAt(i);
            if (ch >= 'A' && ch <= 'Z') c = c * 26 + (ch - 'A' + 1);
            else if (ch >= 'a' && ch <= 'z') c = c * 26 + (ch - 'a' + 1);
            else break;
        }
        return c - 1;
    }

    private static List<Map<Integer, Object>> sheetRows(byte[] data, List<String> shared, Set<Integer> dateStyles) {
        List<Map<Integer, Object>> rows = new ArrayList<>();
        XMLStreamReader r = xml(data);
        try {
            Map<Integer, Object> row = null;
            int rowNum = 0, col = -1, style = 0;
            String type = null;
            StringBuilder val = null;
            boolean capture = false;
            while (r.hasNext()) {
                int ev = r.next();
                if (ev == XMLStreamConstants.START_ELEMENT) {
                    String n = local(r.getLocalName());
                    if (n.equals("row")) {
                        String rn = attr(r, "r");
                        int num = rn == null ? rowNum + 1 : Integer.parseInt(rn);
                        while (rowNum < num - 1) { rows.add(new LinkedHashMap<>()); rowNum++; }
                        row = new LinkedHashMap<>();
                        rowNum = num;
                        col = -1;
                    } else if (n.equals("c")) {
                        String ref = attr(r, "r");
                        col = ref == null ? col + 1 : colIndex(ref);
                        type = attr(r, "t");
                        String s = attr(r, "s");
                        style = s == null ? 0 : Integer.parseInt(s);
                        val = new StringBuilder();
                    } else if (n.equals("v") || (n.equals("t") && "inlineStr".equals(type))) {
                        capture = true;
                    }
                } else if (ev == XMLStreamConstants.END_ELEMENT) {
                    String n = local(r.getLocalName());
                    if (n.equals("v") || n.equals("t")) capture = false;
                    else if (n.equals("c") && row != null && val != null) {
                        Object v = cell(val.toString(), type, style, shared, dateStyles);
                        if (v != null) row.put(col, v);
                        val = null;
                    } else if (n.equals("row") && row != null) { rows.add(row); row = null; }
                } else if ((ev == XMLStreamConstants.CHARACTERS || ev == XMLStreamConstants.CDATA) && capture && val != null) {
                    val.append(r.getText());
                }
            }
        } catch (XMLStreamException | NumberFormatException e) { throw new AlefError("ملف Excel تالف: " + e.getMessage()); }
        while (!rows.isEmpty() && rows.get(rows.size() - 1).isEmpty()) rows.remove(rows.size() - 1);
        return rows;
    }

    private static Object cell(String raw, String type, int style, List<String> shared, Set<Integer> dateStyles) {
        if (type == null) type = "n";
        switch (type) {
            case "s": {
                try { int i = Integer.parseInt(raw.trim()); return i < shared.size() ? shared.get(i) : ""; }
                catch (NumberFormatException e) { return raw; }
            }
            case "inlineStr": case "str": return raw;
            case "b": return raw.trim().equals("1");
            case "e": return null;
            default: {
                if (raw.isEmpty()) return null;
                try {
                    double d = Double.parseDouble(raw);
                    if (dateStyles.contains(style)) return excelDate(d);
                    return Ops.num(d);
                } catch (NumberFormatException e) { return raw; }
            }
        }
    }

    /** رقم تاريخ Excel ← نص "2026-12-25" (مع الوقت إن وُجد). */
    static String excelDate(double serial) {
        long days = (long) Math.floor(serial);
        double frac = serial - days;
        LocalDate d = LocalDate.of(1899, 12, 30).plusDays(days);
        if (frac < 1e-9) return d.toString();
        long secs = Math.round(frac * 86400);
        LocalDateTime t = d.atStartOfDay().plusSeconds(secs);
        return t.toString().replace('T', ' ');
    }

    // ======================= الكتابة =======================

    /** يحفظ جدولاً (أو عدة جداول في قاموس: اسم الورقة ← جدول) في ملف xlsx من اليمين لليسار. */
    public static void write(Map<String, Table> sheets, File f) throws IOException {
        File parent = f.getAbsoluteFile().getParentFile();
        if (parent != null) parent.mkdirs();
        try (OutputStream fo = new FileOutputStream(f); ZipOutputStream z = new ZipOutputStream(fo)) {
            List<String> names = new ArrayList<>();
            for (String n : sheets.keySet()) names.add(safeSheetName(n, names));

            StringBuilder ct = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n"
                    + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
                    + "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
                    + "<Default Extension=\"xml\" ContentType=\"application/xml\"/>"
                    + "<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>"
                    + "<Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>");
            for (int i = 1; i <= names.size(); i++)
                ct.append("<Override PartName=\"/xl/worksheets/sheet").append(i).append(".xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>");
            ct.append("</Types>");
            put(z, "[Content_Types].xml", ct.toString());
            put(z, "_rels/.rels", "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n"
                    + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                    + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/>"
                    + "</Relationships>");

            StringBuilder wb = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n"
                    + "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">"
                    + "<bookViews><workbookView/></bookViews><sheets>");
            StringBuilder rels = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n"
                    + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">");
            for (int i = 1; i <= names.size(); i++) {
                wb.append("<sheet name=\"").append(esc(names.get(i - 1))).append("\" sheetId=\"").append(i).append("\" r:id=\"rId").append(i).append("\"/>");
                rels.append("<Relationship Id=\"rId").append(i).append("\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet").append(i).append(".xml\"/>");
            }
            wb.append("</sheets></workbook>");
            rels.append("<Relationship Id=\"rId").append(names.size() + 1).append("\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/>");
            rels.append("</Relationships>");
            put(z, "xl/workbook.xml", wb.toString());
            put(z, "xl/_rels/workbook.xml.rels", rels.toString());
            // ٠: عادي، ١: عنوان عريض بخلفية، ٢: رقم بفواصل
            put(z, "xl/styles.xml", "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n"
                    + "<styleSheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">"
                    + "<fonts count=\"2\"><font><sz val=\"11\"/><name val=\"Calibri\"/></font><font><b/><sz val=\"11\"/><color rgb=\"FFFFFFFF\"/><name val=\"Calibri\"/></font></fonts>"
                    + "<fills count=\"3\"><fill><patternFill patternType=\"none\"/></fill><fill><patternFill patternType=\"gray125\"/></fill>"
                    + "<fill><patternFill patternType=\"solid\"><fgColor rgb=\"FF1E6FD9\"/><bgColor indexed=\"64\"/></patternFill></fill></fills>"
                    + "<borders count=\"1\"><border><left/><right/><top/><bottom/><diagonal/></border></borders>"
                    + "<cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs>"
                    + "<cellXfs count=\"3\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\"/>"
                    + "<xf numFmtId=\"0\" fontId=\"1\" fillId=\"2\" borderId=\"0\" xfId=\"0\" applyFont=\"1\" applyFill=\"1\"/>"
                    + "<xf numFmtId=\"4\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyNumberFormat=\"1\"/></cellXfs>"
                    + "<cellStyles count=\"1\"><cellStyle name=\"Normal\" xfId=\"0\" builtinId=\"0\"/></cellStyles>"
                    + "</styleSheet>");
            int i = 1;
            for (Table t : sheets.values()) put(z, "xl/worksheets/sheet" + (i++) + ".xml", sheetXml(t));
        }
    }

    private static String safeSheetName(String n, List<String> used) {
        String s = n.replaceAll("[\\[\\]:*?/\\\\]", " ").trim();
        if (s.isEmpty()) s = "ورقة";
        if (s.length() > 31) s = s.substring(0, 31);
        String base = s; int k = 2;
        while (used.contains(s)) s = base + " " + k++;
        return s;
    }

    private static String colName(int c) {
        StringBuilder b = new StringBuilder();
        c++;
        while (c > 0) { int m = (c - 1) % 26; b.insert(0, (char) ('A' + m)); c = (c - 1) / 26; }
        return b.toString();
    }

    private static String sheetXml(Table t) {
        StringBuilder b = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n"
                + "<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">"
                + "<sheetViews><sheetView rightToLeft=\"1\" workbookViewId=\"0\"><pane ySplit=\"1\" topLeftCell=\"A2\" activePane=\"bottomLeft\" state=\"frozen\"/></sheetView></sheetViews>");
        if (!t.cols.isEmpty()) {
            b.append("<cols>");
            for (int c = 0; c < t.cols.size(); c++) {
                int w = Text.width(t.cols.get(c));
                for (int r = 0; r < Math.min(200, t.rows.size()); r++) w = Math.max(w, Text.width(Ops.str(t.rows.get(r).get(t.cols.get(c)))));
                b.append("<col min=\"").append(c + 1).append("\" max=\"").append(c + 1).append("\" width=\"").append(Math.min(60, w + 4)).append("\" customWidth=\"1\"/>");
            }
            b.append("</cols>");
        }
        b.append("<sheetData>");
        b.append("<row r=\"1\">");
        for (int c = 0; c < t.cols.size(); c++)
            b.append("<c r=\"").append(colName(c)).append("1\" t=\"inlineStr\" s=\"1\"><is><t>").append(esc(t.cols.get(c))).append("</t></is></c>");
        b.append("</row>");
        int rn = 2;
        for (Map<String, Object> row : t.rows) {
            b.append("<row r=\"").append(rn).append("\">");
            for (int c = 0; c < t.cols.size(); c++) {
                Object v = row.get(t.cols.get(c));
                if (v == null) continue;
                String ref = colName(c) + rn;
                if (v instanceof Boolean) b.append("<c r=\"").append(ref).append("\" t=\"b\"><v>").append(((Boolean) v) ? 1 : 0).append("</v></c>");
                else if (Ops.isNum(v)) {
                    double d = Ops.dbl(v, "");
                    boolean whole = d == Math.rint(d);
                    b.append("<c r=\"").append(ref).append("\"").append(whole && Math.abs(d) >= 1000 ? " s=\"2\"" : "").append("><v>").append(Ops.fmtNum(v).replace(",", "")).append("</v></c>");
                } else b.append("<c r=\"").append(ref).append("\" t=\"inlineStr\"><is><t xml:space=\"preserve\">").append(esc(Ops.str(v))).append("</t></is></c>");
            }
            b.append("</row>");
            rn++;
        }
        b.append("</sheetData></worksheet>");
        return b.toString();
    }

    private static void put(ZipOutputStream z, String name, String content) throws IOException {
        z.putNextEntry(new ZipEntry(name));
        z.write(content.getBytes(StandardCharsets.UTF_8));
        z.closeEntry();
    }

    private static String esc(String s) {
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '<': b.append("&lt;"); break;
                case '>': b.append("&gt;"); break;
                case '&': b.append("&amp;"); break;
                case '"': b.append("&quot;"); break;
                default:
                    if (c < 0x20 && c != '\t' && c != '\n' && c != '\r') break;
                    b.append(c);
            }
        }
        return b.toString();
    }
}
