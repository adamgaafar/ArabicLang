// مشغّل ألف لويندوز: يجد جافا ويشغّل alang.jar
// يُبنى مرتين: AStudio.exe (نافذة) و alang.exe (طرفية)
using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.IO;
using System.Runtime.InteropServices;
using System.Text;

static class Launcher
{
    [DllImport("kernel32.dll")] static extern bool SetConsoleOutputCP(uint cp);
    [DllImport("kernel32.dll")] static extern bool SetConsoleCP(uint cp);

    static string Quote(string a)
    {
        if (a.Length > 0 && a.IndexOfAny(new char[] { ' ', '\t', '"' }) < 0) return a;
        return "\"" + a.Replace("\\\"", "\\\\\"").Replace("\"", "\\\"") + "\"";
    }

    static string FindJar(string dir)
    {
        string[] c = { Path.Combine(dir, "alang.jar"), Path.Combine(dir, "dist", "alang.jar"), Path.Combine(Path.Combine(dir, ".."), "dist", "alang.jar") };
        foreach (string p in c) if (File.Exists(p)) return Path.GetFullPath(p);
        return null;
    }

    static void AddJdks(List<string> list, string root, string exe)
    {
        try
        {
            if (!Directory.Exists(root)) return;
            string[] dirs = Directory.GetDirectories(root);
            Array.Sort(dirs);
            Array.Reverse(dirs);
            foreach (string d in dirs) list.Add(Path.Combine(d, "bin", exe));
        }
        catch { }
    }

    static string FindJava(string dir, bool gui)
    {
        string exe = gui ? "javaw.exe" : "java.exe";
        List<string> c = new List<string>();
        c.Add(Path.Combine(dir, "runtime", "bin", exe));
        string env = Environment.GetEnvironmentVariable("ALANG_JAVA");
        if (!string.IsNullOrEmpty(env)) c.Add(Path.Combine(env, "bin", exe));
        env = Environment.GetEnvironmentVariable("JAVA_HOME");
        if (!string.IsNullOrEmpty(env)) c.Add(Path.Combine(env, "bin", exe));
        string pf = Environment.GetFolderPath(Environment.SpecialFolder.ProgramFiles);
        string local = Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData);
        AddJdks(c, Path.Combine(pf, "Eclipse Adoptium"), exe);
        AddJdks(c, Path.Combine(pf, "Microsoft"), exe);
        AddJdks(c, Path.Combine(pf, "Java"), exe);
        AddJdks(c, Path.Combine(pf, "Zulu"), exe);
        AddJdks(c, Path.Combine(pf, "Amazon Corretto"), exe);
        c.Add(Path.Combine(local, "Programs", "IntelliJ IDEA", "jbr", "bin", exe));
        c.Add(Path.Combine(local, "Programs", "Android Studio", "jbr", "bin", exe));
        c.Add(Path.Combine(pf, "Android", "Android Studio", "jbr", "bin", exe));
        foreach (string p in c) if (File.Exists(p)) return p;
        string path = Environment.GetEnvironmentVariable("PATH") ?? "";
        foreach (string d in path.Split(';'))
        {
            try { string p = Path.Combine(d.Trim('"'), exe); if (File.Exists(p)) return p; } catch { }
        }
        return null;
    }

    static int Fail(bool gui, string msg)
    {
        if (gui) System.Windows.Forms.MessageBox.Show(msg, "Alang", System.Windows.Forms.MessageBoxButtons.OK, System.Windows.Forms.MessageBoxIcon.Error,
            System.Windows.Forms.MessageBoxDefaultButton.Button1, System.Windows.Forms.MessageBoxOptions.RtlReading | System.Windows.Forms.MessageBoxOptions.RightAlign);
        else Console.Error.WriteLine(msg);
        return 1;
    }

    [STAThread]
    static int Main(string[] args)
    {
#if GUI
        bool gui = true;
#else
        bool gui = false;
        SetConsoleOutputCP(65001);
        SetConsoleCP(65001);
#endif
        string dir = AppDomain.CurrentDomain.BaseDirectory;
        string jar = FindJar(dir);
        if (jar == null) return Fail(gui, "لم أجد الملف alang.jar بجوار البرنامج.\n" + dir);
        string java = FindJava(dir, gui);
        if (java == null) return Fail(gui, "لغة ألف تحتاج Java 8 أو أحدث.\nحمّلها مجاناً من: https://adoptium.net\n\nAlang needs Java 8+ (https://adoptium.net)");

        StringBuilder sb = new StringBuilder();
        sb.Append("-Dfile.encoding=UTF-8 -Dsun.stdout.encoding=UTF-8 -Dsun.stderr.encoding=UTF-8 ");
        sb.Append("-jar ").Append(Quote(jar));
        if (gui) sb.Append(" --studio");
        List<string> all = new List<string>();
        if (gui) all.Add("--studio");
        all.AddRange(args);
        List<string> enc = new List<string>();
        foreach (string a in all) enc.Add(Convert.ToBase64String(Encoding.UTF8.GetBytes(a)));
        foreach (string a in args) sb.Append(' ').Append(Quote(a));

        ProcessStartInfo psi = new ProcessStartInfo(java, sb.ToString());
        psi.UseShellExecute = false;
        // جافا تقرأ سطر الأوامر بترميز النظام فتضيع الحروف العربية؛ نرسلها هنا بأمان
        psi.EnvironmentVariables["ALANG_ARGV"] = string.Join(" ", enc.ToArray());
        psi.WorkingDirectory = Environment.CurrentDirectory;
        try
        {
            Process p = Process.Start(psi);
            if (gui) return 0;
            p.WaitForExit();
            return p.ExitCode;
        }
        catch (Exception e) { return Fail(gui, "تعذّر تشغيل جافا: " + e.Message); }
    }
}
