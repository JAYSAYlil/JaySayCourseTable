# Local Windows x64 integration test. Does not change machine/user environment variables.
[CmdletBinding()]
param(
    [string]$JavaHome = $env:JAVA_HOME,
    [string]$Sdk = $env:ANDROID_HOME
)
$ErrorActionPreference = "Stop"
$root = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
$tools = Join-Path $root "../.build-tools"
$rust = Join-Path $tools "rust"
if (-not $JavaHome) {
    $JavaHome = (Get-Item "$tools/temurin-17/jdk*" | Select-Object -First 1).FullName
}
if (-not $Sdk) { $Sdk = "$env:LOCALAPPDATA/Android/Sdk" }
$llvm = "$Sdk/ndk/28.2.13676358/toolchains/llvm/prebuilt/windows-x86_64"
$previous = @{}
foreach ($name in "JAVA_HOME","RUSTUP_HOME","CARGO_HOME","RUSTFLAGS","CARGO_TARGET_DIR","Path") {
    $previous[$name] = [Environment]::GetEnvironmentVariable($name, 'Process')
}
function Assert-StageSucceeded([string]$Stage) {
    if ($LASTEXITCODE -ne 0) { throw "$Stage failed ($LASTEXITCODE)" }
}
Push-Location $root
try {
    $env:JAVA_HOME = $JavaHome
    if (Test-Path "$rust/cargo/bin/rustc.exe") {
        $env:RUSTUP_HOME = "$rust/rustup"
        $env:CARGO_HOME = "$rust/cargo"
        $env:Path = "$rust/cargo/bin;$env:Path"
    }
    $env:RUSTFLAGS = "-Clinker=rust-lld -Clinker-flavor=ld.lld"
    $env:CARGO_TARGET_DIR = "$root/app/build/grid-tests"
    cargo test --manifest-path offline-import/Cargo.toml --offline --locked --target x86_64-pc-windows-gnu
    Assert-StageSucceeded "Rust tests"

    New-Item -ItemType Directory -Force -Path app/build/engine | Out-Null
    Set-Location app/build/engine
    & "$llvm/bin/clang.exe" --target=x86_64-w64-windows-gnu -ffreestanding "-I$llvm/sysroot/usr/include" -c ../../../offline-import/bridge.c -o bridge.o
    Assert-StageSucceeded "JNI bridge"
    rustc --edition=2021 --target=x86_64-pc-windows-gnu --crate-type=cdylib -Cpanic=abort -Copt-level=z -Clto=fat -Ccodegen-units=1 '-Clink-arg=bridge.o' -Clink-arg=-lmsvcrt -Clink-arg=-lkernel32 ../../../offline-import/src/lib.rs -o offline_grid.dll
    Assert-StageSucceeded "Host DLL"

    Set-Location $root
    & "$JavaHome/bin/java.exe" -classpath gradle/wrapper/gradle-wrapper.jar org.gradle.wrapper.GradleWrapperMain --console=plain -PofflineGrid=true -PgridHostLibrary=build/engine :app:testDebugUnitTest
    Assert-StageSucceeded "Android JVM integration tests"
} finally {
    Pop-Location
    foreach ($entry in $previous.GetEnumerator()) {
        [Environment]::SetEnvironmentVariable($entry.Key, $entry.Value, 'Process')
    }
}
