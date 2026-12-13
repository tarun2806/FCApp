# 08 — Infrastructure & Deployment

## Local & CI Stack (`docker-compose.yml`)
- `mysql:8.0` (`f2c-mysql-3308` on `127.0.0.1:3308`, persistent volume `f2c-mysql-data`)
- `redis:7-alpine` (`f2capp-redis-1` on `127.0.0.1:6379`)
- `backend/Dockerfile`: Multi-stage `maven:3.9-eclipse-temurin-21` → `eclipse-temurin:21-jre-alpine`, non-root `f2c` user, `HEALTHCHECK` on `/actuator/health`, port `8080`.

## AWS Terraform (`infrastructure/terraform/`)
- `main.tf`, `variables.tf`, `versions.tf`, `.terraform.lock.hcl` define VPC, subnets, NAT GW, ALB + ACM + Route53 + WAFv2, ECS Fargate + autoscaling, RDS MySQL 8.0, ElastiCache Redis 7.1, S3 + CloudFront, Secrets Manager, CloudWatch logs/alarms, and IAM (S3 + SES).
- **Status**: **Defined in configuration only — NOT deployed.** No `.tfstate` exists and CI (`infra.yml`) only runs `fmt` and `validate`.
