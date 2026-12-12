-- =============================================================
-- 一次性迁移：让已有的 tripmate 库与最新 schema.sql 对齐
-- 适用对象：已经执行过旧版 schema.sql 的本地/测试 MySQL 库
-- 空库初始化请直接执行 db/schema.sql，不要执行本脚本
-- 执行方式：
--   mysql -u root -p tripmate < backend/src/main/resources/db/migration/20261211_planning_alignment.sql
-- 说明：
--   1. 需求快照由 JSON 改为 TEXT：H2 与 MySQL 对 JSON 列的语义不一致，
--      统一存 JSON 文本，由应用层序列化/反序列化
--   2. 版本表允许 source_session_id 为空（手工恢复历史版本的场景），
--      并补充 change_reason 记录变更原因
--   3. 同一会话允许确认出多个版本，因此删除 source_session_id 唯一索引
--   4. 删除计划/用户时级联删除规划会话与版本
-- =============================================================

ALTER TABLE planning_session
  MODIFY COLUMN original_requirement TEXT COMMENT '原始需求快照（JSON 文本）';
ALTER TABLE planning_session
  MODIFY COLUMN current_requirement TEXT COMMENT '当前需求快照（JSON 文本）';
ALTER TABLE planning_revision
  MODIFY COLUMN requirement_snapshot TEXT COMMENT '需求快照（JSON 文本）';

ALTER TABLE itinerary_version
  MODIFY COLUMN source_session_id BIGINT DEFAULT NULL COMMENT '生成该版本的规划会话 ID；手工恢复历史版本时为 NULL';
ALTER TABLE itinerary_version
  ADD COLUMN change_reason VARCHAR(255) DEFAULT NULL COMMENT '版本变更原因，如“恢复自 V1”' AFTER source_session_id;

ALTER TABLE itinerary_version DROP INDEX uk_source_session_id;
CREATE INDEX idx_itinerary_version_source_session ON itinerary_version (source_session_id);

ALTER TABLE planning_session DROP FOREIGN KEY fk_planning_session_user;
ALTER TABLE planning_session
  ADD CONSTRAINT fk_planning_session_user
    FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE ON UPDATE CASCADE;

ALTER TABLE planning_session DROP FOREIGN KEY fk_planning_session_travel_plan;
ALTER TABLE planning_session
  ADD CONSTRAINT fk_planning_session_travel_plan
    FOREIGN KEY (travel_plan_id) REFERENCES travel_plan (id) ON DELETE CASCADE ON UPDATE CASCADE;

ALTER TABLE itinerary_version DROP FOREIGN KEY fk_itinerary_version_source_session;
ALTER TABLE itinerary_version
  ADD CONSTRAINT fk_itinerary_version_source_session
    FOREIGN KEY (source_session_id) REFERENCES planning_session (id) ON DELETE CASCADE ON UPDATE CASCADE;
