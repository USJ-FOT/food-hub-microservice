# Load .env.local variables into PowerShell environment
# Run this in PowerShell before starting the user-service

$envFile = Join-Path (Get-Location) ".env.local"

if (Test-Path $envFile) {
    Write-Host "Loading environment variables from .env.local..."
    Get-Content $envFile | ForEach-Object {
        $line = $_.Trim()
        # Skip empty lines and comments
        if ($line -and -not $line.StartsWith("#")) {
            $name, $value = $line -split "=", 2
            $name = $name.Trim()
            $value = $value.Trim()
            [System.Environment]::SetEnvironmentVariable($name, $value, "Process")
            Write-Host "  Set $name"
        }
    }
    Write-Host "Environment variables loaded successfully."
} else {
    Write-Host "Error: .env.local file not found in $(Get-Location)"
    exit 1
}

Write-Host ""
Write-Host "Starting user-service with environment variables..."
Write-Host ""

.\mvnw.cmd spring-boot:run
