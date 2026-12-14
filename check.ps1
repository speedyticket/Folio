$env:JAVA_HOME=(Get-ChildItem .tools -Directory -Filter 'jdk*')[0].FullName
$env:ANDROID_HOME="$PWD\.tools\sdk"
$env:GRADLE_USER_HOME="$PWD\.tools\gradle"
.\gradlew.bat @args --console=plain
exit $LASTEXITCODE
