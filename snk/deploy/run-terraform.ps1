# terraform init, validate and plan. Nothing is created in the cloud. Output: deploy\terraform-run.log
$ErrorActionPreference = 'Continue'
$project = Split-Path -Parent $PSScriptRoot
Set-Location (Join-Path $project 'terraform')
$log = Join-Path $PSScriptRoot 'terraform-run.log'
"Run started $(Get-Date)" | Out-File $log -Encoding utf8
function Say($t) { Write-Host $t; $t | Out-File $log -Append -Encoding utf8 }
function Tf {
    if (Get-Command terraform -ErrorAction SilentlyContinue) { & terraform @args 2>&1 | ForEach-Object { Say "$_" } }
    else { & docker run --rm -v "$((Get-Location).Path):/work" -w /work hashicorp/terraform:1.9 @args 2>&1 | ForEach-Object { Say "$_" } }
}
Say "Terraform installed locally: $([bool](Get-Command terraform -ErrorAction SilentlyContinue))"
Say "Azure CLI installed: $([bool](Get-Command az -ErrorAction SilentlyContinue))"
Say '--- terraform init ---';     Tf init -input=false -no-color
Say "init exit code $LASTEXITCODE"
Say '--- terraform fmt ---';      Tf fmt -check -diff -no-color
Say '--- terraform validate ---'; Tf validate -no-color
Say "validate exit code $LASTEXITCODE"
if ((Get-Command az -ErrorAction SilentlyContinue) -and (Get-Command terraform -ErrorAction SilentlyContinue)) {
    $sub = az account show --query id -o tsv 2>$null
    if ($sub) {
        $env:ARM_SUBSCRIPTION_ID = $sub
        Say '--- terraform plan (no resources are created) ---'
        Tf plan -input=false -no-color -var 'allowed_cidr=203.0.113.10/32'
        Say "plan exit code $LASTEXITCODE"
    } else { Say 'PLAN SKIPPED: not signed in to Azure (az login)' }
} else { Say 'PLAN SKIPPED: needs Terraform and Azure CLI installed and signed in' }
