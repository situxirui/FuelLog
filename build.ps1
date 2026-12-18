param([string]$ToolsRoot = "$PSScriptRoot/../../work", [string]$BuildDir = "$PSScriptRoot/../../work/apk")
$ErrorActionPreference="Stop"
$ToolsRoot=(Resolve-Path -LiteralPath $ToolsRoot).Path
$src=$PSScriptRoot
$bt="$ToolsRoot/sdk/android-16"
$platform="$ToolsRoot/sdk/android-36/android.jar"
$jdk=(Get-ChildItem "$ToolsRoot/sdk" -Directory -Filter "jdk-21*" | Select-Object -First 1).FullName
$env:JAVA_HOME=$jdk
$env:RUSTUP_HOME="$ToolsRoot/rustup"
$env:CARGO_HOME="$ToolsRoot/cargo"
$env:PATH="$jdk/bin;$env:CARGO_HOME/bin;$env:PATH"
$lld=(Get-ChildItem -LiteralPath "$ToolsRoot/rustup" -Recurse -Filter rust-lld.exe | Select-Object -First 1).FullName
function Invoke-MileCompiler([string]$Tool,[string[]]$Parameters){
    & $Tool @Parameters
    if($LASTEXITCODE -ne 0){throw "$Tool exited $LASTEXITCODE"}
}
New-Item -ItemType Directory -Path $BuildDir -Force | Out-Null
$b=(Resolve-Path $BuildDir).Path
$stage="$b/stage-"+[Guid]::NewGuid().ToString('N').Substring(0,8)
New-Item -ItemType Directory -Path "$stage/classes","$stage/gen","$stage/payload" -Force | Out-Null
foreach($abi in @("arm64-v8a","x86_64")){
    $target=if($abi -eq "arm64-v8a"){"aarch64-linux-android"}else{"x86_64-linux-android"}
    $dest="$stage/payload/lib/$abi"
    New-Item -ItemType Directory -Path $dest -Force | Out-Null
    Invoke-MileCompiler rustc @("--crate-type","lib","-C","panic=abort","-C","opt-level=s","-C","relocation-model=pic","--emit=obj","--target",$target,"$src/rust/fuel.rs","-o","$stage/$abi.o")
    Invoke-MileCompiler $lld @("-flavor","gnu","-shared","-z","max-page-size=16384","-z","noexecstack","-z","relro","-z","now","--no-undefined","-s","-soname","libmileage.so","$stage/$abi.o","-o","$dest/libmileage.so")
}
Invoke-MileCompiler "$bt/aapt2.exe" @("compile","--dir","$src/res","-o","$stage/resources.zip")
Invoke-MileCompiler "$bt/aapt2.exe" @("link","-o","$stage/base.apk","-I",$platform,"--manifest","$src/AndroidManifest.xml","--java","$stage/gen","$stage/resources.zip")
$files=@(Get-ChildItem -LiteralPath "$src/src","$stage/gen" -Recurse -Filter *.java | ForEach-Object FullName)
Invoke-MileCompiler "$jdk/bin/javac.exe" (@("-encoding","UTF-8","-g:none","--release","8","-classpath",$platform,"-d","$stage/classes")+$files)
$classes=@(Get-ChildItem -LiteralPath "$stage/classes" -Recurse -Filter *.class | ForEach-Object FullName)
Invoke-MileCompiler "$jdk/bin/java.exe" (@("-Xmx768m","-cp","$bt/lib/d8.jar","com.android.tools.r8.D8","--release","--min-api","26","--lib",$platform,"--output","$stage/payload")+$classes)
Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip=[IO.Compression.ZipFile]::Open("$stage/base.apk",[IO.Compression.ZipArchiveMode]::Update)
try{
    foreach($file in Get-ChildItem -LiteralPath "$stage/payload" -Recurse -File){
        $name=[IO.Path]::GetRelativePath("$stage/payload",$file.FullName).Replace('\','/')
        [IO.Compression.ZipFileExtensions]::CreateEntryFromFile($zip,$file.FullName,$name,[IO.Compression.CompressionLevel]::Optimal) | Out-Null
    }
}finally{$zip.Dispose()}
Invoke-MileCompiler "$bt/zipalign.exe" @("-f","-P","16","4","$stage/base.apk","$stage/aligned.apk")
$key="$b/milenote.p12"
$secret="$b/signing-password.txt"
if(!(Test-Path $key)){
    if(Test-Path $secret){throw "Missing existing signing key"}
    [IO.File]::WriteAllText($secret,[Convert]::ToBase64String([Security.Cryptography.RandomNumberGenerator]::GetBytes(36)))
    Invoke-MileCompiler "$jdk/bin/keytool.exe" @("-genkeypair","-storetype","PKCS12","-keystore",$key,"-alias","milenote","-keyalg","RSA","-keysize","3072","-dname","CN=MileNote Local","-validity","12000","-storepass:file",$secret)
}
$apk="$src/../FuelLog-1.2.0.apk"
Invoke-MileCompiler "$jdk/bin/java.exe" @("-jar","$bt/lib/apksigner.jar","sign","--ks",$key,"--ks-pass","file:$secret","--ks-key-alias","milenote","--v4-signing-enabled","false","--out",$apk,"$stage/aligned.apk")
Invoke-MileCompiler "$jdk/bin/java.exe" @("-jar","$bt/lib/apksigner.jar","verify","--verbose","--print-certs",$apk)
Invoke-MileCompiler "$bt/zipalign.exe" @("-c","-P","16","4",$apk)
Get-Item $apk | Select-Object Name,Length

