# surl-service — 短链接生成服务

## 概述

基于 **Spring Boot 1.5.4 + Redis + PostgreSQL** 的短链接生成与跳转服务。使用 Redis 原子递增生成唯一 ID，再转换为 62 进制短码（Base62），支持批量生成（≤50）、重复 URL 复用、访问计数和 302 重定向。

## 技术栈

| 组件 | 版本 |
|---|---|
| Spring Boot | 1.5.4.RELEASE |
| MyBatis | 1.3.0 |
| PostgreSQL | — |
| Redis (Jedis) | — |
| Java | 1.8 |
| Guava | 21.0 |
| FastJSON | 1.2.1 |

## 架构

```
客户端
  │
  ▼
ShortUrlController (REST API)
  │
  ├─► ShortUrlService (业务逻辑)
  │       ├─► Sredis (Redis 客户端, Jedis 连接池)
  │       └─► UrlsDao (MyBatis Mapper)
  ├─► TaskService (异步线程池, 32 线程)
  └─► Slog (日志封装)
```

### 核心流程

**生成短链**
1. 验证 access_token 和 URL 合法性
2. 查 Redis（key=原始URL），一天内相同的 URL 返回相同短码
3. 通过 INCR 从 Redis 递增获取 ID → 62 进制编码 → 6 位短码
4. 写入 Redis（短码→原始URL，TTL=10 天）+ 异步落库（PostgreSQL）

**短链跳转** `GET /s/{code}`
1. 查 Redis（key=短码），命中则 302 跳转 + 刷新 TTL
2. Redis 未命中则查 PostgreSQL，同步写回 Redis
3. 异步自增 frequency（点击计数）

### 请求流程图

```
                   生成短链 (GET /s/gen)
 ┌─────────────────────────────────────────────────────┐
 │  ① 校验 access_token 与 URL 格式                     │
 │  ② Redis: GET(url) → 已有短码？返回缓存               │
 │  ③ Redis: INCR(surl_index) → 获取唯一 ID             │
 │  ④ long2H62(ID) → 6 位 62 进制短码                    │
 │  ⑤ Redis: SET(code→url, TTL=10d)                     │
 │  ⑥ Redis: SET(url→code, TTL=1d)   /* 一天内去重 */   │
 │  ⑦ 异步批量插入 PostgreSQL                             │
 └─────────────────────────────────────────────────────┘

                   跳转 (GET /s/{code})
 ┌─────────────────────────────────────────────────────┐
 │  ① Redis: GET(code) → 命中则 302 跳转 + 续 TTL      │
 │  ② 未命中 → 查 PostgreSQL → 写回 Redis (TTL=10d)    │
 │  ③ 异步: frequency+1，更新 status='click'            │
 └─────────────────────────────────────────────────────┘
```

## API

### 生成短链

```
GET /s/gen?access_token={token}&url_long={url1}&url_long={url2}
```

**参数**
- `access_token` (必填) — 鉴权令牌，当前值 `2.005IvWNGoAN9dD586707c2a90CCEPa`
- `url_long` (必填，可重复) — 原始长 URL，每次最多 50 个

**响应示例**
```json
{
  "status": 200,
  "code": "0",
  "data": [
    {"url_short": "s.topzedu.com/Q2o", "url_long": "http://163.com", "type": "0", "result": "true"},
    {"url_short": "s.topzedu.com/A1b", "url_long": "http://baidu.com", "type": "0", "result": "true"}
  ]
}
```

### 跳转短链

```
GET /s/{code}
```
返回 **302 Found**，Location 头部指向原始 URL。
未找到返回 JSON 错误。

### 查询点击次数

```
GET /s/times/{code}
```

**响应示例**
```json
{"status":200,"code":"0","data":42}
```

## 部署

### 配置

配置文件 `application.yml` 支持 dev / test / prod 三套 profile。

**关键配置项**
| 配置项 | 说明 | 默认值 |
|---|---|---|
| spring.redis.host | Redis 地址 | 192.168.1.2 (dev) / 127.0.0.1 (prod) |
| spring.redis.port | Redis 端口 | 6380 |
| spring.datasource.url | PostgreSQL 连接 | jdbc:postgresql://192.168.1.2:5432/ms (dev) |
| shorturl.incrkey | Redis 递增 key 名 | surl_index |
| shorturl.http_prefix | 短链接域名前缀 | s.topzedu.com/ |
| spiderdt.task-thread-nums | 异步线程池大小 | 32 |

