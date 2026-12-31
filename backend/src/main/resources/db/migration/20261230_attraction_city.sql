-- =============================================================
-- 迁移：attraction 增加 city（所属城市）
-- 适用：已用旧版 schema.sql 初始化的数据库，只需执行一次；空库不要执行
-- 原因：景点推荐必须按城市筛选候选景点，缺少 city 会导致跨城市推荐
-- =============================================================

-- 已有数据无法推断城市，先给默认空串满足 NOT NULL，再由种子脚本或人工回填
ALTER TABLE attraction
  ADD COLUMN city VARCHAR(50) NOT NULL DEFAULT '' COMMENT '所属城市，推荐时按城市筛选候选景点' AFTER name;

ALTER TABLE attraction
  ADD INDEX idx_attraction_city (city);
