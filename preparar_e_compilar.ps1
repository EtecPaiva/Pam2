$ErrorActionPreference = 'Stop'
$Project = $PSScriptRoot
$Version = '8.9'
$ToolsDir = Join-Path $Project '.tools'
$GradleHome = Join-Path $ToolsDir "gradle-$Version"
$Zip = Join-Path $ToolsDir "gradle-$Version-bin.zip"

New-Item -ItemType Directory -Force -Path $ToolsDir | Out-Null

if (-not (Test-Path (Join-Path $GradleHome 'bin/gradle.bat'))) {
    Write-Host "Baixando Gradle $Version..."
    Invoke-WebRequest "https://services.gradle.org/distributions/gradle-$Version-bin.zip" -OutFile $Zip
    Expand-Archive -Path $Zip -DestinationPath $ToolsDir -Force
}

$Sdk = $env:ANDROID_HOME
if (-not $Sdk) { $Sdk = $env:ANDROID_SDK_ROOT }
if (-not $Sdk) { $Sdk = Join-Path $env:LOCALAPPDATA 'Android/Sdk' }
if (-not (Test-Path $Sdk)) {
    throw "Android SDK nao encontrado. Instale Android Studio + Android SDK Platform 35 e configure ANDROID_HOME."
}
$env:ANDROID_HOME = $Sdk
$env:ANDROID_SDK_ROOT = $Sdk
$SdkEscaped = $Sdk.Replace('\','\\')
Set-Content -Path (Join-Path $Project 'local.properties') -Value "sdk.dir=$SdkEscaped" -Encoding ASCII

if (-not $env:JAVA_HOME) {
    $PossibleJbr = Join-Path $env:ProgramFiles 'Android/Android Studio/jbr'
    if (Test-Path (Join-Path $PossibleJbr 'bin/java.exe')) { $env:JAVA_HOME = $PossibleJbr }
}
$JavaExe = $null
if ($env:JAVA_HOME) {
    $JavaExe = Join-Path $env:JAVA_HOME 'bin/java.exe'
} else {
    $JavaCommand = Get-Command java -ErrorAction SilentlyContinue
    if ($JavaCommand) { $JavaExe = $JavaCommand.Source }
}
if (-not $JavaExe -or -not (Test-Path $JavaExe)) {
    throw "Java 17 nao encontrado. Instale o Android Studio ou configure JAVA_HOME para um JDK 17."
}
$JavaVersionText = (& $JavaExe -version 2>&1 | Out-String)
if ($JavaVersionText -notmatch 'version "17') {
    throw "Este projeto precisa de Java 17. Versao encontrada: $JavaVersionText"
}

$SdkManager = Join-Path $Sdk 'cmdline-tools/latest/bin/sdkmanager.bat'
if (Test-Path $SdkManager) {
    Write-Host 'Verificando Android SDK Platform 35...'
    & $SdkManager 'platforms;android-35' 'build-tools;35.0.0'
    if ($LASTEXITCODE -ne 0) { throw 'Falha ao instalar componentes do Android SDK.' }
}

$Gradle = Join-Path $GradleHome 'bin/gradle.bat'
Push-Location $Project
try {
    Write-Host 'Criando Gradle Wrapper...'
    & $Gradle wrapper --gradle-version $Version
    if ($LASTEXITCODE -ne 0) { throw 'Falha ao criar o Gradle Wrapper.' }

    Write-Host 'Compilando APK de depuracao...'
    & (Join-Path $Project 'gradlew.bat') --no-daemon assembleDebug
    if ($LASTEXITCODE -ne 0) { throw 'Falha na compilacao do APK.' }
}
finally {
    Pop-Location
}
