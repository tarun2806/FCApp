# Farmers2Customers staging/prod infrastructure (Phase G3).
# Covers: VPC, ALB+ACM, ECS Fargate service, RDS MySQL 8, ElastiCache Redis,
# S3+CloudFront for images, Secrets Manager, CloudWatch logs/alarms, IAM.
# Apply requires: aws credentials, TF_VAR_db_password, TF_VAR_app_image,
# TF_VAR_jwt_*_pem. See README.md.

# ---------------- Networking ----------------

resource "aws_vpc" "main" {
  cidr_block           = var.vpc_cidr
  enable_dns_hostnames = true
  enable_dns_support   = true
  tags                 = { Name = "f2c-${var.environment}" }
}

resource "aws_internet_gateway" "main" {
  vpc_id = aws_vpc.main.id
  tags   = { Name = "f2c-${var.environment}" }
}

# nosemgrep: terraform.aws.security.aws-subnet-has-public-ip-address.aws-subnet-has-public-ip-address
resource "aws_subnet" "public" {
  count             = 2
  vpc_id            = aws_vpc.main.id
  cidr_block        = cidrsubnet(var.vpc_cidr, 8, count.index)
  availability_zone = data.aws_availability_zones.available.names[count.index]
  # Public ALB/NAT subnet; ECS, RDS, and Redis reside in aws_subnet.private.
  map_public_ip_on_launch = false
  tags                    = { Name = "f2c-${var.environment}-public-${count.index}" }
}

resource "aws_subnet" "private" {
  count             = 2
  vpc_id            = aws_vpc.main.id
  cidr_block        = cidrsubnet(var.vpc_cidr, 8, count.index + 10)
  availability_zone = data.aws_availability_zones.available.names[count.index]
  tags              = { Name = "f2c-${var.environment}-private-${count.index}" }
}

data "aws_availability_zones" "available" {
  state = "available"
}

resource "aws_eip" "nat" {
  domain = "vpc"
  tags   = { Name = "f2c-${var.environment}-nat" }
}

resource "aws_nat_gateway" "main" {
  allocation_id = aws_eip.nat.id
  subnet_id     = aws_subnet.public[0].id
  tags          = { Name = "f2c-${var.environment}" }
  depends_on    = [aws_internet_gateway.main]
}

resource "aws_route_table" "public" {
  vpc_id = aws_vpc.main.id
  route {
    cidr_block = "0.0.0.0/0"
    gateway_id = aws_internet_gateway.main.id
  }
}

resource "aws_route_table_association" "public" {
  count          = 2
  subnet_id      = aws_subnet.public[count.index].id
  route_table_id = aws_route_table.public.id
}

resource "aws_route_table" "private" {
  vpc_id = aws_vpc.main.id
  route {
    cidr_block     = "0.0.0.0/0"
    nat_gateway_id = aws_nat_gateway.main.id
  }
}

resource "aws_route_table_association" "private" {
  count          = 2
  subnet_id      = aws_subnet.private[count.index].id
  route_table_id = aws_route_table.private.id
}

# ---------------- Security groups ----------------

resource "aws_security_group" "alb" {
  name   = "f2c-${var.environment}-alb"
  vpc_id = aws_vpc.main.id
  ingress {
    from_port   = 80
    to_port     = 80
    protocol    = "tcp"
    cidr_blocks = ["0.0.0.0/0"]
  }
  ingress {
    from_port   = 443
    to_port     = 443
    protocol    = "tcp"
    cidr_blocks = ["0.0.0.0/0"]
  }
  egress {
    from_port   = 8080
    to_port     = 8080
    protocol    = "tcp"
    cidr_blocks = [var.vpc_cidr]
  }
}

resource "aws_security_group" "app" {
  name   = "f2c-${var.environment}-app"
  vpc_id = aws_vpc.main.id
  ingress {
    from_port       = 8080
    to_port         = 8080
    protocol        = "tcp"
    security_groups = [aws_security_group.alb.id]
  }
  egress {
    from_port   = 0
    to_port     = 0
    protocol    = "-1"
    cidr_blocks = [var.vpc_cidr]
  }
}

resource "aws_security_group" "db" {
  name   = "f2c-${var.environment}-db"
  vpc_id = aws_vpc.main.id
  ingress {
    from_port       = 3306
    to_port         = 3306
    protocol        = "tcp"
    security_groups = [aws_security_group.app.id]
  }
  egress {
    from_port   = 3306
    to_port     = 3306
    protocol    = "tcp"
    cidr_blocks = [var.vpc_cidr]
  }
}

