-- =============================================================
-- 种子数据：杭州候选景点
-- 使用场景：景点推荐与行程规划 Skill 只能从库内候选景点中选择 attractionId，
--          以此避免模型编造不存在的景点（确认草稿时会校验景点必须存在）
-- 执行：mysql -u root -p tripmate < backend/src/main/resources/db/data/seed_attractions.sql
-- 说明：
--   1. 脚本可重复执行：按唯一索引 (provider, provider_poi_id) 覆盖更新
--   2. provider = 'seed' 表示人工录入的种子数据，坐标为近似值；
--      后续接入高德 MCP 后应以真实 POI 数据替换
-- =============================================================

INSERT INTO attraction (name, city, address, longitude, latitude, provider, provider_poi_id)
VALUES ('西湖', '杭州', '杭州市西湖区', 120.148000, 30.246000, 'seed', 'seed-hz-xihu'),
       ('灵隐寺', '杭州', '杭州市西湖区法云弄1号', 120.101000, 30.241000, 'seed', 'seed-hz-lingyinsi'),
       ('雷峰塔', '杭州', '杭州市西湖区南山路15号', 120.149000, 30.231000, 'seed', 'seed-hz-leifengta'),
       ('河坊街', '杭州', '杭州市上城区河坊街', 120.169000, 30.239000, 'seed', 'seed-hz-hefangjie'),
       ('西溪国家湿地公园', '杭州', '杭州市西湖区天目山路518号', 120.070000, 30.270000, 'seed', 'seed-hz-xixi'),
       ('宋城', '杭州', '杭州市西湖区之江路148号', 120.092000, 30.167000, 'seed', 'seed-hz-songcheng'),
       ('龙井村', '杭州', '杭州市西湖区龙井村', 120.115000, 30.220000, 'seed', 'seed-hz-longjingcun'),
       ('拱宸桥', '杭州', '杭州市拱墅区桥弄街', 120.142000, 30.320000, 'seed', 'seed-hz-gongchenqiao')
ON DUPLICATE KEY UPDATE name = VALUES(name),
                        city = VALUES(city),
                        address = VALUES(address),
                        longitude = VALUES(longitude),
                        latitude = VALUES(latitude);
