variable "aws_region" {
  description = "AWS region for all resources"
  type        = string
  default     = "ap-south-1"
}

variable "environment" {
  description = "Environment name (staging, prod)"
  type        = string
  default     = "staging"
}

variable "vpc_cidr" {
  description = "VPC CIDR block"
  type        = string
  default     = "10.40.0.0/16"
}

variable "domain_name" {
  description = "Public domain for the API (e.g. api.staging.farmers2customers.in). ACM cert is created only if set."
  type        = string
  default     = ""
}

variable "domain_sans" {
  description = "Extra hostnames added as SANs to the ACM certificate (e.g. app./admin. subdomains)."
  type        = list(string)
  default     = []
}

variable "route53_zone_id" {
  description = "Route53 hosted zone ID for farmers2customers.co.in. When set, API/SPA DNS records are managed."
  type        = string
  default     = ""
}

variable "customer_app_domain" {
  description = "Hostname for the customer SPA (e.g. app.farmers2customers.co.in). Empty disables SPA hosting."
  type        = string
  default     = ""
}

variable "admin_app_domain" {
  description = "Hostname for the admin SPA (e.g. admin.farmers2customers.co.in). Empty disables SPA hosting."
  type        = string
  default     = ""
}

variable "db_instance_class" {
  type    = string
  default = "db.t4g.micro"
}

variable "db_name" {
  type    = string
  default = "f2c"
}

variable "db_username" {
  type    = string
  default = "f2c"
}

variable "app_cpu" {
  type    = string
  default = "512"
}

variable "app_memory" {
  type    = string
  default = "1024"
}

variable "app_desired_count" {
  type    = number
  default = 2
}

variable "app_image" {
  description = "Container image URI for the backend (ECR). Required for apply."
  type        = string
  default     = ""
}

variable "jwt_private_key_pem" {
  description = "RSA private key PEM for JWT signing (pass via TF_VAR or secrets, never commit)"
  type        = string
  sensitive   = true
  default     = ""
}

variable "jwt_public_key_pem" {
  description = "RSA public key PEM for JWT verification"
  type        = string
  sensitive   = true
  default     = ""
}

variable "db_password" {
  description = "MySQL master password (sensitive)"
  type        = string
  sensitive   = true
}

variable "redis_auth_token" {
  description = "Optional AUTH token for ElastiCache Redis"
  type        = string
  sensitive   = true
  default     = ""
}

variable "email_provider" {
  description = "Transactional email provider: ses (requires verified SES domain identity) or unavailable"
  type        = string
  default     = "ses"
}

variable "email_from" {
  description = "SES sender address (must belong to the verified domain identity)"
  type        = string
  default     = "no-reply@farmers2customers.com"
}

variable "email_reply_to" {
  description = "Reply-To header for transactional email"
  type        = string
  default     = "support@farmers2customers.com"
}

variable "enable_waf" {
  description = "Attach AWS WAF (managed rules + per-IP rate limit) to the ALB"
  type        = bool
  default     = true
}

variable "waf_rate_limit_per_5min" {
  description = "WAF rate-based rule limit per IP per 5-minute window"
  type        = number
  default     = 2000
}

variable "enable_autoscaling" {
  description = "Enable ECS service autoscaling"
  type        = bool
  default     = true
}

variable "app_min_count" {
  description = "Minimum ECS task count when autoscaling is enabled"
  type        = number
  default     = 2
}

variable "app_max_count" {
  description = "Maximum ECS task count when autoscaling is enabled"
  type        = number
  default     = 6
}

variable "app_cpu_target" {
  description = "Target average CPU utilization (%) for autoscaling"
  type        = number
  default     = 70
}

variable "redis_num_cache_clusters" {
  description = "Redis nodes; 2 gives primary+replica automatic failover (enforced minimum in prod)"
  type        = number
  default     = 1
}

variable "razorpay_key_id" {
  description = "Razorpay key id for online payments (leave empty to keep online checkout disabled)"
  type        = string
  default     = ""
}

variable "razorpay_key_secret" {
  description = "Razorpay key secret (sensitive; pass via TF_VAR, never commit)"
  type        = string
  sensitive   = true
  default     = ""
}

variable "razorpay_webhook_secret" {
  description = "Razorpay webhook signing secret (sensitive)"
  type        = string
  sensitive   = true
  default     = ""
}

variable "sms_provider" {
  description = "SMS OTP provider adapter name; 'unavailable' keeps OTP SMS disabled (DLT onboarding required first)"
  type        = string
  default     = "unavailable"
}

variable "sms_sender_id" {
  description = "DLT-registered SMS sender ID (header)"
  type        = string
  default     = ""
}

variable "sms_dlt_template_id" {
  description = "DLT-registered OTP template ID"
  type        = string
  default     = ""
}

variable "sms_auth_key" {
  description = "SMS provider API credential (sensitive; only used once a provider adapter is configured)"
  type        = string
  sensitive   = true
  default     = ""
}

variable "ses_domain" {
  description = "Verified SES domain identity for transactional emails"
  type        = string
  default     = "farmers2customers.co.in"
}

variable "alert_email_endpoints" {
  description = "Email addresses subscribed to the CloudWatch alerts SNS topic"
  type        = list(string)
  default     = []
}

variable "mfa_encryption_key" {
  description = "Passphrase/key for AES-256-GCM encryption of staff TOTP secrets (sensitive)"
  type        = string
  sensitive   = true
  default     = ""
}

locals {
  # Production Redis must run primary+replica for automatic failover.
  redis_clusters = var.environment == "prod" ? max(var.redis_num_cache_clusters, 2) : var.redis_num_cache_clusters
}