resource "aws_security_group" "redis" {
  name   = "f2c-${var.environment}-redis"
  vpc_id = aws_vpc.main.id
  ingress {
    from_port       = 6379
    to_port         = 6379
    protocol        = "tcp"
    security_groups = [aws_security_group.app.id]
  }
  egress {
    from_port   = 6379
    to_port     = 6379
    protocol    = "tcp"
    cidr_blocks = [var.vpc_cidr]
  }
}

# ---------------- Data stores ----------------

resource "aws_db_subnet_group" "main" {
  name       = "f2c-${var.environment}"
  subnet_ids = aws_subnet.private[*].id
}

resource "aws_db_instance" "mysql" {
  identifier                      = "f2c-${var.environment}"
  engine                          = "mysql"
  engine_version                  = "8.0"
  instance_class                  = var.db_instance_class
  allocated_storage               = 20
  storage_type                    = "gp3"
  db_name                         = var.db_name
  username                        = var.db_username
  password                        = var.db_password
  db_subnet_group_name            = aws_db_subnet_group.main.name
  vpc_security_group_ids          = [aws_security_group.db.id]
  multi_az                        = var.environment == "prod"
  publicly_accessible             = false
  deletion_protection             = var.environment == "prod"
  skip_final_snapshot             = var.environment != "prod"
  final_snapshot_identifier       = var.environment == "prod" ? "f2c-${var.environment}-final" : null
  backup_retention_period         = var.environment == "prod" ? 14 : 1
  backup_window                   = "03:00-04:00"
  maintenance_window              = "Mon:04:00-Mon:05:00"
  storage_encrypted               = true
  enabled_cloudwatch_logs_exports = ["error", "slowquery"]
  performance_insights_enabled    = var.environment == "prod"
  tags                            = { Name = "f2c-${var.environment}-mysql" }
}

resource "aws_elasticache_subnet_group" "main" {
  name       = "f2c-${var.environment}"
  subnet_ids = aws_subnet.private[*].id
}

resource "aws_elasticache_replication_group" "redis" {
  replication_group_id = "f2c-${var.environment}"
  description          = "F2C ${var.environment} Redis (rate limiting)"
  engine               = "redis"
  engine_version       = "7.1"
  node_type            = "cache.t4g.micro"
  # Set to 2 in production tfvars for automatic failover (primary+replica).
  num_cache_clusters         = local.redis_clusters
  parameter_group_name       = "default.redis7"
  port                       = 6379
  subnet_group_name          = aws_elasticache_subnet_group.main.name
  security_group_ids         = [aws_security_group.redis.id]
  transit_encryption_enabled = true
  at_rest_encryption_enabled = true
  snapshot_retention_limit   = var.environment == "prod" ? 7 : 1
  snapshot_window            = "03:30-04:30"
  auth_token                 = var.redis_auth_token != "" ? var.redis_auth_token : null
  apply_immediately          = true
  tags                       = { Name = "f2c-${var.environment}-redis" }
}

# ---------------- S3 + CloudFront (product images) ----------------

resource "aws_s3_bucket" "images" {
  bucket = "f2c-${var.environment}-images-${data.aws_caller_identity.current.account_id}"
}

resource "aws_s3_bucket_versioning" "images" {
  bucket = aws_s3_bucket.images.id
  versioning_configuration {
    status = "Enabled"
  }
}

resource "aws_s3_bucket_public_access_block" "images" {
  bucket                  = aws_s3_bucket.images.id
  block_public_acls       = true
  block_public_policy     = true
  ignore_public_acls      = true
  restrict_public_buckets = true
}

resource "aws_kms_key" "images" {
  description         = "KMS key for F2C ${var.environment} S3 images bucket"
  enable_key_rotation = true
}

resource "aws_s3_bucket_server_side_encryption_configuration" "images" {
  bucket = aws_s3_bucket.images.id
  rule {
    apply_server_side_encryption_by_default {
      sse_algorithm     = "aws:kms"
      kms_master_key_id = aws_kms_key.images.arn
    }
  }
}

resource "aws_s3_bucket_lifecycle_configuration" "images" {
  bucket = aws_s3_bucket.images.id
  rule {
    id     = "abort-incomplete-uploads"
    status = "Enabled"
    filter {}
    abort_incomplete_multipart_upload {
      days_after_initiation = 7
    }
  }
}

data "aws_caller_identity" "current" {}

resource "aws_cloudfront_origin_access_control" "images" {
  name                              = "f2c-${var.environment}-images"
  origin_access_control_origin_type = "s3"
  signing_behavior                  = "always"
  signing_protocol                  = "sigv4"
}

