variable "prefix" {
  description = "Prefix for resource names"
  type        = string
  default     = "bibliotech"
}

variable "location" {
  description = "Azure region (Azure for Students allows only some regions)"
  type        = string
  default     = "centralindia"
}

variable "vm_size" {
  description = "VM size. 4 GB RAM is the minimum for this stack"
  type        = string
  default     = "Standard_B2s"
}

variable "repo_url" {
  description = "Public Git repository that the VM clones"
  type        = string
  default     = "https://github.com/amrutha20007/SOA-BACKEND.git"
}

variable "allowed_cidr" {
  description = "Who may open the application, for example your own public IP as 1.2.3.4/32. No default on purpose."
  type        = string

  validation {
    condition     = can(cidrhost(var.allowed_cidr, 0)) && var.allowed_cidr != "0.0.0.0/0"
    error_message = "Give a CIDR such as 1.2.3.4/32. Opening the demo accounts to the whole internet is not allowed."
  }
}
