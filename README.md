# TripMate

> 面向普通游客的 **AI 智能旅行规划助手**：用自然语言说清需求，AI 结合真实地点、天气等外部数据生成结构化行程草稿，经业务校验与用户确认后，沉淀为可调整、可追溯版本的正式旅行计划。

<p>
  <img src="https://img.shields.io/badge/Java-21-ED8B00?style=flat-square&logo=openjdk&logoColor=white" alt="Java 21">
  <img src="https://img.shields.io/badge/Spring_Boot-4.2-6DB33F?style=flat-square&logo=springboot&logoColor=white" alt="Spring Boot">
  <img src="https://img.shields.io/badge/Spring_AI-6DB33F?style=flat-square&logo=spring&logoColor=white" alt="Spring AI">
  <img src="https://img.shields.io/badge/MyBatis--Plus-3.5-009688?style=flat-square" alt="MyBatis-Plus">
  <img src="https://img.shields.io/badge/MySQL-8.0-4479A1?style=flat-square&logo=mysql&logoColor=white" alt="MySQL">
  <img src="https://img.shields.io/badge/Vue_3-4FC08D?style=flat-square&logo=vuedotjs&logoColor=white" alt="Vue 3">
  <img src="https://img.shields.io/badge/status-开发中-orange?style=flat-square" alt="开发中">
</p>

## 为什么做这个项目

普通 AI 聊天式旅行规划有三个问题：产出是一段看完即弃的文本、事实信息（开放时间/价格/距离）可能由模型编造、改一次就要重新对话。TripMate 把这条链路产品化：

- **AI 提议**：需求分析、景点推荐、行程规划、行程调整四个职责独立的 Skill，由单 Agent 编排；
- **系统校验**：日期/天数、景点数量、预算等确定性规则由 Java 业务层判定，不交给大模型；
- **用户确认**：AI 产出先是标注清楚的草稿，确认后才成为正式计划，绝不直接覆盖；
- **版本可追溯**：每次调整生成新版本，历史可查看、可恢复，恢复本身也生成新版本。

## 核心闭环

```mermaid
flowchart LR
    A[自然语言需求] --> B[需求分析<br/>缺失/冲突则追问]
    B --> C[景点推荐<br/>偏好 + 外部实时信息]
    C --> D[行程规划<br/>生成草稿]
    D --> E[Java 业务校验]
    E --> F{用户确认}
    F -->|提出修改| D
    F -->|确认| G[正式计划 · 新版本]
    G -->|自然语言调整| D
```

## 功能规划

| 功能 | 说明 | 状态 |
|---|---|---|
| 账号与数据隔离 | 注册/登录、JWT 鉴权、计划按用户隔离（越权统一 404） | ✅ 已实现 |
| 旅行计划管理 | 分页列表、创建、详情、更新、删除 | ✅ 已实现 |
| AI 旅行规划 | 自然语言需求 → 单城市多日行程草稿（需求分析/景点推荐/行程规划 Skill） | 🚧 开发中 |
| 行程调整与版本 | 自然语言调整生成新草稿，确认后生成新版本，历史可看可恢复 | 🚧 契约已定义 |
| 目的地推荐 | 不确定去哪时，按出发城市/时间/预算推荐候选目的地 | 📋 规划中 |
| 个性化推荐 | 基于用户主动提供或确认的偏好推荐（可查/改/删） | 📋 规划中 |
| 旅行足迹与相册 | 城市/省份点亮地图、照片与文字记忆 | 📋 规划中 |

> 第一阶段只支持中国大陆单城市深度游。MVP 以「规划 → 确认 → 调整 → 版本」闭环优先。

## 技术栈

| 类别 | 技术 |
|---|---|
| 后端 | Java 21 · Spring Boot 4.2 · Spring AI · MyBatis-Plus · Spring Security / JWT |
| 数据库 | MySQL 8.0（utf8mb4） |
| 大模型 | DeepSeek API（计划接入） |
| 外部信息 | MCP 工具接入 · 高德地图 · 和风天气（计划接入） |
| 前端 | Vue 3 + TypeScript + Vite + Element Plus（规划中） |
| 架构 | 模块化单体 · 单 Agent 编排多 Skill · 草稿/正式双态 · 双版本体系（计划版本 / Agent 配置版本） |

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

## 设计原则

1. **事实不靠模型编造**：开放时间、价格、位置等来自外部数据源并二次校验；
2. **确定性规则归 Java**：预算计算、权限、数据校验不交给大模型；
3. **草稿与正式分离**：未经用户确认的 AI 产出不进入正式数据；
4. **偏好只认用户确认**：不凭一次行为认定长期偏好，且可查看、修改、删除；
5. **克制架构**：不引入不必要的微服务与复杂 Multi-Agent。

## 文档

- [CLAUDE.md](CLAUDE.md)：产品定位、核心业务规则、技术架构与当前开发状态
- [DEVELOPMENT.md](DEVELOPMENT.md)：环境准备、启动方式、鉴权约定与常见问题
