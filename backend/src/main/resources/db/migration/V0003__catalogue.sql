-- Reconstructed migration (schema verified against live database).

CREATE TABLE categories (
  id bigint NOT NULL AUTO_INCREMENT,
  parent_id bigint DEFAULT NULL,
  name varchar(150) NOT NULL,
  slug varchar(150) NOT NULL,
  image_url varchar(500) DEFAULT NULL,
  sort_order int NOT NULL DEFAULT '0',
  is_active tinyint(1) NOT NULL DEFAULT '1',
  created_at datetime(6) NOT NULL,
  updated_at datetime(6) NOT NULL,
  version bigint NOT NULL DEFAULT '0',
  PRIMARY KEY (id),
  UNIQUE KEY uk_categories_slug (slug),
  KEY idx_categories_parent (parent_id),
  CONSTRAINT fk_categories_parent FOREIGN KEY (parent_id) REFERENCES categories (id)
) ENGINE=InnoDB AUTO_INCREMENT=6 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;;

CREATE TABLE tax_classes (
  id bigint NOT NULL AUTO_INCREMENT,
  name varchar(100) NOT NULL,
  rate decimal(5,2) NOT NULL,
  is_active tinyint(1) NOT NULL DEFAULT '1',
  created_at datetime(6) NOT NULL,
  updated_at datetime(6) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_tax_classes_name (name),
  CONSTRAINT chk_tax_rate CHECK (((rate >= 0) and (rate <= 100)))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;;

CREATE TABLE products (
  id bigint NOT NULL AUTO_INCREMENT,
  category_id bigint NOT NULL,
  tax_class_id bigint DEFAULT NULL,
  sku varchar(100) NOT NULL,
  slug varchar(200) DEFAULT NULL,
  name varchar(200) NOT NULL,
  description text,
  base_unit varchar(30) NOT NULL,
  custom_unit_label varchar(50) DEFAULT NULL,
  is_active tinyint(1) NOT NULL DEFAULT '1',
  is_featured tinyint(1) NOT NULL DEFAULT '0',
  track_by_variant tinyint(1) NOT NULL DEFAULT '0',
  search_keywords varchar(500) DEFAULT NULL,
  created_at datetime(6) NOT NULL,
  updated_at datetime(6) NOT NULL,
  version bigint NOT NULL DEFAULT '0',
  PRIMARY KEY (id),
  UNIQUE KEY uk_products_sku (sku),
  UNIQUE KEY uk_products_slug (slug),
  KEY fk_products_tax_class (tax_class_id),
  KEY idx_products_category (category_id),
  KEY idx_products_active (is_active),
  CONSTRAINT fk_products_category FOREIGN KEY (category_id) REFERENCES categories (id),
  CONSTRAINT fk_products_tax_class FOREIGN KEY (tax_class_id) REFERENCES tax_classes (id)
) ENGINE=InnoDB AUTO_INCREMENT=517 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;;

CREATE TABLE product_variants (
  id bigint NOT NULL AUTO_INCREMENT,
  product_id bigint NOT NULL,
  name varchar(150) NOT NULL,
  unit varchar(30) DEFAULT NULL,
  unit_quantity decimal(12,3) DEFAULT NULL,
  base_unit_quantity decimal(12,3) DEFAULT NULL,
  sort_order int NOT NULL DEFAULT '0',
  sku varchar(100) NOT NULL,
  attributes json DEFAULT NULL,
  is_active tinyint(1) NOT NULL DEFAULT '1',
  created_at datetime(6) NOT NULL,
  updated_at datetime(6) NOT NULL,
  version bigint NOT NULL DEFAULT '0',
  PRIMARY KEY (id),
  UNIQUE KEY uk_product_variants_sku (sku),
  KEY idx_variants_product (product_id),
  CONSTRAINT fk_variants_product FOREIGN KEY (product_id) REFERENCES products (id) ON DELETE CASCADE
) ENGINE=InnoDB AUTO_INCREMENT=16 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;;

CREATE TABLE product_images (
  id bigint NOT NULL AUTO_INCREMENT,
  product_id bigint NOT NULL,
  variant_id bigint DEFAULT NULL,
  image_url varchar(500) NOT NULL,
  alt_text varchar(255) DEFAULT NULL,
  sort_order int NOT NULL DEFAULT '0',
  is_primary tinyint(1) NOT NULL DEFAULT '0',
  created_at datetime(6) NOT NULL,
  PRIMARY KEY (id),
  KEY fk_images_variant (variant_id),
  KEY idx_images_product (product_id),
  CONSTRAINT fk_images_product FOREIGN KEY (product_id) REFERENCES products (id) ON DELETE CASCADE,
  CONSTRAINT fk_images_variant FOREIGN KEY (variant_id) REFERENCES product_variants (id) ON DELETE SET NULL
) ENGINE=InnoDB AUTO_INCREMENT=400 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;;
