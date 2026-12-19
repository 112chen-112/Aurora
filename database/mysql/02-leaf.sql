-- Reconstructed from MySQL 8.0.27 InnoDB metadata. Use a fresh development instance.
SET NAMES utf8mb4;
CREATE DATABASE IF NOT EXISTS `leaf` CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE `leaf`;

CREATE TABLE IF NOT EXISTS `leaf_alloc` (
  `biz_tag` varchar(128) NOT NULL DEFAULT '',
  `max_id` bigint NOT NULL DEFAULT 1,
  `step` int NOT NULL,
  `description` varchar(256) DEFAULT NULL,
  `update_time` timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`biz_tag`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
