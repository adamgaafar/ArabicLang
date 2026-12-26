# تثبيت لغة ألف واستوديو ألف على ويندوز (للمستخدم الحالي فقط، بدون صلاحيات مدير)
# Install Alef + AStudio for the current user (no admin needed)
#   powershell -ExecutionPolicy Bypass -File windows\install.ps1

$ErrorActionPreference = "Stop"
$src  = Split-Path -Parent (Split-Path -Parent $MyInvocation.MyCommand.Path)
$dest = Join-Path $env:LOCALAPPDATA "Programs\Alef"

# إزالة الإصدار القديم (باسم Alang) إن وُجد
$old = Join-Path $env:LOCALAPPDATA "Programs\Alang"
if (Test-Path $old) {
    Remove-Item -Recurse -Force -ErrorAction SilentlyContinue $old
    Remove-Item -Recurse -Force -ErrorAction SilentlyContinue "HKCU:\Software\Classes\Alang.Source"
    $p = [Environment]::GetEnvironmentVariable("Path", "User")
    if ($p) { [Environment]::SetEnvironmentVariable("Path", (($p -split ";" | Where-Object { $_ -and $_ -ne $old }) -join ";"), "User") }
    Write-Host "أُزيل الإصدار القديم Alang"
}

Write-Host "تثبيت Alef في: $dest"
New-Item -ItemType Directory -Force -Path $dest | Out-Null
Copy-Item -Force (Join-Path $src "dist\alef.jar") $dest
Copy-Item -Force (Join-Path $src "AStudio.exe") $dest
Copy-Item -Force (Join-Path $src "alef.exe") $dest
Copy-Item -Force (Join-Path $src "windows\astudio.ico") $dest
Copy-Item -Force (Join-Path $src "README.md") $dest
$ex = Join-Path $dest "examples"
if (Test-Path $ex) { Remove-Item -Recurse -Force $ex }
Copy-Item -Recurse -Force (Join-Path $src "examples") $ex
Get-ChildItem $ex -Directory -Filter output -ErrorAction SilentlyContinue | Remove-Item -Recurse -Force

# اختصارات: سطح المكتب وقائمة ابدأ
$shell = New-Object -ComObject WScript.Shell
$targets = @(
    (Join-Path ([Environment]::GetFolderPath("Desktop")) "AStudio.lnk"),
    (Join-Path ([Environment]::GetFolderPath("Programs")) "AStudio.lnk")
)
foreach ($lnkPath in $targets) {
    $lnk = $shell.CreateShortcut($lnkPath)
    $lnk.TargetPath = Join-Path $dest "AStudio.exe"
    $lnk.WorkingDirectory = $ex
    $lnk.IconLocation = (Join-Path $dest "AStudio.exe") + ",0"
    $lnk.Description = "AStudio - استوديو ألف: محرر لغة ألف من اليمين لليسار"
    $lnk.Save()
}

# ربط ملفات .alef بالاستوديو (فتح بنقرة مزدوجة) + أمر «تشغيل» في القائمة
$classes = "HKCU:\Software\Classes"
foreach ($ext in @(".alef", ".alam")) {
    New-Item -Force -Path "$classes\$ext" | Out-Null
    Set-ItemProperty -Path "$classes\$ext" -Name "(default)" -Value "Alef.Source"
}
New-Item -Force -Path "$classes\Alef.Source" | Out-Null
Set-ItemProperty -Path "$classes\Alef.Source" -Name "(default)" -Value "برنامج ألف (Alef)"
New-Item -Force -Path "$classes\Alef.Source\DefaultIcon" | Out-Null
Set-ItemProperty -Path "$classes\Alef.Source\DefaultIcon" -Name "(default)" -Value ((Join-Path $dest "AStudio.exe") + ",0")
New-Item -Force -Path "$classes\Alef.Source\shell\open\command" | Out-Null
Set-ItemProperty -Path "$classes\Alef.Source\shell\open" -Name "(default)" -Value "فتح في استوديو ألف"
Set-ItemProperty -Path "$classes\Alef.Source\shell\open\command" -Name "(default)" -Value ('"' + (Join-Path $dest "AStudio.exe") + '" "%1"')
New-Item -Force -Path "$classes\Alef.Source\shell\run\command" | Out-Null
Set-ItemProperty -Path "$classes\Alef.Source\shell\run" -Name "(default)" -Value "تشغيل بلغة ألف"
Set-ItemProperty -Path "$classes\Alef.Source\shell\run\command" -Name "(default)" -Value ('cmd.exe /k ""' + (Join-Path $dest "alef.exe") + '" "%1""')

# إضافة alef إلى PATH للمستخدم
$userPath = [Environment]::GetEnvironmentVariable("Path", "User")
if (-not $userPath) { $userPath = "" }
if (($userPath -split ";") -notcontains $dest) {
    [Environment]::SetEnvironmentVariable("Path", ($userPath.TrimEnd(";") + ";" + $dest).TrimStart(";"), "User")
    Write-Host "أُضيف $dest إلى PATH (افتح طرفية جديدة لاستخدام الأمر alef)"
}

# إبلاغ ويندوز بتغيير ارتباط الملفات
Add-Type -Namespace Win32 -Name Shell -MemberDefinition '[DllImport("shell32.dll")] public static extern void SHChangeNotify(int e, int f, IntPtr a, IntPtr b);'
[Win32.Shell]::SHChangeNotify(0x08000000, 0, [IntPtr]::Zero, [IntPtr]::Zero)

Write-Host "تم التثبيت بنجاح. افتح AStudio من سطح المكتب أو قائمة ابدأ."
