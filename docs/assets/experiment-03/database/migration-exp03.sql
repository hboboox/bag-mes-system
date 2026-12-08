-- Optional one-time migration only for an isolated copy of an Experiment 02 schema.
-- A fresh installation using schema.sql already contains this change.
ALTER TABLE scheduling_task
  DROP CHECK ck_task_status,
  ADD CONSTRAINT ck_task_status CHECK (status IN ('PENDING','CANCELLED','COMPLETED'));