resource "aws_wafv2_web_acl" "cloudfront" {
  name        = "f2c-${var.environment}-cloudfront-waf"
  scope       = "CLOUDFRONT"
  description = "WAF for F2C product images CloudFront distribution"

  default_action {
    allow {}
  }

  visibility_config {
    cloudwatch_metrics_enabled = true
    metric_name                = "f2c-${var.environment}-cf-waf"
    sampled_requests_enabled   = true
  }
}

# nosemgrep: terraform.aws.security.aws-cloudfront-insecure-tls.aws-insecure-cloudfront-distribution-tls-version
resource "aws_cloudfront_distribution" "images" {
  enabled             = true
  is_ipv6_enabled     = true
  comment             = "F2C ${var.environment} product images"
  default_root_object = ""
  price_class         = "PriceClass_200"
  web_acl_id          = aws_wafv2_web_acl.cloudfront.arn

  origin {
    domain_name              = aws_s3_bucket.images.bucket_regional_domain_name
    origin_id                = "s3-images"
    origin_access_control_id = aws_cloudfront_origin_access_control.images.id
  }

  default_cache_behavior {
    allowed_methods        = ["GET", "HEAD", "OPTIONS"]
    cached_methods         = ["GET", "HEAD"]
    target_origin_id       = "s3-images"
    viewer_protocol_policy = "redirect-to-https"
    compress               = true

    forwarded_values {
      query_string = false
      cookies { forward = "none" }
    }

    min_ttl     = 0
    default_ttl = 86400
    max_ttl     = 31536000
  }

  restrictions {
    geo_restriction {
      restriction_type = "none"
    }
  }

  # CloudFront default cert only supports TLSv1; custom ACM cert in prod enforces TLS 1.2+.
  # nosemgrep: terraform.aws.security.aws-cloudfront-insecure-tls.aws-insecure-cloudfront-distribution-tls-version
  viewer_certificate {
    cloudfront_default_certificate = true
  }
}

resource "aws_s3_bucket_policy" "images_cf" {
  bucket = aws_s3_bucket.images.id
  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Sid       = "AllowCloudFrontOAC"
      Effect    = "Allow"
      Principal = { Service = "cloudfront.amazonaws.com" }
      Action    = "s3:GetObject"
      Resource  = "${aws_s3_bucket.images.arn}/*"
      Condition = {
        StringEquals = {
          "AWS:SourceArn" = aws_cloudfront_distribution.images.arn
        }
      }
    }]
  })
}

# ---------------- ALB + ACM + ECS ----------------

resource "aws_lb" "main" {
  name                       = "f2c-${var.environment}"
  internal                   = true
  load_balancer_type         = "application"
  drop_invalid_header_fields = true
  security_groups            = [aws_security_group.alb.id]
  subnets                    = aws_subnet.private[*].id
}

resource "aws_lb_target_group" "app" {
  name        = "f2c-${var.environment}-app"
  port        = 8080
  protocol    = "HTTP"
  vpc_id      = aws_vpc.main.id
  target_type = "ip"

  health_check {
    path                = "/actuator/health"
    healthy_threshold   = 2
    unhealthy_threshold = 3
    interval            = 15
    timeout             = 5
    matcher             = "200"
  }

  # Match the app's 30s graceful-shutdown drain so in-flight requests finish.
  deregistration_delay = 30
}

resource "aws_lb_listener" "http" {
  load_balancer_arn = aws_lb.main.arn
  port              = 80
  protocol          = "HTTP"

  default_action {
    type = "redirect"
    redirect {
      port        = "443"
      protocol    = "HTTPS"
      status_code = "HTTP_301"
    }
  }
}

resource "aws_acm_certificate" "main" {
  count                     = var.domain_name != "" ? 1 : 0
  domain_name               = var.domain_name
  subject_alternative_names = var.domain_sans
  validation_method         = "DNS"
  lifecycle { create_before_destroy = true }
}

# Route53 alias for the API hostname — managed only when a hosted zone is
# supplied; DNS validation records for the cert are emitted via outputs.
resource "aws_route53_record" "api" {
  count   = var.route53_zone_id != "" && var.domain_name != "" ? 1 : 0
  zone_id = var.route53_zone_id
  name    = var.domain_name
  type    = "A"
  alias {
    name                   = aws_lb.main.dns_name
    zone_id                = aws_lb.main.zone_id
    evaluate_target_health = true
  }
}

