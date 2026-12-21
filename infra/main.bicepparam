using 'main.bicep'

// Fill in for your tenant. The database password is not stored here; the deploy
// workflow reads it from a GitHub secret:
//   az deployment group create ... --parameters main.bicepparam dbAdminPassword=$DB_PASSWORD
param appName = 'rosterly'
param apiImage = 'mcr.microsoft.com/k8se/quickstart:latest'
param entraTenantId = '00000000-0000-0000-0000-000000000000'
param entraApiAudience = 'api://rosterly-api'
param dbAdminPassword = ''
