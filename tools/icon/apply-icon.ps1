# 아이콘을 다시 만들고 쓰는 곳에 복사한다. 저장소 루트에서 실행: pwsh tools/icon/apply-icon.ps1
$ErrorActionPreference = 'Stop'
$root = Resolve-Path (Join-Path $PSScriptRoot '..\..')
Push-Location $root
try {
    $out = 'build/icon/swirl'
    java tools/icon/IconGen.java swirl $out
    if ($LASTEXITCODE -ne 0) { throw "IconGen failed" }

    $copies = @(
        @("$out/icon-256.png", 'app-desktop/src/main/resources/icon.png'),
        @("$out/icon.ico", 'app-desktop/icons/icon.ico'),
        @("$out/icon-512.png", 'app-desktop/icons/icon.png'),
        @("$out/android/ic_launcher_background.xml", 'app-mobile/src/main/res/drawable/ic_launcher_background.xml'),
        @("$out/android/ic_launcher_foreground.xml", 'app-mobile/src/main/res/drawable/ic_launcher_foreground.xml'),
        @("$out/icon.svg", 'docs/icon.svg')
    )
    foreach ($c in $copies) {
        New-Item -ItemType Directory -Force (Split-Path $c[1]) | Out-Null
        Copy-Item $c[0] $c[1] -Force
        "copied $($c[1])"
    }
} finally {
    Pop-Location
}
