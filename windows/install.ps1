# تثبيت لغة ألف واستوديو ألف على ويندوز (للمستخدم الحالي فقط، بدون صلاحيات مدير)
# Install Alang + AStudio for the current user (no admin needed)
#   powershell -ExecutionPolicy Bypass -File windows\install.ps1

$ErrorActionPreference = "Stop"
$src  = Split-Path -Parent (Split-Path -Parent $MyInvocation.MyCommand.Path)
$dest = Join-Path $env:LOCALAPPDATA "Programs\Alang"

Write-Host "تثبيت Alang في: $dest"
New-Item -ItemType Directory -Force -Path $dest | Out-Null
Copy-Item -Force (Join-Path $src "dist\alang.jar") $dest
Copy-Item -Force (Join-Path $src "AStudio.exe") $dest
Copy-Item -Force (Join-Path $src "alang.exe") $dest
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

# ربط ملفات .alam بالاستوديو (فتح بنقرة مزدوجة) + أمر «تشغيل» في القائمة
$classes = "HKCU:\Software\Classes"
New-Item -Force -Path "$classes\.alam" | Out-Null
Set-ItemProperty -Path "$classes\.alam" -Name "(default)" -Value "Alang.Source"
New-Item -Force -Path "$classes\Alang.Source" | Out-Null
Set-ItemProperty -Path "$classes\Alang.Source" -Name "(default)" -Value "برنامج ألف (Alang)"
New-Item -Force -Path "$classes\Alang.Source\DefaultIcon" | Out-Null
Set-ItemProperty -Path "$classes\Alang.Source\DefaultIcon" -Name "(default)" -Value ((Join-Path $dest "AStudio.exe") + ",0")
New-Item -Force -Path "$classes\Alang.Source\shell\open\command" | Out-Null
Set-ItemProperty -Path "$classes\Alang.Source\shell\open" -Name "(default)" -Value "فتح في استوديو ألف"
Set-ItemProperty -Path "$classes\Alang.Source\shell\open\command" -Name "(default)" -Value ('"' + (Join-Path $dest "AStudio.exe") + '" "%1"')
New-Item -Force -Path "$classes\Alang.Source\shell\run\command" | Out-Null
Set-ItemProperty -Path "$classes\Alang.Source\shell\run" -Name "(default)" -Value "تشغيل بلغة ألف"
Set-ItemProperty -Path "$classes\Alang.Source\shell\run\command" -Name "(default)" -Value ('cmd.exe /k ""' + (Join-Path $dest "alang.exe") + '" "%1""')

# إضافة alang إلى PATH للمستخدم
$userPath = [Environment]::GetEnvironmentVariable("Path", "User")
if (-not $userPath) { $userPath = "" }
if (($userPath -split ";") -notcontains $dest) {
    [Environment]::SetEnvironmentVariable("Path", ($userPath.TrimEnd(";") + ";" + $dest).TrimStart(";"), "User")
    Write-Host "أُضيف $dest إلى PATH (افتح طرفية جديدة لاستخدام الأمر alang)"
}

# إبلاغ ويندوز بتغيير ارتباط الملفات
Add-Type -Namespace Win32 -Name Shell -MemberDefinition '[DllImport("shell32.dll")] public static extern void SHChangeNotify(int e, int f, IntPtr a, IntPtr b);'
[Win32.Shell]::SHChangeNotify(0x08000000, 0, [IntPtr]::Zero, [IntPtr]::Zero)

Write-Host "تم التثبيت بنجاح. افتح AStudio من سطح المكتب أو قائمة ابدأ."