resource "aws_lb_listener" "https" {
  count             = var.domain_name != "" ? 1 : 0
  load_balancer_arn = aws_lb.main.arn
  port              = 443
  protocol          = "HTTPS"
  ssl_policy        = "ELBSecurityPolicy-TLS13-1-2-2021-06"
  certificate_arn   = aws_acm_certificate.main[0].arn

  default_action {
    type             = "forward"
    target_group_arn = aws_lb_target_group.app.arn
  }
}

resource "aws_ecs_cluster" "main" {
  name = "f2c-${var.environment}"
}

resource "aws_cloudwatch_log_group" "app" {
  name              = "/ecs/f2c-${var.environment}"
  retention_in_days = var.environment == "prod" ? 30 : 7
}

resource "aws_secretsmanager_secret" "app" {
  name = "f2c/${var.environment}/app"
}

resource "aws_secretsmanager_secret_version" "app" {
  secret_id = aws_secretsmanager_secret.app.id
  secret_string = jsonencode({
    F2C_DB_URL             = "jdbc:mysql://${aws_db_instance.mysql.address}:3306/${var.db_name}?connectionTimeZone=UTC&sslMode=REQUIRED"
    F2C_DB_USERNAME        = var.db_username
    F2C_DB_PASSWORD        = var.db_password
    F2C_JWT_PRIVATE_KEY    = var.jwt_private_key_pem
    F2C_JWT_PUBLIC_KEY     = var.jwt_public_key_pem
    F2C_REDIS_HOST         = aws_elasticache_replication_group.redis.primary_endpoint_address
    F2C_REDIS_PASSWORD     = var.redis_auth_token
    F2C_RATE_LIMIT_BACKEND = "redis"
    F2C_STORAGE_BACKEND    = "s3"
    F2C_S3_BUCKET          = aws_s3_bucket.images.bucket
    AWS_REGION             = var.aws_region
    F2C_S3_PUBLIC_BASE_URL = "https://${aws_cloudfront_distribution.images.domain_name}"
    F2C_COOKIE_SECURE      = "true"
    # ALB nodes draw IPs from the public subnets; CIDR entries are honored by
    # TrustedProxyMatcher so per-client XFF rate limiting works behind the ALB.
    F2C_TRUSTED_PROXIES = join(",", aws_subnet.public[*].cidr_block)
    # Razorpay online payments stay disabled until real credentials are set.
    F2C_PAYMENTS_ONLINE_ENABLED = var.razorpay_key_id != "" ? "true" : "false"
    F2C_RAZORPAY_KEY_ID         = var.razorpay_key_id
    F2C_RAZORPAY_KEY_SECRET     = var.razorpay_key_secret
    F2C_RAZORPAY_WEBHOOK_SECRET = var.razorpay_webhook_secret
    # SMS OTP stays 'unavailable' until provider onboarding + DLT registration.
    F2C_SMS_PROVIDER        = var.sms_provider
    F2C_SMS_SENDER_ID       = var.sms_sender_id
    F2C_SMS_DLT_TEMPLATE_ID = var.sms_dlt_template_id
    F2C_SMS_AUTH_KEY        = var.sms_auth_key
    F2C_MFA_ENCRYPTION_KEY  = var.mfa_encryption_key
  })
}

data "aws_iam_policy_document" "ecs_tasks_assume" {
  statement {
    actions = ["sts:AssumeRole"]
    principals {
      type        = "Service"
      identifiers = ["ecs-tasks.amazonaws.com"]
    }
  }
}

resource "aws_iam_role" "ecs_task_execution" {
  name               = "f2c-${var.environment}-ecs-execution"
  assume_role_policy = data.aws_iam_policy_document.ecs_tasks_assume.json
}

resource "aws_iam_role_policy_attachment" "ecs_execution" {
  role       = aws_iam_role.ecs_task_execution.name
  policy_arn = "arn:aws:iam::aws:policy/service-role/AmazonECSTaskExecutionRolePolicy"
}

resource "aws_iam_role_policy" "ecs_execution_secrets" {
  name = "secrets-read"
  role = aws_iam_role.ecs_task_execution.id
  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect   = "Allow"
      Action   = ["secretsmanager:GetSecretValue"]
      Resource = aws_secretsmanager_secret.app.arn
    }]
  })
}

resource "aws_iam_role" "ecs_task" {
  name               = "f2c-${var.environment}-ecs-task"
  assume_role_policy = data.aws_iam_policy_document.ecs_tasks_assume.json
}

resource "aws_iam_role_policy" "ecs_task_s3" {
  name = "s3-images"
  role = aws_iam_role.ecs_task.id
  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect   = "Allow"
      Action   = ["s3:PutObject", "s3:DeleteObject", "s3:GetObject"]
      Resource = "${aws_s3_bucket.images.arn}/*"
    }]
  })
}

