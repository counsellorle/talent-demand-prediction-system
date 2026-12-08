-- P1 / REQ-17 / INV-06：口令摘要由裸 SHA-256（64 字符）升级为 PBKDF2（含盐与迭代次数）。
-- 新摘要形如 pbkdf2$60000$<盐>$<摘要>，约 78 字符，原 CHAR(64) 放不下；
-- 存量 64 位十六进制摘要无需回填——登录校验仍兼容，首次登录成功后自动改写为 PBKDF2。
ALTER TABLE sys_account
    MODIFY COLUMN password_hash VARCHAR(128) NOT NULL COMMENT '口令摘要：PBKDF2$迭代$盐$摘要；存量兼容 SHA-256 十六进制（登录后自动升级）';

ALTER TABLE sys_user
    MODIFY COLUMN password_hash VARCHAR(128) NOT NULL COMMENT '口令摘要：PBKDF2$迭代$盐$摘要；存量兼容 SHA-256 十六进制（登录后自动升级）';
