-- Reconstructed migration (schema verified against live database).

CREATE TABLE product_imports (
  id bigint NOT NULL AUTO_INCREMENT,
  file_name varchar(255) NOT NULL,
  status varchar(20) NOT NULL DEFAULT 'PENDING',
  total_rows int DEFAULT NULL,
  success_rows int DEFAULT NULL,
  failed_rows int DEFAULT NULL,
  preview_json longtext,
  error_report_url varchar(500) DEFAULT NULL,
  created_by bigint DEFAULT NULL,
  created_at datetime(6) NOT NULL,
  completed_at datetime(6) DEFAULT NULL,
  PRIMARY KEY (id),
  KEY fk_imports_user (created_by),
  CONSTRAINT fk_imports_user FOREIGN KEY (created_by) REFERENCES users (id),
  CONSTRAINT chk_imports_status CHECK ((status in (_utf8mb4'PENDING',_utf8mb4'PROCESSING',_utf8mb4'COMPLETED',_utf8mb4'FAILED')))
) ENGINE=InnoDB AUTO_INCREMENT=2 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;;