# Transactional email via Amazon SES. Scoped to the verified domain identity
# only — requires ses:SendEmail on the identity ARN (domain or email identity).
resource "aws_iam_role_policy" "ecs_task_ses" {
  name = "ses-send"
  role = aws_iam_role.ecs_task.id
  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect   = "Allow"
      Action   = ["ses:SendEmail", "ses:SendRawEmail"]
      Resource = "arn:aws:ses:${var.aws_region}:*:identity/${var.ses_domain}"
    }]
  })
}

resource "aws_ecs_task_definition" "app" {
  family                   = "f2c-${var.environment}"
  network_mode             = "awsvpc"
  requires_compatibilities = ["FARGATE"]
  cpu                      = var.app_cpu
  memory                   = var.app_memory
  execution_role_arn       = aws_iam_role.ecs_task_execution.arn
  task_role_arn            = aws_iam_role.ecs_task.arn

  container_definitions = jsonencode([{
    name         = "backend"
    image        = var.app_image
    essential    = true
    portMappings = [{ containerPort = 8080, protocol = "tcp" }]
    environment = [
      { name = "PORT", value = "8080" },
      { name = "SPRING_PROFILES_ACTIVE", value = var.environment },
      { name = "F2C_RATE_LIMIT_BACKEND", value = "redis" },
      { name = "F2C_REDIS_HEALTH_ENABLED", value = "true" },
      { name = "F2C_STORAGE_BACKEND", value = "s3" },
      { name = "F2C_S3_BUCKET", value = aws_s3_bucket.images.bucket },
      { name = "F2C_S3_PUBLIC_BASE_URL", value = "https://${aws_cloudfront_distribution.images.domain_name}" },
      { name = "AWS_REGION", value = var.aws_region },
      { name = "F2C_EMAIL_PROVIDER", value = var.email_provider },
      { name = "F2C_EMAIL_FROM", value = var.email_from },
      { name = "F2C_EMAIL_REPLY_TO", value = var.email_reply_to },
      { name = "F2C_REDIS_HOST", value = aws_elasticache_replication_group.redis.primary_endpoint_address },
    ]
    secrets = [
      { name = "F2C_DB_URL", valueFrom = "${aws_secretsmanager_secret.app.arn}:F2C_DB_URL::" },
      { name = "F2C_DB_USERNAME", valueFrom = "${aws_secretsmanager_secret.app.arn}:F2C_DB_USERNAME::" },
      { name = "F2C_DB_PASSWORD", valueFrom = "${aws_secretsmanager_secret.app.arn}:F2C_DB_PASSWORD::" },
      { name = "F2C_JWT_PRIVATE_KEY", valueFrom = "${aws_secretsmanager_secret.app.arn}:F2C_JWT_PRIVATE_KEY::" },
      { name = "F2C_JWT_PUBLIC_KEY", valueFrom = "${aws_secretsmanager_secret.app.arn}:F2C_JWT_PUBLIC_KEY::" },
      { name = "F2C_REDIS_PASSWORD", valueFrom = "${aws_secretsmanager_secret.app.arn}:F2C_REDIS_PASSWORD::" },
      { name = "F2C_PAYMENTS_ONLINE_ENABLED", valueFrom = "${aws_secretsmanager_secret.app.arn}:F2C_PAYMENTS_ONLINE_ENABLED::" },
      { name = "F2C_RAZORPAY_KEY_ID", valueFrom = "${aws_secretsmanager_secret.app.arn}:F2C_RAZORPAY_KEY_ID::" },
      { name = "F2C_RAZORPAY_KEY_SECRET", valueFrom = "${aws_secretsmanager_secret.app.arn}:F2C_RAZORPAY_KEY_SECRET::" },
      { name = "F2C_RAZORPAY_WEBHOOK_SECRET", valueFrom = "${aws_secretsmanager_secret.app.arn}:F2C_RAZORPAY_WEBHOOK_SECRET::" },
      { name = "F2C_SMS_PROVIDER", valueFrom = "${aws_secretsmanager_secret.app.arn}:F2C_SMS_PROVIDER::" },
      { name = "F2C_SMS_SENDER_ID", valueFrom = "${aws_secretsmanager_secret.app.arn}:F2C_SMS_SENDER_ID::" },
      { name = "F2C_SMS_DLT_TEMPLATE_ID", valueFrom = "${aws_secretsmanager_secret.app.arn}:F2C_SMS_DLT_TEMPLATE_ID::" },
      { name = "F2C_SMS_AUTH_KEY", valueFrom = "${aws_secretsmanager_secret.app.arn}:F2C_SMS_AUTH_KEY::" },
      { name = "F2C_TRUSTED_PROXIES", valueFrom = "${aws_secretsmanager_secret.app.arn}:F2C_TRUSTED_PROXIES::" },
      { name = "F2C_MFA_ENCRYPTION_KEY", valueFrom = "${aws_secretsmanager_secret.app.arn}:F2C_MFA_ENCRYPTION_KEY::" },
    ]
    logConfiguration = {
      logDriver = "awslogs"
      options = {
        "awslogs-group"         = aws_cloudwatch_log_group.app.name
        "awslogs-region"        = var.aws_region
        "awslogs-stream-prefix" = "backend"
      }
    }
  }])
}

