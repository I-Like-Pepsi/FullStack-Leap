---
acp-version: "3.9"
file-type: index
domain: root
module: root
created: 2026-10-25
updated: 2026-12-03
inherit: none
---

# 后端上下文入口

本目录为若依派生脚手架，当前维护资料统一放 [代码说明](../代码说明/README.md)。

在完整工作区中，继续加载 [工作区 ACP](../../.ai/index.md)、[技术规范](../../.ai/tech-spec.md)、[用户约束](../../.ai/custom-rules.md)。本入口只是路由，不另维护事实副本。

若单独复制后端，`代码说明` 随后端一并保留；重新创建目标项目自己的 ACP，修正本文件的外部链接。更新代码、配置、SQL、环境、运行方式或重要排查结论时，必须同步 ACP 与说明。

本机 MySQL 5.7 Windows 服务的配置和验证见 [本机 MySQL 5.7 Windows 服务](../代码说明/03-环境编译打包启动部署.md#本机-mysql-57-windows-服务)。

本机 Redis 6.2.24 的安装、手动启动方式与验证结果见 [本机 Redis Windows 服务](../代码说明/03-环境编译打包启动部署.md#本机-redis-windows-服务)。
