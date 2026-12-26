# إزالة لغة ألف واستوديو ألف
$dest = Join-Path $env:LOCALAPPDATA "Programs\Alang"
Remove-Item -Force -ErrorAction SilentlyContinue (Join-Path ([Environment]::GetFolderPath("Desktop")) "AStudio.lnk")
Remove-Item -Force -ErrorAction SilentlyContinue (Join-Path ([Environment]::GetFolderPath("Programs")) "AStudio.lnk")
Remove-Item -Recurse -Force -ErrorAction SilentlyContinue "HKCU:\Software\Classes\Alang.Source"
if ((Get-ItemProperty -Path "HKCU:\Software\Classes\.alam" -ErrorAction SilentlyContinue)."(default)" -eq "Alang.Source") {
    Remove-Item -Recurse -Force "HKCU:\Software\Classes\.alam"
}
$userPath = [Environment]::GetEnvironmentVariable("Path", "User")
if ($userPath) {
    $new = ($userPath -split ";" | Where-Object { $_ -and $_ -ne $dest }) -join ";"
    [Environment]::SetEnvironmentVariable("Path", $new, "User")
}
Remove-Item -Recurse -Force -ErrorAction SilentlyContinue $dest
Write-Host "تمت إزالة Alang."
