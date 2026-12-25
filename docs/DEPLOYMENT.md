# 运行与部署

## 本地演示

默认`demo`配置使用H2文件数据库，数据库为空时初始化示例数据与演示账号。只监听`127.0.0.1`，适合本人电脑展示。

打包后在项目目录运行：

```bash
java -Duser.timezone=Asia/Shanghai -jar target/shanjian-campus-0.1.0.jar
```

不要把包含公开演示密码的数据库复制为正式数据库。

## MySQL配置（尚未完成MySQL实测）

准备独立MySQL 8数据库和最小权限应用账号，数据库使用`utf8mb4`。账号需要初始建表权限；正式演进时应引入Flyway等版本迁移工具，关闭启动时自动建表。

在部署平台的秘密配置中设置以下变量，不要提交真实密码：

| 变量 | 用途 |
| --- | --- |
| `SPRING_PROFILES_ACTIVE=mysql` | 显式关闭默认demo配置 |
| `DB_URL` | JDBC连接，例如`jdbc:mysql://localhost:3306/shanjian?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai` |
| `DB_USER` / `DB_PASSWORD` | MySQL应用账号 |
| `BOOTSTRAP_ADMIN_PASSWORD` | 空库首次创建admin所用密码，至少12字符；启动后从环境移除 |
| `COOKIE_SECURE=true` | 正式环境Cookie仅走HTTPS |
| `PORT` | 后端端口，默认8080 |

通过HTTPS反向代理连接后端，保持后端与数据库仅私网可达。当前单实例会话存在应用进程内，不能直接扩为多实例；后续先接入共享会话。

本地通过HTTP测试MySQL配置时可临时在该测试进程设置`COOKIE_SECURE=false`；该设置不能用于公网环境。

MySQL模式只初始化管理员，不会自动创建菜品或商户。管理员可维护菜品，商户/管理方账号配置仍需后续账号管理功能。不要直接把demo模式用于公网来绕过初始化。

## 公网发布前的工程事项

当前是本地MVP：需补齐登录/注册/上传限流、真实身份核验、密码恢复、内容治理、图片存储配额与清理、权限变更后的会话失效、结构化监控、自动备份与恢复验证。确定数据保留和隐私政策，并完成SQL方言与真实依赖测试。

原文档的500人在线、100人并发提交、接口P95≤500ms等指标尚未在目标环境验证。不要仅依据本机功能测试对外宣称达到性能承诺。

## 常见问题

- **端口占用**：换用`PORT=8081`，或停止自己此前启动的项目进程；不要结束不明进程。
- **JAVA_HOME错误**：Windows优先使用`start.ps1`，它从PATH中的Java读取真实安装目录。
- **首次构建缓慢**：Maven需要下载依赖，检查与Maven中央仓库的网络连接；不要关闭TLS验证。
- **数据库被占用**：同一H2文件库只运行一个应用实例。后台演示服务未停止时不要再次启动同目录的应用。
- **登录后久置无法提交**：会话闲置2小时失效，重新登录；已登录状态不能只凭页面旧昵称判断。
- **要部署到GitHub Pages**：Pages无法运行Java程序，需要另选支持Java进程和数据库的运行环境。