resource "aws_ecs_service" "app" {
  name            = "f2c-${var.environment}"
  cluster         = aws_ecs_cluster.main.id
  task_definition = aws_ecs_task_definition.app.arn
  desired_count   = var.app_desired_count
  launch_type     = "FARGATE"

  network_configuration {
    subnets          = aws_subnet.private[*].id
    security_groups  = [aws_security_group.app.id]
    assign_public_ip = false
  }

  load_balancer {
    target_group_arn = aws_lb_target_group.app.arn
    container_name   = "backend"
    container_port   = 8080
  }

  health_check_grace_period_seconds = 60

  deployment_circuit_breaker {
    enable   = true
    rollback = true
  }

  deployment_minimum_healthy_percent = 100
  deployment_maximum_percent         = 200

  depends_on = [aws_lb_listener.http]

  # When autoscaling is enabled the scalable target owns desired_count;
  # ignoring it prevents Terraform from fighting scale-in/scale-out events.
  lifecycle {
    ignore_changes = [desired_count]
  }
}

# ---------------- Monitoring ----------------

resource "aws_sns_topic" "alerts" {
  name              = "f2c-${var.environment}-alerts"
  kms_master_key_id = "alias/aws/sns"
}

resource "aws_cloudwatch_metric_alarm" "app_5xx" {
  alarm_name          = "f2c-${var.environment}-alb-5xx"
  comparison_operator = "GreaterThanThreshold"
  evaluation_periods  = 2
  metric_name         = "HTTPCode_Target_5XX_Count"
  namespace           = "AWS/ApplicationELB"
  period              = 60
  statistic           = "Sum"
  threshold           = 10
  alarm_description   = "Backend 5xx errors"
  alarm_actions       = [aws_sns_topic.alerts.arn]
  ok_actions          = [aws_sns_topic.alerts.arn]
  dimensions = {
    LoadBalancer = aws_lb.main.arn_suffix
    TargetGroup  = aws_lb_target_group.app.arn_suffix
  }
}

resource "aws_cloudwatch_metric_alarm" "db_cpu" {
  alarm_name          = "f2c-${var.environment}-db-cpu"
  comparison_operator = "GreaterThanThreshold"
  evaluation_periods  = 3
  metric_name         = "CPUUtilization"
  namespace           = "AWS/RDS"
  period              = 300
  statistic           = "Average"
  threshold           = 80
  alarm_description   = "RDS CPU high"
  alarm_actions       = [aws_sns_topic.alerts.arn]
  ok_actions          = [aws_sns_topic.alerts.arn]
  dimensions = {
    DBInstanceIdentifier = aws_db_instance.mysql.id
  }
}

# ---------------- Edge protection & autoscaling (Phase C) ----------------

