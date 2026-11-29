output "public_ip" {
  value = azurerm_public_ip.app.ip_address
}

output "application_url" {
  value = "http://${azurerm_public_ip.app.ip_address}"
}

output "api_gateway_url" {
  value = "http://${azurerm_public_ip.app.ip_address}:8080"
}
