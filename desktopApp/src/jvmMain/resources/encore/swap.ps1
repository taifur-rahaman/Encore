# Started by Encore just before it closes. Puts the prepared version in place and opens it.
param([Parameter(Mandatory)][string]$Root, [Parameter(Mandatory)][string]$Staged)
$ErrorActionPreference = 'Stop'
$old = "$Root.old"
$exe = Join-Path $Root 'Encore.exe'
# The launcher marks its children with this; inherited, it would confuse the next start.
Remove-Item Env:_JPACKAGE_LAUNCHER -ErrorAction SilentlyContinue

function Get-Running { @(Get-Process Encore -ErrorAction SilentlyContinue | Where-Object { $_.Path -and $_.Path.StartsWith("$Root\", 'OrdinalIgnoreCase') }) }
function Move-Folder($from, $to) {
    # A virus scanner may hold a file for a moment.
    for ($try = 1; ; $try++) {
        try { [IO.Directory]::Move($from, $to); return } catch { if ($try -ge 20) { throw }; Start-Sleep -Milliseconds 500 }
    }
}
function Start-Encore { Start-Process -FilePath $exe -WorkingDirectory $Root -PassThru }

"$(Get-Date -Format s) waiting for Encore to close"
$deadline = (Get-Date).AddSeconds(60)
while ((Get-Running).Count) {
    if ((Get-Date) -gt $deadline) { "closing took too long, ending it"; Get-Running | Stop-Process -Force; Start-Sleep 2; break }
    Start-Sleep -Milliseconds 300
}
if (-not (Test-Path (Join-Path $Staged 'Encore\Encore.exe'))) { "no new version found"; [void](Start-Encore); exit 1 }
if (Test-Path $old) { Remove-Item $old -Recurse -Force }
Move-Folder $Root $old
try {
    Move-Folder (Join-Path $Staged 'Encore') $Root
    Remove-Item $Staged -Recurse -Force -ErrorAction SilentlyContinue
    $new = Start-Encore
    # A version that cannot start ends within seconds.
    if ($new.WaitForExit(20000) -and $new.ExitCode -ne 0) { throw "the new version stopped with code $($new.ExitCode)" }
    "$(Get-Date -Format s) updated"
} catch {
    "going back: $($_.Exception.Message)"
    Get-Running | Stop-Process -Force
    Start-Sleep 1
    if (Test-Path $Root) { Move-Folder $Root "$Root.failed-$(Get-Date -Format yyyyMMddHHmmss)" }
    Move-Folder $old $Root
    [void](Start-Encore)
    exit 1
}