### 构建与运行

```bash
# 打包
mvn clean install -Dmaven.test.skip=true

# 运行（默认 dev 环境）
java -jar target/url-0.0.1.jar

# 指定环境
java -jar target/url-0.0.1.jar --spring.profiles.active=prod
```

### 数据库

使用 PostgreSQL Schema `shorturl`，建表 SQL 见 `src/main/resources/sql/surl-service.sql`：

```sql
create SCHEMA IF NOT EXISTS shorturl;
create table if NOT EXISTS shorturl.urls(
  id          SERIAL PRIMARY KEY,
  code        VARCHAR(6) NOT NULL UNIQUE,
  org_url     VARCHAR(512) NOT NULL,
  create_time VARCHAR(19) NOT NULL DEFAULT to_char(now(), 'YYYY-MM-DD HH24:MI:SS'),
  update_time VARCHAR(19) NOT NULL DEFAULT to_char(now(), 'YYYY-MM-DD HH24:MI:SS'),
  status      VARCHAR(10) NOT NULL DEFAULT 'OK',
  frequency   integer NOT NULL DEFAULT 0
);
```

> 注意：DDL 中 `frequency` 列前缺少逗号，实际运行前需修复为 `status VARCHAR(10) NOT NULL DEFAULT 'OK', frequency integer NOT NULL DEFAULT 0`

## 项目结构

```
surl-service/
├── pom.xml
├── run.sh                        # 打包 + scp 部署脚本
├── src/main/java/com/fivebit/
│   ├── UrlApplication.java       # 启动类
│   ├── controller/
│   │   └── ShortUrlController.java   # REST API 路由
│   ├── service/
│   │   └── ShortUrlService.java      # 核心业务逻辑
│   ├── dao/
│   │   └── UrlsDao.java              # MyBatis Mapper 接口
│   ├── entity/
│   │   └── UrlsEntity.java           # 数据实体
│   ├── components/
│   │   ├── Sredis.java               # Jedis 连接池 + Redis 操作
│   │   └── Slog.java                 # 日志封装（组件版）
│   ├── tasks/
│   │   ├── TaskService.java          # 异步线程池管理
│   │   └── DelayTask.java            # 延迟任务抽象
│   ├── filters/
│   │   ├── AppException.java         # 业务异常
│   │   └── GlobalExceptionHandler.java  # 全局异常处理
│   └── utils/
│       ├── Utils.java                # 工具类：62进制编码、URL校验
│       ├── Constants.java            # 常量
│       ├── Jlog.java                 # 日志封装（静态版）
│       └── Jdate.java                # 日期工具
├── src/main/resources/
│   ├── application.yml               # 多环境配置
│   ├── logback-spring.xml            # 日志配置
│   ├── mybatis/mybatis-config.xml    # MyBatis 全局配置
│   ├── mapper/UrlsDao.xml            # SQL 映射
│   └── sql/surl-service.sql          # 建表 DDL
└── src/test/java/
    └── UrlApplicationTests.java
```

## 设计要点

1. **短码生成** — Redis INCR 发号器保证全局唯一，62 进制编码兼容 6 位以内长码
2. **容量** — 6 位 62 进制（62^6 ≈ 568 亿），远超使用需求
3. **去重** — 1 天内相同 URL 返回相同短码（Redis TTL=1 天）
4. **高可用** — Redis 兜底，PostgreSQL 持久化；SPOF 在 Redis，可通过 Redis Sentinel 提高
5. **批量写入** — MyBatis foreach + ON CONFLICT ... DO UPDATE（PostgreSQL UPSERT）
6. **异步任务** — ScheduledExecutorService 32 线程池，异步落库与更新计数
7. **安全** — access_token 简单校验（硬编码），可扩展为 JWT/OAuth2

## 注意事项

- 当前 access_token 为硬编码，生产环境需替换为动态鉴权
- 日志路径 /tmp/logs/，保留 30 天
- 配置文件含示例密码（xxx/xxxxxx），需替换
- run.sh 中部署目标 IP 为 191.168.1.92（疑似笔误，application.yml 中为 192.168.1.5）
- 服务监听 8906 端口，需确认生产环境安全策略
- DDL 中 frequency 列前缺少逗号，需修复

## 许可证

内部使用，未经授权不得分发。

---

_Generated from code analysis on 2026-06-17_
