# TripMate

> **AI 智能旅行规划与足迹记录助手**——前后端分离的 Web 应用，面向普通游客，第一阶段主要面向中国大陆用户，支持单城市深度游。
>
> 用户通过自然语言提交旅行需求，系统完成需求分析、景点推荐与行程规划，生成行程草稿；经 Java 业务校验与用户确认后，成为正式旅行计划，后续调整以版本方式保留与恢复。

<p>
  <img src="https://img.shields.io/badge/Java-21-ED8B00?style=flat-square&logo=openjdk&logoColor=white" alt="Java 21">
  <img src="https://img.shields.io/badge/Spring_Boot-4.2.0-6DB33F?style=flat-square&logo=springboot&logoColor=white" alt="Spring Boot 4.2.0">
  <img src="https://img.shields.io/badge/Spring_AI-6DB33F?style=flat-square&logo=spring&logoColor=white" alt="Spring AI">
  <img src="https://img.shields.io/badge/DeepSeek-API-4D6BFE?style=flat-square" alt="DeepSeek">
  <img src="https://img.shields.io/badge/MyBatis--Plus-3.5.18-009688?style=flat-square" alt="MyBatis-Plus">
  <img src="https://img.shields.io/badge/MySQL-8.0-4479A1?style=flat-square&logo=mysql&logoColor=white" alt="MySQL">
  <img src="https://img.shields.io/badge/Vue_3-4FC08D?style=flat-square&logo=vuedotjs&logoColor=white" alt="Vue 3">
  <img src="https://img.shields.io/badge/status-开发中-orange?style=flat-square" alt="开发中">
</p>

## 核心功能

| 功能 | 说明 | 状态 |
|---|---|---|
| 账号与数据隔离 | 注册/登录、JWT 鉴权、旅行计划按用户隔离 | ✅ 已实现 |
| 旅行计划管理 | 计划列表、创建、详情、更新、删除 | ✅ 后端已实现 |
| AI 旅行规划 | 自然语言需求 → 需求分析（必要时追问）→ 景点推荐 → 单城市多日行程草稿 | 🚧 开发中 |
| 行程调整与版本管理 | 自然语言修改行程生成新草稿，确认后生成新版本，历史可查看、可恢复 | 🚧 开发中 |
| 目的地推荐 | 按出发城市、可支配时间与预算给出候选目的地及理由，选定后再进入规划 | 📋 MVP 后 |
| 个性化推荐 | 结合用户主动提供或确认的旅行偏好与外部实时信息推荐景点与行程 | 📋 MVP 后 |
| 旅行足迹地图 | 记录到访城市与省份，支持省份点亮与地图展示 | 📋 MVP 后 |
| 旅行记忆相册 | 记录旅行照片与文字，逐步完善旅行记忆 | 📋 MVP 后 |

## 核心业务闭环

```mermaid
flowchart LR
    A[用户需求输入] --> B[需求分析<br/>缺失/冲突则追问]
    B --> C[景点推荐<br/>偏好 + 外部实时信息]
    C --> D[行程规划<br/>生成草稿]
    D --> E[Java 业务校验]
    E --> F{用户确认}
    F -->|提出修改| D
    F -->|确认| G[正式保存 · 新版本]
    G -->|自然语言调整| D
    G --> H[个性化推荐]
```

## 架构设计

模块化单体架构，单 Agent 编排多个职责明确的 Skill，不引入不必要的微服务与复杂 Multi-Agent：

| 组件 | 职责 |
|---|---|
| Skill | 具体专业任务：需求分析、景点推荐、行程规划、行程调整 |
| `TravelAgentService` | Skill 调用与流程编排 |
| MCP | 外部工具接入（地图、天气等实时信息） |
| `PlanningService` | 业务流程、数据校验与持久化 |
| Java 业务层 | 确定性规则：业务校验、预算计算、权限判断、数据一致性 |

职责边界：**AI** 负责需求理解、景点推荐、规划建议与行程调整；**Java 后端**负责业务规则、数据校验、预算计算、权限判断和数据持久化。用户确认前，AI 生成的行程仅作为草稿，不直接覆盖正式计划。

## 技术栈

| 类别 | 技术 |
|---|---|
| 后端语言 | Java 21 |
| 后端框架 | Spring Boot 4.2.0 |
| AI 框架 | Spring AI |
| 大语言模型 | DeepSeek API |
| ORM | MyBatis-Plus 3.5.18.1（唯一 ORM） |
| 数据库 | MySQL 8.0.12 |
| 缓存 | Redis（按需接入） |
| 前端框架 | Vue 3 + TypeScript + Vite |
| UI 组件库 | Element Plus |
| AI 工具协议 | MCP |
| 地图服务 | 高德地图（计划接入） |
| 天气服务 | 和风天气（计划接入） |
| 构建工具 | Maven |
| 部署 | Docker（计划接入） |

## 产品原则

1. **草稿与正式分离**：未经用户确认的 AI 产出不进入正式数据，目的地推荐未被采纳前不生成计划；
2. **确定性规则归 Java**：预算计算、权限与数据校验不交给大模型；预算允许为空（待估算），不用 0 或编造数字占位；
3. **偏好只认用户确认**：偏好可查看、修改、删除，不凭一次行为认定长期偏好；
4. **克制架构**：模块化单体 + 单 Agent 编排多 Skill。

## 项目结构

```text
TripMate/
├── CLAUDE.md        # 项目协作规范：产品定位、业务规则、架构与开发状态
├── DEVELOPMENT.md   # 开发环境与运行说明
└── backend/         # Spring Boot 后端工程
    └── src/
        ├── main/java/com/tripmate/
        ├── main/resources/
        └── test/
```

## 快速开始

环境要求：JDK 21、Maven 3.9+、MySQL 8.0。完整步骤见 [DEVELOPMENT.md](DEVELOPMENT.md)。

```bash
# 1. 创建数据库并执行建表脚本
mysql -u root -p -e "CREATE DATABASE tripmate DEFAULT CHARACTER SET utf8mb4;"
mysql -u root -p tripmate < backend/src/main/resources/db/schema.sql

# 2. 准备本地配置（复制模板后填入本机账号口令）
cp backend/src/main/resources/application-local.example.yaml \
   backend/src/main/resources/application-local.yaml

# 3. 启动后端
cd backend
mvn spring-boot:run

# 4. 验证
curl http://localhost:8080/api/health
# TripMate backend is running!
```

## 文档

- [CLAUDE.md](CLAUDE.md)：产品定位、核心业务规则、技术架构与当前开发状态
- [DEVELOPMENT.md](DEVELOPMENT.md)：环境准备、启动方式、鉴权约定与常见问题
