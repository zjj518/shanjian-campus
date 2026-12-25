# 膳见校园 · Shanjian Campus

**今天，也要好好吃饭。** 一个由大学软件工程课程设计发展而来的校园食堂评价 Web 应用。

以一道菜为评价单位，让学生找到食堂里的好味道，让商户收到具体反馈，让管理方有序审核并查看统计。

当前版本 **v0.1.0** 已实现可运行的业务闭环，适合本地演示、课程答辩和继续开发。它不是原设计报告全部功能的完成版，也尚未完成公网生产验收。

## 已实现

- 响应式发现页：关键词、食堂、分类筛选，以及价格/评分排序。
- 菜品详情、近30天评分与口碑榜；少于5条评价不展示均分、不进入评分榜。
- 学生注册、登录、退出；四角色服务端授权：学生、商户、食堂管理方、系统管理员。
- 1～5星评价、10～500字正文、单张JPG/PNG实拍；先审核再公开。
- 每日有效评价限制、提交幂等、24小时修改与撤回。
- 管理员通过/驳回评价，记录理由；食堂管理方只能处理授权食堂。
- 商户只读取和回复本档口评价；24小时内每条评价最多回复3次。
- 举报、商户申诉、管理员处理、隐藏/恢复评价与操作记录。
- 菜品添加、编辑和下架；授权范围内的统计与CSV导出。
- 文件数据库持久化：重启后保留自己创建的数据。

## 5分钟启动

需要 **JDK 17及以上**，首次构建需要联网。项目自带 Maven Wrapper，不需要另装 Maven、Node.js 或数据库。

### Windows

进入项目文件夹，双击 **`启动项目.cmd`**；或者在 PowerShell 中执行：

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\start.ps1
```

脚本会根据 `java` 自动修正当前进程的 `JAVA_HOME`，不会修改系统环境变量。首次下载依赖可能需要数分钟。看到 `Started CampusApplication` 后访问：

**http://127.0.0.1:8080**

### macOS / Linux

```bash
chmod +x mvnw
./mvnw spring-boot:run
```

按 `Ctrl+C` 停止。默认仅监听本机，服务不会自动开放到校园网或公网。

### 演示账号

仅在默认 `demo` 模式的全新数据库中初始化。页面中的角色按钮可以自动填入：

| 角色 | 账号 | 密码 | 数据范围 |
| --- | --- | --- | --- |
| 学生 | student | Student123! | 自己的评价 |
| 商户 | merchant | Merchant123! | 第一食堂·禾香小炒 |
| 食堂管理方 | manager | Manager123! | 第一食堂 |
| 系统管理员 | admin | Admin123! | 全部食堂 |

附带3个食堂、6个档口、12道菜和96条历史演示评价。演示数据在页面有醒目标识，历史评价使用的账号已禁用。**这些密码是公开的本地演示凭据，不能用于公网部署。**

普通注册只创建学生账号，暂未接入校园邮箱/统一身份认证；学号格式校验不等于真实身份认证。演示时使用虚构学号。

## 推荐演示顺序

1. 用 `student` 登录，在发现页选择宫保鸡丁盖饭并提交评价。
2. 在“我的评价”确认状态是待审核，公开详情暂不显示这条新评价。
3. 退出，用 `admin` 登录，进入“工作台→待审核评价”，填写理由并通过。
4. 用 `merchant` 登录，在工作台回复刚才的评价。
5. 打开“经营统计”：评价数与回复率同步变化；CSV可用Excel打开。
6. 回到菜品详情核对公开内容；可继续演示举报、申诉、隐藏与恢复。

## 构建和测试

```powershell
# Windows：自动定位JDK并运行全部检查
powershell -NoProfile -ExecutionPolicy Bypass -File .\start.ps1 -Test

# JAVA_HOME 已正确配置时
.\mvnw.cmd verify
java -jar target/shanjian-campus-0.1.0.jar
```

```bash
# macOS / Linux
./mvnw verify
java -jar target/shanjian-campus-0.1.0.jar
```

集成测试使用独立H2内存数据库，不会改变本地演示库。报告位于 `target/surefire-reports/`。GitHub Actions 工作流会在推送后测试 JDK 17/21/25；工作流尚未上传执行，本地实测记录见 [docs/TEST-RESULTS.md](docs/TEST-RESULTS.md)。

## 技术与目录

Java 17目标字节码、Spring Boot 3.5、Spring Security、Spring JDBC；原生HTML/CSS/JavaScript；H2本地文件库，MySQL可选配置。

```text
src/main/java/cn/shanjian/
  CampusApplication.java   启动入口
  SecurityConfig.java      会话认证、CSRF、角色入口和安全响应头
  CampusService.java       状态迁移、范围校验、事务与统计
  ApiController.java       JSON接口
  MediaController.java     图片校验、存储和访问控制
  SeedData.java            演示数据与可选管理员初始化
  ApiErrors.java           统一错误响应
src/main/resources/
  static/                  浏览器界面
  schema.sql               可重复执行的初始表结构
  application*.yml         本地/MySQL配置
src/test/                  集成测试
docs/                      设计取舍、接口和实测记录
.github/workflows/ci.yml   自动构建与测试
```

## 数据与配置

- `data/`：本地H2文件库。`uploads/`：上传的图片。两者均不提交Git。
- 备份本地数据时先停止应用，再复制这两个目录；不要在服务运行时直接改数据库文件。
- `PORT`：端口，默认8080。端口冲突时可设置为8081。
- `SERVER_ADDRESS`：默认127.0.0.1。修改监听地址之前，先完成访问控制与部署配置。
- 切换到干净环境应使用新的工作目录或新的数据库路径，不要删除有用的评价数据。
- 浏览器会话闲置2小时过期。若页面保留很久后提示登录过期，重新登录后再操作。

MySQL模式及公网部署前需要完成的工作见 [docs/DEPLOYMENT.md](docs/DEPLOYMENT.md)。

## 与课程设计的关系

本仓库交付的是可验证的第一阶段实现。为降低启动门槛，暂用单应用、会话认证和实时SQL统计，没有伪装成已完成Redis、云机审、JWT、多实例、批量导入或校园认证。规则调整与待实现功能见 [docs/DESIGN-DECISIONS.md](docs/DESIGN-DECISIONS.md)。

原课程文档含团队个人信息，未自动复制到代码仓库。若需要一同公开，先整理可公开版本。

## GitHub仓库

公开仓库：[zjj518/shanjian-campus](https://github.com/zjj518/shanjian-campus)。获取源码：

```bash
git clone https://github.com/zjj518/shanjian-campus.git
cd shanjian-campus
```

第一次推送使用GitHub官方登录流程或系统凭据管理器，不要把Token写入代码或README。**GitHub Pages只能托管静态页面，不能直接运行本项目的Java后端。** 代码上传与在线部署是两个步骤。

## 后续开发

- [ ] 校园邮箱认证、账号管理和密码找回
- [ ] 回复内容审核、云内容安全接口与审核通知
- [ ] 真正的游标分页、批量导入、Excel/PDF月报
- [ ] 数据库迁移、MySQL专项集成测试、Redis缓存与共享会话
- [ ] 登录/上传限流、孤立图片清理、自动备份和可观测性
- [ ] 目标负载压测、移动设备真机测试和公网部署验收

发布前由项目成员确定开源许可证；当前未代替作者选择授权条款。
