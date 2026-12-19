-- ============================================================
-- 墨坊 InkForge 数据库一次性初始化脚本（任务 M0-3）
-- 执行方式：用具备建库建用户权限的账号（如 root）在 MySQL 8 中执行本文件。
--   方式一（GUI）：Navicat/DBeaver 打开执行；
--   方式二（命令行）：mysql -u root -p < init-database.sql
-- 安全约定（NFR-7 / 任务 M0-3）：
--   1. 应用密码不写入任何代码/配置文件，执行前替换下方 REPLACE_WITH_APP_PASSWORD；
--   2. 应用运行时通过环境变量 INKFORGE_DB_PWD 注入该密码。
-- ============================================================

CREATE DATABASE IF NOT EXISTS inkforge
  DEFAULT CHARACTER SET utf8mb4
  COLLATE utf8mb4_unicode_ci;

CREATE USER IF NOT EXISTS 'inkforge'@'localhost'
  IDENTIFIED BY 'REPLACE_WITH_APP_PASSWORD';

GRANT ALL PRIVILEGES ON inkforge.* TO 'inkforge'@'localhost';

FLUSH PRIVILEGES;