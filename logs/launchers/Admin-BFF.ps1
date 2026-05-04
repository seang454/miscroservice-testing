$ErrorActionPreference = 'Stop'
Set-Location 'D:\CSTADPreUniversityTraining\ITP\spring\itp-banking'
$env:GRADLE_USER_HOME = 'D:\CSTADPreUniversityTraining\ITP\spring\itp-banking\.gradle-home'

Write-Host ''
Write-Host '[Admin BFF] Writing log to: D:\CSTADPreUniversityTraining\ITP\spring\itp-banking\logs\Admin-BFF.log'

try {
    & 'D:\CSTADPreUniversityTraining\ITP\spring\itp-banking\microservices\customer-service\gradlew.bat' -p 'D:\CSTADPreUniversityTraining\ITP\spring\itp-banking' --no-daemon ':spring-cloud:admin-bff:bootRun' 2>&1 | Tee-Object -FilePath 'D:\CSTADPreUniversityTraining\ITP\spring\itp-banking\logs\Admin-BFF.log' -Append
    if ($LASTEXITCODE -ne 0) {
        throw "Gradle exited with code $LASTEXITCODE"
    }
    Write-Host ''
    Write-Host '[Admin BFF] finished successfully.'
}
catch {
    Write-Host ''
    Write-Host '[Admin BFF] FAILED'
    Write-Host $_.Exception.Message
    throw
}
finally {
    Write-Host ''
    Write-Host '[Admin BFF] Window will stay open so you can read the output.'
    Read-Host 'Press Enter to close this window'
}
