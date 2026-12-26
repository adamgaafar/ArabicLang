package alef.studio;

import java.awt.Color;

/** ألوان الاستوديو: سمة داكنة وسمة فاتحة. */
final class Theme {
    final String name;
    final boolean dark;
    final Color bg, surface, sidebar, header, editor, gutter, border, borderStrong;
    final Color text, textDim, textFaint, accent, accentHover, accentPress, onAccent;
    final Color kw, query, fn, str, num, comment, err, ok, warn;
    final Color selection, currentLine, errorLine, hover, press;
    final Color tableHead, tableAlt, chip;
    final Color[] chart;

    private Theme(String name, boolean dark, int[] c) {
        this.name = name; this.dark = dark;
        int i = 0;
        bg = new Color(c[i++]); surface = new Color(c[i++]); sidebar = new Color(c[i++]); header = new Color(c[i++]);
        editor = new Color(c[i++]); gutter = new Color(c[i++]); border = new Color(c[i++]); borderStrong = new Color(c[i++]);
        text = new Color(c[i++]); textDim = new Color(c[i++]); textFaint = new Color(c[i++]);
        accent = new Color(c[i++]); accentHover = new Color(c[i++]); accentPress = new Color(c[i++]); onAccent = new Color(c[i++]);
        kw = new Color(c[i++]); query = new Color(c[i++]); fn = new Color(c[i++]); str = new Color(c[i++]); num = new Color(c[i++]);
        comment = new Color(c[i++]); err = new Color(c[i++]); ok = new Color(c[i++]); warn = new Color(c[i++]);
        selection = new Color(c[i++]); currentLine = new Color(c[i++]); errorLine = new Color(c[i++]);
        hover = new Color(c[i++]); press = new Color(c[i++]);
        tableHead = new Color(c[i++]); tableAlt = new Color(c[i++]); chip = new Color(c[i++]);
        chart = new Color[]{accent, new Color(c[i++]), new Color(c[i++]), new Color(c[i++]), new Color(c[i++]), new Color(c[i++])};
    }

    static final Theme DARK = new Theme("داكن", true, new int[]{
            0x0D1117, 0x131A24, 0x10161F, 0x0F151E,      // bg surface sidebar header
            0x0F151E, 0x0F151E, 0x1F2937, 0x2B3648,      // editor gutter border borderStrong
            0xE6EAF2, 0x8B95A7, 0x566074,                // text dim faint
            0x3B82F6, 0x5B9BFF, 0x2563EB, 0xFFFFFF,      // accent hover press onAccent
            0x2DD4BF, 0xC084FC, 0x60A5FA, 0xFBBF24, 0xFB923C, // kw query fn str num
            0x5F6B80, 0xF87171, 0x34D399, 0xFBBF24,      // comment err ok warn
            0x1E3A5F, 0x141D2B, 0x3A1C22,                // selection currentLine errorLine
            0x1B2433, 0x223047,                          // hover press
            0x182131, 0x111925, 0x1A2333,                // tableHead tableAlt chip
            0x2DD4BF, 0xC084FC, 0xFBBF24, 0xFB7185, 0x34D399});

    static final Theme LIGHT = new Theme("فاتح", false, new int[]{
            0xF5F6F8, 0xFFFFFF, 0xF8F9FB, 0xFFFFFF,
            0xFFFFFF, 0xFFFFFF, 0xE5E7EB, 0xD1D5DB,
            0x1F2430, 0x6B7280, 0x9CA3AF,
            0x1E6FD9, 0x2F80ED, 0x185BB5, 0xFFFFFF,
            0x0F766E, 0x7C3AED, 0x1D4ED8, 0xA16207, 0xC2410C,
            0x8A8F98, 0xDC2626, 0x059669, 0xD97706,
            0xD6E6FF, 0xF3F7FF, 0xFDE8E8,
            0xF0F2F5, 0xE4E8EE,
            0xF3F4F6, 0xFAFBFC, 0xEEF2F7,
            0x0D9488, 0x8B5CF6, 0xF59E0B, 0xF43F5E, 0x10B981});

    static Theme current = DARK;

    static Color mix(Color a, Color b, double t) {
        return new Color((int) (a.getRed() + (b.getRed() - a.getRed()) * t),
                (int) (a.getGreen() + (b.getGreen() - a.getGreen()) * t),
                (int) (a.getBlue() + (b.getBlue() - a.getBlue()) * t));
    }

    static Color alpha(Color c, int a) { return new Color(c.getRed(), c.getGreen(), c.getBlue(), a); }
}
