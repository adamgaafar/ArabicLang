package alang;

/** وحدة لغوية واحدة ينتجها المحلل اللفظي. */
public final class Token {
    public enum Type { NUM, STR, IDENT, KW, OP, EOF }

    public final Type type;
    /** النص الأصلي للمعرّفات، أو الصيغة القياسية للكلمات المحجوزة والرموز. */
    public final String text;
    /** الصيغة الموحّدة (بدون همزات وتشكيل) للمقارنة بالكلمات السياقية. */
    public final String norm;
    /** قيمة الرقم، أو أجزاء النص (String أو Lexer.Part). */
    public final Object value;
    public final int line, col, start, end;
    /** هل يسبق هذه الوحدة سطر جديد؟ */
    public final boolean nl;

    public Token(Type type, String text, Object value, int line, int col, int start, int end, boolean nl) {
        this.type = type;
        this.text = text;
        this.norm = type == Type.IDENT ? Text.norm(text) : text;
        this.value = value;
        this.line = line;
        this.col = col;
        this.start = start;
        this.end = end;
        this.nl = nl;
    }

    public boolean is(Type t, String s) { return type == t && text.equals(s); }
    public boolean op(String s) { return type == Type.OP && text.equals(s); }
    public boolean kw(String s) { return type == Type.KW && text.equals(s); }
    /** كلمة سياقية: معرّف عادي له معنى خاص في موضع معيّن. */
    public boolean word(String normalized) { return type == Type.IDENT && norm.equals(normalized); }

    public String describe() {
        switch (type) {
            case EOF: return "نهاية الملف";
            case STR: return "نص";
            case NUM: return "الرقم " + text;
            default: return "\"" + text + "\"";
        }
    }

    @Override public String toString() { return type + "(" + text + ")@" + line + ":" + col; }
}
