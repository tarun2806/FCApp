-- Support chat: outlet linkage, message kinds/attachments, read tracking,
-- and an explicit status-transition audit trail. Additive only.

ALTER TABLE support_tickets
  ADD COLUMN store_id bigint DEFAULT NULL AFTER order_id,
  ADD COLUMN last_message_at datetime(6) DEFAULT NULL AFTER resolved_at,
  ADD KEY idx_tickets_store (store_id,status),
  ADD CONSTRAINT fk_tickets_store FOREIGN KEY (store_id) REFERENCES stores (id);

ALTER TABLE support_ticket_messages
  ADD COLUMN kind varchar(20) NOT NULL DEFAULT 'MESSAGE' AFTER is_staff,
  ADD COLUMN attachment_url varchar(500) DEFAULT NULL AFTER body,
  ADD COLUMN customer_read_at datetime(6) DEFAULT NULL AFTER attachment_url,
  ADD COLUMN staff_read_at datetime(6) DEFAULT NULL AFTER customer_read_at,
  ADD KEY idx_stm_ticket_kind (ticket_id,kind,id);

CREATE TABLE support_ticket_status_history (
  id bigint NOT NULL AUTO_INCREMENT,
  ticket_id bigint NOT NULL,
  from_status varchar(20) DEFAULT NULL,
  to_status varchar(20) NOT NULL,
  actor_id bigint DEFAULT NULL,
  actor_kind varchar(10) NOT NULL DEFAULT 'SYSTEM',
  note varchar(300) DEFAULT NULL,
  created_at datetime(6) NOT NULL,
  PRIMARY KEY (id),
  KEY idx_stsh_ticket (ticket_id,id),
  CONSTRAINT fk_stsh_ticket FOREIGN KEY (ticket_id) REFERENCES support_tickets (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
