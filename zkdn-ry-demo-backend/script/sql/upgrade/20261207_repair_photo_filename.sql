-- 全新环境先执行 20261207_repair.sql。已有维修模块的环境仅需执行本迁移。
-- 历史照片无原始文件名，保留 NULL，由界面按图片类型显示通用名称。
ALTER TABLE repair_photo
    ADD COLUMN original_filename VARCHAR(255) NULL COMMENT '现场照片原始文件名，仅供展示';
