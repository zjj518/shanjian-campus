param([switch]$Test)
$ErrorActionPreference = 'Stop'
Set-Location -LiteralPath $PSScriptRoot
# Resolve the JDK selected on PATH, avoiding invisible characters in JAVA_HOME.
$java = Get-Command java -ErrorAction Stop
$settings = & $java.Source -XshowSettings:properties -version 2>&1
$line = $settings | Select-String 'java.home\s*=' | Select-Object -First 1
if (-not $line) { throw 'Cannot locate Java. Install JDK 17 or later first.' }
$env:JAVA_HOME = (($line.ToString() -split '=',2)[1]).Trim()
if (-not (Test-Path -LiteralPath (Join-Path $env:JAVA_HOME 'bin\javac.exe'))) {
    throw 'A full JDK is required, not only a JRE.'
}
if ($Test) { & .\mvnw.cmd --batch-mode verify }
else { & .\mvnw.cmd spring-boot:run }
exit $LASTEXITCODE
