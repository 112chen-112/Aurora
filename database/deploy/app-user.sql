-- 仅限独立 MySQL 8.0.18+ 教学实例，由管理员在 01–07 完成后运行一次。
-- 使用交互式 mysql 客户端遇错即停。若账户已存在，停止并检查现有配置。
-- 创建语句返回随机口令，单独存入本地运行配置，不要录屏、重定向或提交口令。
CREATE USER 'aurora'@'127.0.0.1' IDENTIFIED BY RANDOM PASSWORD;
GRANT SELECT, INSERT, UPDATE, DELETE ON xiaohashu.* TO 'aurora'@'127.0.0.1';
GRANT SELECT, INSERT, UPDATE, DELETE ON leaf.* TO 'aurora'@'127.0.0.1';
SHOW GRANTS FOR 'aurora'@'127.0.0.1';
