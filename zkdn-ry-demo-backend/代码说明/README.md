# zkdn-ry-demo 脚手架维护说明

记录日期：2026-10-25（北京时间）。适用于同级的 `zkdn-ry-demo-backend` 与 `zkdn-ry-demo-web`。

## 接手时先读什么

| 文档 | 内容 |
|---|---|
| [01-系统现状与改动清单](01-系统现状与改动清单.md) | 四个目录关系、源码提交、架构、逐文件定制差异、不能覆盖的配置 |
| [02-若依上游更新与合并流程](02-若依上游更新与合并流程.md) | 先更源码、再合脚手架；三方判断、删除与冲突处理、验收和回退 |
| [03-环境编译打包启动部署](03-环境编译打包启动部署.md) | 本机 JDK、Maven、Node、pnpm，开发与生产构建、启动、代理和常见问题 |
| [04-数据库与可选功能](04-数据库与可选功能.md) | 35 表边界、admin 初始化、增量 SQL、SnailJob / SnailAI 后续启用 |
| [05-创建新系统与交接规范](05-创建新系统与交接规范.md) | 从脚手架派生新系统、环境隔离、Git、后续 AI 工作顺序 |
| [06-核查结果与维护台账](06-核查结果与维护台账.md) | 证据、核验范围、已知待适配项、每次升级记录模板 |
| [07-账号凭据配置位置与源码差异](07-账号凭据配置位置与源码差异.md) | MySQL / Redis 密码位置、其他密钥是否继承上游、数据库配置与构建产物中的凭据副本 |
| [上游同步基线](基线/上游同步基线-2026-10-25.json) | 当前四个目录有效文件的 SHA-256、上游提交与排除规则，不含配置正文 |
| [检查上游差异工具](工具/检查上游差异.cjs) | 只读比较基线、当前上游和当前脚手架；默认只打印文件名和状态 |

## 这套代码的定位

`RuoYi-Vue-Plus`、`plus-ui` 保存若依框架源码；`zkdn-ry-demo-*` 是在源码上修改了项目标识和运行配置的通用脚手架。以后先更新前两者，再把审查后的增量合入脚手架；新业务系统再从脚手架派生。

本轮字节比对发现：后端有效文件 945 个，其中 8 个不同；前端上游 409 个、脚手架 411 个，其中 3 个配置不同，另有 2 个自动生成声明文件。没有发现 Java / Vue 业务源码定制。这里的“上游”特指当前本地源码目录，不宣称所有文件均为远端原版，也不推断最初拷贝的历史版本。

数据库采用用户确认的现状：只导入 `ry_vue.sql` 24 表与 `ry_workflow.sql` 11 表，共 35 表，admin 数据完整。`ry_job.sql`、`ry_ai.sql` 未导入，不作为当前系统启动前提。

## 开发快速入口

在当前工作区使用 project-restart 的 restart-project.ps1，指定工作区根目录并带 -All -Build。服务定义见 [工作区运行配置](../../.ai/project-runtime.json)，启动入口和验证位置见第 03 篇第 9 节。

当前核实的工具组合：**Node.js 24.14.1、pnpm 10.34.5、JDK 21.0.12.1、Maven 3.9.12**。完整安装路径、项目允许范围、npm / Git / PowerShell 版本和主要框架版本见 [环境版本明细](03-环境编译打包启动部署.md#1-环境要求与本机情况)。机器默认 Java 仍为 1.8.0_202，执行后端命令前要明确切换到项目 JDK。

后端根目录为 `D:\我的文档\01-共享交付部\AI转型\AI全栈转型-系统脚手架\zkdn-ry-demo-backend`；前端根目录为 `D:\我的文档\01-共享交付部\AI转型\AI全栈转型-系统脚手架\zkdn-ry-demo-web`。以下分别在两个 PowerShell 窗口执行；已有服务时先确认端口归属，避免重复启动。

```powershell
# 后端：明确使用本机已找到的 JDK 21，仅影响当前终端
Set-Location -LiteralPath 'D:\我的文档\01-共享交付部\AI转型\AI全栈转型-系统脚手架\zkdn-ry-demo-backend'
$env:JAVA_HOME = 'D:\Program\jdk\jdk-21.0.12.1'
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
$env:JAVA_TOOL_OPTIONS = '-Dfile.encoding=UTF-8 -Dsun.stdout.encoding=UTF-8 -Dsun.stderr.encoding=UTF-8'
.\mvnw.cmd '-Pdev,gen' -pl ruoyi-admin -am clean package
if ($LASTEXITCODE -ne 0) { throw '后端打包失败，请检查 Maven 输出' }
java -Dfile.encoding=UTF-8 -Duser.timezone=Asia/Shanghai -jar .\ruoyi-admin\target\zkdn-ry-demo-backend.jar --spring.profiles.active=dev
```

```powershell
# 前端：首次或锁文件变化后安装依赖
Set-Location -LiteralPath 'D:\我的文档\01-共享交付部\AI转型\AI全栈转型-系统脚手架\zkdn-ry-demo-web'
pnpm install --frozen-lockfile
if ($LASTEXITCODE -ne 0) { throw '前端依赖安装失败' }
pnpm dev
```

浏览器进入 `http://localhost:3001/`；开发请求保留 `/zkdn-demo`，转发到 `http://localhost:8080/zkdn-demo/...`。数据库和 Redis 连接本机。先在 Windows「服务」中确认 MySQL57、Redis 已启动。已初始化的库无需再次导入 SQL。

## 需要记住的当前边界

- 两份脚手架目前没有 `.git`，不能直接 `git pull`，也不能假定存在共同祖先；本次提供独立同步基线。
- 当前终端的默认 Java / Maven 使用 Java 8；项目编译目标是 Java 21。JDK 21 已找到，须按上面显式选择。
- 2026-12-03 复核：生产前端前缀已为 `/zkdn-demo`，与后端一致；历史基线记录的是 `/intel-found`。生产 DB / Redis 仍是源码默认连接，Nginx 上游模板仍需适配，见第 03 篇。
- 旧 `ry.sh`、`ry.bat`、主服务 `Dockerfile` 还引用 `ruoyi-admin.jar`，实际产物已改名。不能直接认定这些模板可用。
- SnailJob、SnailAI 主开关关闭，但 SnailAI OpenAPI 子开关和 MCP 服务端仍开启；“不用 SnailAI”不代表所有 AI 相关配置均关闭。

本机开发库初始化及前后端构建、启动的验证结果见 [工作区 ACP](../../.ai/index.md)。
