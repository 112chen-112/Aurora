-- 使用应用账户建立新 TCP 连接后执行，只读。
SELECT CURRENT_USER() AS effective_account;
SHOW GRANTS;
SELECT COUNT(*) AS public_notes FROM xiaohashu.v_note_interactions;
SELECT COUNT(*) AS allocation_rows FROM leaf.leaf_alloc;
