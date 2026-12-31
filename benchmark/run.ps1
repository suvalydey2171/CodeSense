param([ValidateSet("quick", "full")] [string]$Mode = "quick")
$ErrorActionPreference = "Stop"
Push-Location (Join-Path $PSScriptRoot '..')
try {
    .\mvnw.cmd -q -DskipTests package
    if ($LASTEXITCODE) { throw "Packaging failed" }
    $jar = 'cli/target/codesense-cli-0.1.0-SNAPSHOT.jar'
    javac -cp $jar -d target/bench benchmark/Workloads.java benchmark/Holdout.java benchmark/Evaluate.java benchmark/LibraryScaling.java benchmark/DistributionCheck.java
    if ($LASTEXITCODE) { throw "Benchmark compilation failed" }
    $classpath = $jar + [IO.Path]::PathSeparator + 'target/bench'
    java -cp $classpath Evaluate $Mode
    if ($LASTEXITCODE) { throw "Evaluation failed" }
    $folder = if ($Mode -eq 'full') { 'target/evaluation-full' } else { 'target/evaluation' }
    java -cp $classpath LibraryScaling | Set-Content -Encoding Ascii "$folder/library.csv"
    if ($LASTEXITCODE) { throw "Library measurement failed" }
    python benchmark/summarize.py $folder
    if ($LASTEXITCODE) { throw "Scoring failed" }
    if ($Mode -eq 'full') {
        java -cp $classpath DistributionCheck
        if ($LASTEXITCODE) { throw "Distribution comparison failed" }
        python benchmark/check_reference.py $folder
        if ($LASTEXITCODE) { throw "Inconsistent benchmark outputs" }
    }
} finally {
    Pop-Location
}
