# Infrastructure / Deployment Report

## Terraform (`infrastructure/terraform/`)

`terraform init -backend=false` + `terraform validate` — **valid** (v1.17.3).

Defined resources (803-line main.tf):
- VPC + public/private subnets + NAT, ALB security groups
- RDS MySQL 8 (`backup_retention_period` 14d prod / 1d else, backup window)
- ElastiCache Redis replication group
- S3 + CloudFront (OAC, bucket policy, lifecycle) for images
- ECS cluster + task definition + service, awslogs → CloudWatch log group
- Secrets Manager secret + version (app secrets)
- IAM: task execution + task roles (S3, SES policies scoped)
- Route53 API record + ACM cert request
- WAFv2 web ACL (gated by `var.enable_waf`) + ALB association
- App autoscaling (CPU target) + CloudWatch alarms (5xx, DB CPU, ALB
  latency, ECS CPU)

## Readiness assessment

- Config is complete and validates; **not applied** — actual AWS state
  unknown without credentials (external blocker, per restrictions).
- Staging plan: `terraform workspace`/env var → apply → run Flyway via app
  boot → smoke `/actuator/health` + `/environment` → seed via admin API.
- Backup: RDS automated backups configured; restore = snapshot/PITR —
  procedure documented in `docs/operations/` (verify before prod).
- Rollback: ECS service rollback via task-definition revision; DB migrations
  are additive-only so app rollback is schema-safe.

## Blockers

- AWS credentials/approval required for `terraform plan/apply`.
- Secrets values (JWT RSA keys, Razorpay, MSG91, DB passwords) must be
  populated in Secrets Manager — never committed.
