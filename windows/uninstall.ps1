# إزالة لغة ألف واستوديو ألف
$dest = Join-Path $env:LOCALAPPDATA "Programs\Alef"
Remove-Item -Force -ErrorAction SilentlyContinue (Join-Path ([Environment]::GetFolderPath("Desktop")) "AStudio.lnk")
Remove-Item -Force -ErrorAction SilentlyContinue (Join-Path ([Environment]::GetFolderPath("Programs")) "AStudio.lnk")
Remove-Item -Recurse -Force -ErrorAction SilentlyContinue "HKCU:\Software\Classes\Alef.Source"
foreach ($ext in @(".alef", ".alam")) {
    if ((Get-ItemProperty -Path "HKCU:\Software\Classes\$ext" -ErrorAction SilentlyContinue)."(default)" -eq "Alef.Source") {
        Remove-Item -Recurse -Force "HKCU:\Software\Classes\$ext"
    }
}
$userPath = [Environment]::GetEnvironmentVariable("Path", "User")
if ($userPath) {
    $new = ($userPath -split ";" | Where-Object { $_ -and $_ -ne $dest }) -join ";"
    [Environment]::SetEnvironmentVariable("Path", $new, "User")
}
Remove-Item -Recurse -Force -ErrorAction SilentlyContinue $dest
Write-Host "تمت إزالة Alef."
