<h1>
  <img src="assets/icon.png" width="64" align="left">
  Alang (ألف): the Arabic data language
  <br>
</h1>

**Alang** is a programming language written **entirely in Arabic and right to left**. It is built for one job: **working with data and tables**. Read a CSV or JSON file, filter, group, join, compute, and export a report, in a few readable Arabic lines. Think *SQL + Excel formulas + a small scripting language*, natively Arabic.

It ships with **AStudio (استوديو ألف)**, a right-to-left editor where your query results appear as real tables and charts.

[![ko-fi](https://ko-fi.com/img/githubbutton_sm.svg)](https://ko-fi.com/J3J01X6KA9)
[![Discord](https://img.shields.io/badge/Join%20Discord-5865F2?logo=discord&logoColor=white)](https://discord.gg/jS2QXu4dF)

<p align="center">
  <img src="assets/studio-welcome.png" width="90%">
</p>

<div dir="rtl">

## ما هي ألف؟

لغة برمجة عربية بالكامل، تُكتب وتُقرأ **من اليمين إلى اليسار**، ومتخصصة في **البيانات والجداول**:
اقرأ ملف Excel/CSV، صفِّ الصفوف، جمّعها، اربط الجداول، واحسب، ثم صدّر تقريراً جاهزاً، بجُمل عربية واضحة.

```
الطلاب = اقرأ_csv("data/students.csv")

اختر الفصل، عدد() باسم الطلاب، متوسط(الرياضيات) باسم المعدل
من الطلاب
حيث المدينة == "القاهرة"
جمع حسب الفصل
رتب حسب المعدل تنازليا
```

```
┌────────┬────────┬────────┐
│ الفصل  │ الطلاب │ المعدل │
├────────┼────────┼────────┤
│ الثالث │      2 │   78.5 │
│ الأول  │      2 │   77.5 │
│ الثاني │      2 │   63.5 │
└────────┴────────┴────────┘
3 صفوف
```

**لمن هذه اللغة؟** المعلمون (درجات الطلاب)، أصحاب المحلات (المبيعات والمخزون)، المحاسبون، الموارد البشرية،
الجمعيات والجهات الحكومية، العيادات، وطلاب الجامعات. أي شخص لديه جدول بيانات ويريد إجابات منه.

</div>

---

## Install on Windows

1. Install **Java 8 or newer** if you don't have it (free: <https://adoptium.net>).
2. Download this repository (green **Code** button → *Download ZIP*) and extract it.
3. Double-click **`install.bat`**.

That's it. You get:

- **AStudio** on your desktop and in the Start menu
- `.alam` files open in AStudio on double-click (right-click → *تشغيل بلغة ألف* runs them)
- the `alang` command in any new terminal

No admin rights needed. To remove everything, run `windows\uninstall.ps1`.

You can also run it without installing: double-click **`AStudio.exe`**, or use `alang.exe file.alam`.
On macOS or Linux: `./astudio.sh` or `./alang.sh file.alam` (needs Java 8+).

---

<div dir="rtl">

## دليل اللغة

### الأساسيات

```
الاسم = "سارة"                   # لا تحتاج «عرف»، والمتغير على اليمين
عرف العمر = ٢٠                   # «عرف» ما زالت تعمل
ثابت الضريبة = ٠٫١٤              # أرقام عربية وفاصلة عشرية عربية
اطبع("مرحباً {الاسم}، عمرك {العمر}")  # إدراج قيم داخل النص
اطبع «علامات تنصيص عربية»
```

| | |
|---|---|
| القيم | `صح` `خطأ` `فارغ` ، أرقام ، نصوص ، قوائم `[1، 2]` ، قواميس `{"أ": 1}` ، جداول |
| الحساب | `+ - * / % ^` أو `× ÷ ٪` |
| المقارنة | `== != < > <= >=` ، `بين 1 و 10` ، `في [..]` ، `يشبه "أح%"` |
| المنطق | `و` `او` `ليس` |
| الشرط | `اذا … { } وإلا اذا … { } وإلا { }` ، `شرط ? أ : ب` |
| الحلقات | `طالما` ، `لكل س في …` ، `لكل م، ق في قاموس` ، `كرر 3 مرات` ، `توقف` ، `استمر` |
| الدوال | `دالة اسم(أ، ب = 1) { ارجع أ + ب }` ، `س => س * 2` |
| الأخطاء | `حاول { } امسك خ { } أخيرا { }` ، `ارم "رسالة"` ، `تأكد(شرط، "رسالة")` |
| الملفات | `استورد "ملف.alam"` |

الأقواس تعمل بالاتجاهين: `{ … }` أو `} … {` كما تظهر في المحررات من اليمين لليسار.
الفاصلة العربية `،` والفاصلة المنقوطة `؛` مقبولتان، والهمزات والتشكيل لا تهم في الكلمات المحجوزة وأسماء الأعمدة: `اختر` = `إختر`.

### الاستعلامات (مثل SQL)

```
اختر [مميز] أعمدة | *
من جدول [باسم ج]
[اربط [يسار] جدول2 [باسم ج2] على شرط]
[حيث شرط]
[جمع حسب أعمدة]
[بشرط شرط_على_المجموعة]
[رتب حسب عمود [تصاعديا|تنازليا]، …]
[حد عدد] [تخطى عدد]
```

الدوال التجميعية: `عدد()` `مجموع` `متوسط` `أكبر` `أصغر` `عدد_مميز` `وسيط` `انحراف` `تجميع` `أول` `آخر`.
القيمة الفارغة تُعامل كما في SQL: تُتجاهل في التجميع، والحساب معها يعطي `فارغ`.

نتيجة `اختر` جدول يمكن حفظه في متغير، والاستعلام منه مرة أخرى، والمرور عليه بـ `لكل`:

```
الناجحون = اختر الاسم، الدرجة من الطلاب حيث الدرجة >= 50
لكل ص في الناجحون { اطبع(ص.الاسم، ص.الدرجة) }
```

### تعديل الجداول

```
أنشئ جدول الموظفين (الاسم، القسم، الراتب)
أضف إلى الموظفين ["كريم"، "التقنية"، ١٢٠٠٠]
أضف إلى الموظفين {"الاسم": "سلمى"، "القسم": "المبيعات"، "الراتب": ٨٠٠٠}
حدث الموظفين اجعل الراتب = الراتب * ١٫١ حيث القسم == "التقنية"
احذف من الموظفين حيث الراتب < ٧٥٠٠
```

### الملفات والتقارير

| الدالة | العمل |
|---|---|
| `اقرأ_csv(مسار)` | يقرأ CSV (يكتشف `,` `;` `،` والتاب، ويحوّل الأرقام العربية تلقائياً) |
| `احفظ_csv(جدول، مسار)` | يحفظ CSV يفتحه Excel بالعربية مباشرة |
| `اقرأ_json` / `احفظ_json` | JSON |
| `صدر_html(جدول، مسار، عنوان)` | تقرير HTML من اليمين لليسار جاهز للطباعة |
| `ارسم(جدول، عمود_التسمية، عمود_القيمة)` | رسم بياني بالأعمدة |
| `اعرض(جدول)` | يعرض الجدول |

وأكثر من ٨٠ دالة جاهزة للنصوص والقوائم والتواريخ والرياضيات. اكتب `مساعدة()` لعرضها كلها، أو افتح «مرجع الدوال» في الاستوديو.
أدوات خاصة بالعربية: `أزل_التشكيل`، `وحد` (أحمد = احمد = إحمد)، `كلمات`، `أرقام_عربية`.

</div>

---

## Examples

All in [`examples/`](examples), using the sample data in [`examples/data/`](examples/data):

| File | What it shows |
|---|---|
| [`hello.alam`](examples/hello.alam) | language basics |
| [`students.alam`](examples/students.alam) | student grades: averages, top students, per-class summary, chart, HTML report |
| [`sales.alam`](examples/sales.alam) | shop sales: monthly revenue, join with products, best sellers, low stock alert |
| [`employees.alam`](examples/employees.alam) | create / insert / update / delete, export JSON |
| [`text.alam`](examples/text.alam) | Arabic text tools, word frequency |

<p align="center"><img src="assets/studio-tables.png" width="90%"></p>

## Command line

```
alang                      interactive REPL (ألف>)
alang file.alam [args]     run a program
alang --studio [file]      open AStudio
alang -e "اطبع(1 + 1)"     run a snippet
alang --check file.alam    check syntax only
alang --test tests         run the test suite
```

## Build from source

No dependencies: a hand-written lexer, parser and interpreter in plain Java. Build with any JDK 9+; the result runs on Java 8+.

```
build.bat                  # Windows (uses JAVA_HOME or javac on PATH)
./build.sh                 # bash
mvn package                # Maven also works
java -jar dist/alang.jar --test tests
```

Source layout: `src/main/java/alang/` has `Lexer`, `Parser`, `Node` (AST and evaluation), `Query` (the query engine), `Builtins`, `Data` (CSV/JSON) and `Format` (tables, charts, HTML). `studio/Studio.java` is AStudio. `windows/` holds the launcher source and the installer.

## History

Alang started as an ANTLR-based experiment with `عرف`, `اطبع`, `اذا` and `طالما`. Version 2.0 is a full rewrite that keeps those programs working (see [`examples/test.alam`](examples/test.alam) and [`examples/legacy_main.alam`](examples/legacy_main.alam)). Screenshots of the first version are in [`docs/v1`](docs/v1).

## 💬 Community

Join the ArabicLang community on Discord: 👉 https://discord.gg/jS2QXu4dF

Ask questions, share ideas, and help shape the future of Arabic programming 🚀

# Author

**Adam Gaafar**

Computer Engineering Student
Software Engineer

###### Made with ❤️
