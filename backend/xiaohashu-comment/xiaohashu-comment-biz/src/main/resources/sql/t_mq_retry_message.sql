CREATE TABLE IF NOT EXISTS `t_mq_retry_message` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键ID',
  `biz_type` varchar(64) NOT NULL COMMENT '业务类型',
  `topic` varchar(128) NOT NULL COMMENT 'MQ topic',
  `message_key` varchar(64) NOT NULL COMMENT '消息幂等键',
  `payload` text NOT NULL COMMENT '消息体',
  `status` tinyint NOT NULL DEFAULT '0' COMMENT '状态: 0待重试 1发送中 2成功 3死亡',
  `retry_count` int NOT NULL DEFAULT '0' COMMENT '补偿重试次数',
  `next_retry_time` datetime NOT NULL COMMENT '下次重试时间',
  `last_error` varchar(512) DEFAULT NULL COMMENT '最后一次错误信息',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_message_key` (`message_key`),
  KEY `idx_status_next_retry_time` (`status`,`next_retry_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='MQ发送失败补偿消息表';
