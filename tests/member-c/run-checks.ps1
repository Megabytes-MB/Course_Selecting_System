param(
    [Parameter(Mandatory = $true)][string]$ConfigPath,
    [string]$DriverJar,
    [string]$JavaHome = $env:JAVA_HOME
)
$ErrorActionPreference = 'Stop'
$root = (Resolve-Path (Join-Path $PSScriptRoot '../..')).Path
$config = (Resolve-Path -LiteralPath $ConfigPath).Path
$build = Join-Path $PSScriptRoot 'build'
$utf8 = [System.Text.UTF8Encoding]::new($false)
[Console]::OutputEncoding = $utf8
$OutputEncoding = $utf8
if ($JavaHome) {
    $javac = Join-Path $JavaHome 'bin/javac.exe'
    $java = Join-Path $JavaHome 'bin/java.exe'
} else {
    $javac = 'javac'
    $java = 'java'
}
if (-not $DriverJar) {
    $candidates = @(
        (Join-Path $root 'app/target/dependency/mysql-connector-j-9.7.0.jar'),
        (Join-Path $env:USERPROFILE '.m2/repository/com/mysql/mysql-connector-j/9.7.0/mysql-connector-j-9.7.0.jar')
    )
    $DriverJar = $candidates | Where-Object { Test-Path -LiteralPath $_ } | Select-Object -First 1
    if (-not $DriverJar) { throw 'Build app/pom.xml with Maven first, or provide -DriverJar.' }
}
$driver = (Resolve-Path -LiteralPath $DriverJar).Path
New-Item -ItemType Directory -Path $build -Force | Out-Null
$sources = @(Get-ChildItem (Join-Path $root 'app/src/main/java') -Recurse -Filter '*.java' | ForEach-Object FullName)
$sources += (Join-Path $PSScriptRoot 'ModuleChecks.java')
& $javac --release 17 -encoding UTF-8 -d $build @sources
if ($LASTEXITCODE -ne 0) { throw 'Compilation failed.' }
& $java '-Dfile.encoding=UTF-8' '-Dstdout.encoding=UTF-8' '-Dstderr.encoding=UTF-8' "-Ddb.config=$config" -cp "$build;$driver" edu.project.teaching.checks.ModuleChecks $root
if ($LASTEXITCODE -ne 0) { throw 'Member C checks failed.' }
