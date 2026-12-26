# =====================================================================
#  Сборка APK для Maintir Mobile без Android Studio и Gradle.
#  Требуется: JDK 21 (Temurin), Android build-tools 35, platform 35.
#  Всё уже лежит в tools/ — скрипт только вызывает компиляторы.
# =====================================================================
$ErrorActionPreference = "Stop"

$root      = $PSScriptRoot
$bt        = Join-Path $root "tools\bt\android-15"
$androidJar= Join-Path $root "tools\platform\android-35\android.jar"
$joml      = Join-Path $root "libs\joml-1.10.7.jar"

$javaHome  = Join-Path $env:USERPROFILE ".jdks\temurin-21"
if (!(Test-Path $javaHome)) {
    # Резервные варианты, если JDK 21 лежит в другом месте.
    foreach ($candidate in @("C:\Program Files\Eclipse Adoptium\jdk-21", "C:\Program Files\Java\jdk-21")) {
        if (Test-Path $candidate) { $javaHome = $candidate; break }
    }
}

$javac     = Join-Path $javaHome "bin\javac.exe"
$jarTool   = Join-Path $javaHome "bin\jar.exe"
$keytool   = Join-Path $javaHome "bin\keytool.exe"

$env:JAVA_HOME = $javaHome
$env:PATH = (Join-Path $javaHome "bin") + ";" + $env:PATH

$src       = Join-Path $root "app\src\main\java"
$assets    = Join-Path $root "app\src\main\assets"
$res       = Join-Path $root "app\src\main\res"
$manifest  = Join-Path $root "app\src\main\AndroidManifest.xml"
$build     = Join-Path $root "build"
$outApk    = Join-Path $root "Maintir-mobile.apk"
$keystore  = Join-Path $root "tools\maintir-debug.keystore"

Write-Host "== Maintir Mobile: сборка APK ==" -ForegroundColor Cyan
Write-Host "JDK: $javaHome"

if (!(Test-Path $javac)) { throw "Не найден javac: $javac" }
if (!(Test-Path $androidJar)) { throw "Не найден android.jar: $androidJar" }
if (!(Test-Path $joml)) { throw "Не найден joml: $joml" }

# --- чистая сборка ---
if (Test-Path $build) { Remove-Item $build -Recurse -Force }
New-Item -ItemType Directory -Force $build | Out-Null
$classes = Join-Path $build "classes"
$dexDir  = Join-Path $build "dex"
New-Item -ItemType Directory -Force $classes | Out-Null
New-Item -ItemType Directory -Force $dexDir | Out-Null

# --- 1. Компиляция Java ---
Write-Host "[1/6] javac ..."
$sources = Get-ChildItem -Path $src -Recurse -Filter *.java | ForEach-Object { $_.FullName }
Write-Host "      файлов: $($sources.Count)"
& $javac --release 17 -encoding UTF-8 -nowarn -Xlint:-deprecation -classpath "$androidJar;$joml" -d $classes @sources
if ($LASTEXITCODE -ne 0) { throw "Ошибка компиляции Java" }

# --- 2. classes.jar + dex ---
Write-Host "[2/6] d8 (dex) ..."
$classesJar = Join-Path $build "classes.jar"
& $jarTool cf $classesJar -C $classes .
if ($LASTEXITCODE -ne 0) { throw "Ошибка упаковки classes.jar" }

& (Join-Path $bt "d8.bat") --release --min-api 26 --lib $androidJar --output $dexDir $classesJar $joml
if ($LASTEXITCODE -ne 0) { throw "Ошибка d8" }

# --- 3. Ресурсы ---
Write-Host "[3/6] aapt2 compile ..."
$aapt2 = Join-Path $bt "aapt2.exe"
$resZip = Join-Path $build "res.zip"
& $aapt2 compile --dir $res -o $resZip
if ($LASTEXITCODE -ne 0) { throw "Ошибка aapt2 compile" }

Write-Host "[4/6] aapt2 link ..."
$unsigned = Join-Path $build "app-unsigned.apk"
& $aapt2 link -o $unsigned -I $androidJar --manifest $manifest -A $assets $resZip `
    --min-sdk-version 26 --target-sdk-version 35 `
    --version-code 5 --version-name "0.7-alpha"
if ($LASTEXITCODE -ne 0) { throw "Ошибка aapt2 link" }

# --- 4. dex внутрь APK ---
& $jarTool uf $unsigned -C $dexDir classes.dex
if ($LASTEXITCODE -ne 0) { throw "Не удалось добавить classes.dex" }

# --- 4b. Починка путей assets ---
# aapt2 под Windows пишет имена файлов из -A с обратными слэшами
# ("assets/shaders\block.vert"), а AssetManager ищет только прямые слэши.
# Заодно resources.arsc остаётся без сжатия (требование Android 11+).
Write-Host "[4b/6] нормализация путей assets ..."
$zipFixDir = Join-Path $build "zipfix"
New-Item -ItemType Directory -Force $zipFixDir | Out-Null
& $javac -encoding UTF-8 -d $zipFixDir (Join-Path $root "tools\ZipFix.java")
if ($LASTEXITCODE -ne 0) { throw "Ошибка компиляции ZipFix" }
$javaExe = Join-Path $javaHome "bin\java.exe"
& $javaExe -cp $zipFixDir ZipFix $unsigned "$unsigned.tmp"
if ($LASTEXITCODE -ne 0) { throw "Ошибка нормализации APK" }

# --- 5. Выравнивание ---
Write-Host "[5/6] zipalign ..."
$aligned = Join-Path $build "app-aligned.apk"
& (Join-Path $bt "zipalign.exe") -f -p 4 $unsigned $aligned
if ($LASTEXITCODE -ne 0) { throw "Ошибка zipalign" }

# --- 6. Подпись ---
Write-Host "[6/6] apksigner ..."
if (!(Test-Path $keystore)) {
    & $keytool -genkeypair -keystore $keystore -alias maintir -keyalg RSA -keysize 2048 `
        -validity 10000 -storepass maintir -keypass maintir `
        -dname "CN=Maintir, O=Maintir, C=RU"
    if ($LASTEXITCODE -ne 0) { throw "Ошибка создания ключа" }
}

& (Join-Path $bt "apksigner.bat") sign --ks $keystore --ks-pass pass:maintir `
    --key-pass pass:maintir --out $outApk $aligned
if ($LASTEXITCODE -ne 0) { throw "Ошибка подписи APK" }

$verifyOut = & (Join-Path $bt "apksigner.bat") verify --print-certs $outApk 2>&1
$verifyOut | Select-Object -First 4 | ForEach-Object { Write-Host "      $_" }
if ($LASTEXITCODE -ne 0) { throw "Подпись APK не прошла проверку" }

$sizeMb = [math]::Round((Get-Item $outApk).Length / 1MB, 1)
Write-Host ""
Write-Host "ГОТОВО: $outApk ($sizeMb MB)" -ForegroundColor Green
exit 0