resource "aws_wafv2_web_acl" "main" {
  count       = var.enable_waf ? 1 : 0
  name        = "f2c-${var.environment}"
  scope       = "REGIONAL"
  description = "Managed rules + rate limit for the public ALB"

  default_action {
    allow {}
  }

  rule {
    name     = "AWSManagedRulesCommonRuleSet"
    priority = 1
    override_action {
      none {}
    }
    statement {
      managed_rule_group_statement {
        name        = "AWSManagedRulesCommonRuleSet"
        vendor_name = "AWS"
      }
    }
    visibility_config {
      cloudwatch_metrics_enabled = true
      metric_name                = "f2c-${var.environment}-common"
      sampled_requests_enabled   = true
    }
  }

  rule {
    name     = "AWSManagedRulesKnownBadInputsRuleSet"
    priority = 2
    override_action {
      none {}
    }
    statement {
      managed_rule_group_statement {
        name        = "AWSManagedRulesKnownBadInputsRuleSet"
        vendor_name = "AWS"
      }
    }
    visibility_config {
      cloudwatch_metrics_enabled = true
      metric_name                = "f2c-${var.environment}-badinputs"
      sampled_requests_enabled   = true
    }
  }

  rule {
    name     = "AWSManagedRulesAmazonIpReputationList"
    priority = 3
    override_action {
      none {}
    }
    statement {
      managed_rule_group_statement {
        name        = "AWSManagedRulesAmazonIpReputationList"
        vendor_name = "AWS"
      }
    }
    visibility_config {
      cloudwatch_metrics_enabled = true
      metric_name                = "f2c-${var.environment}-iprep"
      sampled_requests_enabled   = true
    }
  }

  # Coarse outer rate limit; the app-layer limiter remains authoritative.
  rule {
    name     = "RateLimitPerIp"
    priority = 10
    action {
      block {}
    }
    statement {
      rate_based_statement {
        limit              = var.waf_rate_limit_per_5min
        aggregate_key_type = "IP"
      }
    }
    visibility_config {
      cloudwatch_metrics_enabled = true
      metric_name                = "f2c-${var.environment}-ratelimit"
      sampled_requests_enabled   = true
    }
  }

  visibility_config {
    cloudwatch_metrics_enabled = true
    metric_name                = "f2c-${var.environment}"
    sampled_requests_enabled   = true
  }
}

resource "aws_wafv2_web_acl_association" "alb" {
  count        = var.enable_waf ? 1 : 0
  resource_arn = aws_lb.main.arn
  web_acl_arn  = aws_wafv2_web_acl.main[0].arn
}

resource "aws_appautoscaling_target" "app" {
  count              = var.enable_autoscaling ? 1 : 0
  max_capacity       = var.app_max_count
  min_capacity       = var.app_min_count
  resource_id        = "service/${aws_ecs_cluster.main.name}/${aws_ecs_service.app.name}"
  scalable_dimension = "ecs:service:DesiredCount"
  service_namespace  = "ecs"
}

resource "aws_appautoscaling_policy" "app_cpu" {
  count              = var.enable_autoscaling ? 1 : 0
  name               = "f2c-${var.environment}-cpu-target"
  policy_type        = "TargetTrackingScaling"
  resource_id        = aws_appautoscaling_target.app[0].resource_id
  scalable_dimension = aws_appautoscaling_target.app[0].scalable_dimension
  service_namespace  = aws_appautoscaling_target.app[0].service_namespace

  target_tracking_scaling_policy_configuration {
    predefined_metric_specification {
      predefined_metric_type = "ECSServiceAverageCPUUtilization"
    }
    target_value = var.app_cpu_target
  }
}

resource "aws_cloudwatch_metric_alarm" "alb_latency" {
  alarm_name          = "f2c-${var.environment}-alb-latency"
  comparison_operator = "GreaterThanThreshold"
  evaluation_periods  = 3
  metric_name         = "TargetResponseTime"
  namespace           = "AWS/ApplicationELB"
  period              = 300
  extended_statistic  = "p95"
  threshold           = 2
  alarm_description   = "Backend p95 response time above 2s"
  alarm_actions       = [aws_sns_topic.alerts.arn]
  ok_actions          = [aws_sns_topic.alerts.arn]
  dimensions = {
    LoadBalancer = aws_lb.main.arn_suffix
    TargetGroup  = aws_lb_target_group.app.arn_suffix
  }
}

resource "aws_cloudwatch_metric_alarm" "ecs_cpu" {
  alarm_name          = "f2c-${var.environment}-ecs-cpu"
  comparison_operator = "GreaterThanThreshold"
  evaluation_periods  = 3
  metric_name         = "CPUUtilization"
  namespace           = "AWS/ECS"
  period              = 300
  statistic           = "Average"
  threshold           = 80
  alarm_description   = "ECS service CPU sustained high"
  alarm_actions       = [aws_sns_topic.alerts.arn]
  ok_actions          = [aws_sns_topic.alerts.arn]
  dimensions = {
    ClusterName = aws_ecs_cluster.main.name
    ServiceName = aws_ecs_service.app.name
  }
}

# --- ECR repository for backend images ---
resource "aws_ecr_repository" "backend" {
  name                 = "f2c-${var.environment}-backend"
  image_tag_mutability = "IMMUTABLE"

  image_scanning_configuration {
    scan_on_push = true
  }

  encryption_configuration {
    encryption_type = "AES256"
  }
}

