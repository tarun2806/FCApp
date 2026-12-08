# 10 — AWS & Terraform Infrastructure Readiness

**Date:** 2026-12-07 · **HEAD:** `95f898c` + this session's tf changes

## Validation performed

| Check | Result |
|---|---|
| `terraform` CLI | Installed v1.17.3 (hashicorp/tap) — was absent before |
| `terraform fmt` | Applied; `main.tf` reformatted, `versions.tf` added |
| `terraform init -backend=false` | PASS — aws provider v6.75.0, `.terraform.lock.hcl` generated (should be committed; `.terraform/` already gitignored) |
| `terraform validate` | **PASS — "The configuration is valid"** |
| `terraform plan`/`apply` | NOT RUN — requires AWS credentials + would incur charges (approval-gated) |

## Static review findings

**Solid:**
- VPC with public/private subnets, NAT gateway, private-only ECS tasks (`assign_public_ip=false`), RDS `publicly_accessible=false`, storage encryption, 14-day prod backups, Redis transit+at-rest encryption, S3 fully private with CloudFront OAC + bucket policy scoped by `AWS:SourceArn`, TLS 1.3 ALB policy, HTTP→HTTPS redirect when `domain_name` set, WAF optional (managed rules + rate limit), ECS deployment circuit breaker + rollback, autoscaling target, CloudWatch alarms (5xx, RDS CPU), Secrets Manager for DB/JWT/Redis.
- Graceful shutdown aligned: `deregistration_delay=30` matches app `F2C_SHUTDOWN_TIMEOUT=30s`.

**Fixed this session:**
- Razorpay secrets (`KEY_ID`, `KEY_SECRET`, `WEBHOOK_SECRET`) and `F2C_PAYMENTS_ONLINE_ENABLED` were absent — online payments impossible in deployed env. Now in Secrets Manager + ECS secrets; enabled only when `razorpay_key_id` non-empty.
- SMS provider vars (`sms_provider`, `sms_sender_id`, `sms_dlt_template_id`, `sms_auth_key`) wired the same way (default `unavailable`).
- `F2C_REDIS_PASSWORD` moved from plaintext `environment` to `secrets` injection.
- Added `versions.tf` pinning `hashicorp/aws ~> 6.0`, `terraform >= 1.6`.

**Remaining gaps / notes:**
- `customer_app_domain`/`admin_app_domain` variables exist but only the **backend** is deployed by this Terraform — no ECS services or CloudFront distributions for the two SPAs. Customer/admin hosting (S3+CloudFront static sites or similar) is **not defined** — P1 gap for launch.
- When `domain_name=""`, HTTP listener forwards without TLS (acceptable for pre-domain bootstrap; must set domain before prod).
- No RDS read-replica, no Redis backup config beyond defaults, no Route53 records for app domains (zone_id var exists).
- SES IAM policy hardcodes identity `farmers2customers.com` — fine for launch domain; parameterize if domain changes.
- Estimated cost: not computed (no pricing data pulled); rough expectation for this topology ~$60–120/mo staging, more in prod with multi-AZ — **estimate only, not measured**.

**Status: STATICALLY VALID + hardened; NOT APPLIED.** Deployment requires: AWS account/credentials, `TF_VAR_*` secrets, `app_image` (ECR), domain + ACM validation, then `terraform plan` review → `apply` (approval-gated).
