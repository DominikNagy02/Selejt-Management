-- V8__restrict_order_and_task_line_deletes.sql
-- Enforce ON DELETE RESTRICT on delivery_order_lines and task_lines for consistent audit/integrity protection.

ALTER TABLE delivery_order_lines DROP FOREIGN KEY fk_do_lines_order;
ALTER TABLE delivery_order_lines
    ADD CONSTRAINT fk_do_lines_order FOREIGN KEY (delivery_order_id) REFERENCES delivery_orders (id) ON DELETE RESTRICT;

ALTER TABLE task_lines DROP FOREIGN KEY fk_task_lines_task;
ALTER TABLE task_lines
    ADD CONSTRAINT fk_task_lines_task FOREIGN KEY (task_id) REFERENCES tasks (id) ON DELETE RESTRICT;