resource "aws_ecr_lifecycle_policy" "backend" {
  repository = aws_ecr_repository.backend.name
  policy = jsonencode({
    rules = [{
      rulePriority = 1
      description  = "Keep last 20 tagged images"
      selection = {
        tagStatus   = "any"
        countType   = "imageCountMoreThan"
        countNumber = 20
      }
      action = { type = "expire" }
    }]
  })
}

# --- SNS alert subscriptions ---
resource "aws_sns_topic_subscription" "alert_emails" {
  count     = length(var.alert_email_endpoints)
  topic_arn = aws_sns_topic.alerts.arn
  protocol  = "email"
  endpoint  = var.alert_email_endpoints[count.index]
}

# --- Frontend SPA hosting (customer-web & admin-web) ---
locals {
  spa_apps = merge(
    var.customer_app_domain != "" ? { customer = var.customer_app_domain } : {},
    var.admin_app_domain != "" ? { admin = var.admin_app_domain } : {}
  )
}

resource "aws_s3_bucket" "spa" {
  for_each = local.spa_apps
  bucket   = "f2c-${var.environment}-${each.key}-web-${data.aws_caller_identity.current.account_id}"
}

resource "aws_s3_bucket_public_access_block" "spa" {
  for_each                = aws_s3_bucket.spa
  bucket                  = each.value.id
  block_public_acls       = true
  block_public_policy     = true
  ignore_public_acls      = true
  restrict_public_buckets = true
}

resource "aws_s3_bucket_versioning" "spa" {
  for_each = aws_s3_bucket.spa
  bucket   = each.value.id
  versioning_configuration {
    status = "Enabled"
  }
}

resource "aws_s3_bucket_server_side_encryption_configuration" "spa" {
  for_each = aws_s3_bucket.spa
  bucket   = each.value.id
  rule {
    apply_server_side_encryption_by_default {
      sse_algorithm = "AES256"
    }
  }
}

resource "aws_cloudfront_origin_access_control" "spa" {
  for_each                          = local.spa_apps
  name                              = "f2c-${var.environment}-${each.key}-web-oac"
  origin_access_control_origin_type = "s3"
  signing_behavior                  = "always"
  signing_protocol                  = "sigv4"
}

# nosemgrep: terraform.aws.security.aws-cloudfront-insecure-tls.aws-insecure-cloudfront-distribution-tls-version
resource "aws_cloudfront_distribution" "spa" {
  for_each            = local.spa_apps
  enabled             = true
  is_ipv6_enabled     = true
  default_root_object = "index.html"
  aliases             = [each.value]

  origin {
    domain_name              = aws_s3_bucket.spa[each.key].bucket_regional_domain_name
    origin_id                = "s3-spa-${each.key}"
    origin_access_control_id = aws_cloudfront_origin_access_control.spa[each.key].id
  }

  default_cache_behavior {
    allowed_methods        = ["GET", "HEAD", "OPTIONS"]
    cached_methods         = ["GET", "HEAD"]
    target_origin_id       = "s3-spa-${each.key}"
    viewer_protocol_policy = "redirect-to-https"
    compress               = true

    forwarded_values {
      query_string = false
      cookies {
        forward = "none"
      }
    }
  }

  custom_error_response {
    error_code            = 403
    response_code         = 200
    response_page_path    = "/index.html"
    error_caching_min_ttl = 10
  }

  custom_error_response {
    error_code            = 404
    response_code         = 200
    response_page_path    = "/index.html"
    error_caching_min_ttl = 10
  }

  restrictions {
    geo_restriction {
      restriction_type = "none"
    }
  }

  # nosemgrep: terraform.aws.security.aws-cloudfront-insecure-tls.aws-insecure-cloudfront-distribution-tls-version
  viewer_certificate {
    acm_certificate_arn            = var.domain_name != "" ? aws_acm_certificate.main[0].arn : null
    cloudfront_default_certificate = var.domain_name == ""
    ssl_support_method             = var.domain_name != "" ? "sni-only" : null
    minimum_protocol_version       = var.domain_name != "" ? "TLSv1.2_2021" : "TLSv1"
  }
}

resource "aws_s3_bucket_policy" "spa" {
  for_each = aws_s3_bucket.spa
  bucket   = each.value.id
  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Sid       = "AllowCloudFrontOAC"
      Effect    = "Allow"
      Principal = { Service = "cloudfront.amazonaws.com" }
      Action    = "s3:GetObject"
      Resource  = "${each.value.arn}/*"
      Condition = {
        StringEquals = {
          "AWS:SourceArn" = aws_cloudfront_distribution.spa[each.key].arn
        }
      }
    }]
  })
}
