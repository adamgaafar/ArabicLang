package alef;

import java.util.ArrayList;
import java.util.List;

/** خطأ في برنامج ألف، برسالة عربية وموقع في الملف. */
public class AlefError extends RuntimeException {
    public String file;
    public int line, col;
    /** القيمة التي رماها المستخدم بـ «ارم»، إن وجدت. */
    public Object value;
    public final List<String> trace = new ArrayList<>();

    public AlefError(String msg) { this(msg, null, -1, -1); }

    public AlefError(String msg, String file, int line, int col) {
        super(msg);
        this.file = file; this.line = line; this.col = col;
    }

    public AlefError at(String file, int line, int col) {
        if (this.line < 0) { this.file = file; this.line = line; this.col = col; }
        return this;
    }

    public String format(String source) {
        StringBuilder b = new StringBuilder();
        b.append("خطأ");
        if (line > 0) {
            b.append(" في السطر ").append(line);
            if (file != null && !file.isEmpty() && !file.startsWith("<")) b.append(" من ").append(new java.io.File(file).getName());
        }
        b.append(": ").append(getMessage());
        if (source != null && line > 0) {
            String[] lines = source.split("\n", -1);
            if (line <= lines.length) {
                String l = lines[line - 1].replace("\r", "").trim();
                if (!l.isEmpty()) b.append("\n    ").append(line).append(" | ").append(l);
            }
        }
        for (int i = 0; i < trace.size() && i < 8; i++) b.append("\n    ").append(trace.get(i));
        if (trace.size() > 8) b.append("\n    ...");
        return b.toString();
    }
}
