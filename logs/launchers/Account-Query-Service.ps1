$ErrorActionPreference = 'Stop'
Set-Location 'D:\CSTADPreUniversityTraining\ITP\spring\itp-banking'
$env:GRADLE_USER_HOME = 'D:\CSTADPreUniversityTraining\ITP\spring\itp-banking\.gradle-home'

Write-Host ''
Write-Host '[Account Query Service] Writing log to: D:\CSTADPreUniversityTraining\ITP\spring\itp-banking\logs\Account-Query-Service.log'

try {
    & 'D:\CSTADPreUniversityTraining\ITP\spring\itp-banking\microservices\customer-service\gradlew.bat' -p 'D:\CSTADPreUniversityTraining\ITP\spring\itp-banking' --no-daemon ':microservices:account-query-service:bootRun' 2>&1 | Tee-Object -FilePath 'D:\CSTADPreUniversityTraining\ITP\spring\itp-banking\logs\Account-Query-Service.log' -Append
    if ($LASTEXITCODE -ne 0) {
        throw "Gradle exited with code $LASTEXITCODE"
    }
    Write-Host ''
    Write-Host '[Account Query Service] finished successfully.'
}
catch {
    Write-Host ''
    Write-Host '[Account Query Service] FAILED'
    Write-Host $_.Exception.Message
    throw
}
finally {
    Write-Host ''
    Write-Host '[Account Query Service] Window will stay open so you can read the output.'
    Read-Host 'Press Enter to close this window'
}
