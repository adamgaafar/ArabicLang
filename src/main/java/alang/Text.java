package alang;

/** أدوات النص العربي: التوحيد، عرض الحروف، والأرقام العربية. */
public final class Text {
    private Text() {}

    /** يوحّد الكلمة: يحذف التشكيل والتطويل ويوحّد الألف والياء. */
    public static String norm(String s) {
        StringBuilder b = null;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            char r = c;
            if (c == 'أ' || c == 'إ' || c == 'آ' || c == 'ٱ') r = 'ا';
            else if (c == 'ى') r = 'ي';
            else if (isMark(c) || c == 'ـ') r = 0;
            if (r != c && b == null) { b = new StringBuilder(s.length()); b.append(s, 0, i); }
            if (b != null && r != 0) b.append(r);
        }
        return b == null ? s : b.toString();
    }

    /** علامات التشكيل (حركات) التي لا تأخذ عرضاً على الشاشة. */
    public static boolean isMark(char c) {
        return (c >= '\u064B' && c <= '\u065F') || c == '\u0670'
                || Character.getType(c) == Character.NON_SPACING_MARK
                || Character.getType(c) == Character.ENCLOSING_MARK
                || c == '\u200C' || c == '\u200D' || c == '\u200E' || c == '\u200F' || c == '\u061C';
    }

    /** عرض النص على الشاشة بالأعمدة. */
    public static int width(String s) {
        int w = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (Character.isLowSurrogate(c)) continue;
            if (isMark(c)) continue;
            w++;
        }
        return w;
    }

    public static boolean isDigit(char c) {
        return (c >= '0' && c <= '9') || (c >= '٠' && c <= '٩') || (c >= '۰' && c <= '۹');
    }

    public static char toAscii(char c) {
        if (c >= '٠' && c <= '٩') return (char) ('0' + (c - '٠'));
        if (c >= '۰' && c <= '۹') return (char) ('0' + (c - '۰'));
        return c;
    }

    /** يحوّل الأرقام العربية-الهندية إلى أرقام لاتينية. */
    public static String asciiDigits(String s) {
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '٫') c = '.';
            else if (c == '٬') continue;
            b.append(toAscii(c));
        }
        return b.toString();
    }

    /** يحوّل الأرقام اللاتينية إلى أرقام عربية (٠١٢٣). */
    public static String arabicDigits(String s) {
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '0' && c <= '9') b.append((char) ('٠' + (c - '0')));
            else if (c == '.' && i > 0 && i + 1 < s.length() && Character.isDigit(s.charAt(i - 1)) && Character.isDigit(s.charAt(i + 1))) b.append('٫');
            else b.append(c);
        }
        return b.toString();
    }

    public static String repeat(String s, int n) {
        if (n <= 0) return "";
        StringBuilder b = new StringBuilder(s.length() * n);
        for (int i = 0; i < n; i++) b.append(s);
        return b.toString();
    }

    public static String padEnd(String s, int w) { return s + repeat(" ", w - width(s)); }
    public static String padStart(String s, int w) { return repeat(" ", w - width(s)) + s; }

    /** صيغة الجمع العربية للعدد مع الاسم: ١ صف، ٢ صفان، ٣ صفوف، ١١ صفاً. */
    public static String count(long n, String one, String two, String few, String many) {
        if (n == 1) return one;
        if (n == 2) return two;
        long m = n % 100;
        if (m >= 3 && m <= 10) return n + " " + few;
        if (n == 0) return "0 " + few;
        return n + " " + many;
    }
}
