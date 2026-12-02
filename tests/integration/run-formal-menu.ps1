param(
    [Parameter(Mandatory=$true)][string]$ProjectRoot,
    [Parameter(Mandatory=$true)][string]$ConfigPath,
    [Parameter(Mandatory=$true)][string]$DriverJar
)
$ErrorActionPreference='Stop'
[Console]::OutputEncoding=[Text.UTF8Encoding]::new($false)
$OutputEncoding=[Console]::OutputEncoding
$ProjectRoot=(Resolve-Path -LiteralPath $ProjectRoot).Path
$ConfigPath=(Resolve-Path -LiteralPath $ConfigPath).Path
$DriverJar=(Resolve-Path -LiteralPath $DriverJar).Path
$build=Join-Path $PSScriptRoot 'build'
New-Item -ItemType Directory -Force $build | Out-Null
$sources=@(Get-ChildItem (Join-Path $ProjectRoot 'app/src/main/java') -Recurse -Filter '*.java' | ForEach-Object FullName)
$sources+=Join-Path $PSScriptRoot 'FormalMenuAcceptance.java'
& javac --release 17 -encoding UTF-8 -d $build @sources
if($LASTEXITCODE -ne 0){throw 'Compilation failed'}
$evidence=Join-Path $PSScriptRoot '../../evidence/integration'
New-Item -ItemType Directory -Force $evidence | Out-Null
$log=Join-Path $evidence ('formal-menu-'+(Get-Date -Format 'yyyyMMdd-HHmmss')+'.log')
& java '-Dfile.encoding=UTF-8' '-Dstdout.encoding=UTF-8' '-Dstderr.encoding=UTF-8' "-Ddb.config=$ConfigPath" -cp "$build;$DriverJar" FormalMenuAcceptance 2>&1 | Tee-Object -FilePath $log
if($LASTEXITCODE -ne 0){throw "Acceptance incomplete; see $log"}
Write-Output "Evidence: $log"
