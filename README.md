# Arthas UI

> 基于 Alibaba Arthas 的桌面化、学习型 JVM 诊断工作台。

Arthas UI 在保留 Arthas 原有命令、attach 能力与独立 ClassLoader 架构的基础上，增加了本地 Java 进程中控、引导式学习页面、命令实验室、结构化结果视图以及中英文界面，并打包为可直接运行的单文件 `arthas-ui.jar`。

## 功能特性

- **桌面进程中控**：自动扫描本机 Java 进程及 PID，点击即可附加目标进程并打开对应的 Arthas UI；支持复用已有 Arthas 端口，或为不同进程分配空闲端口。中控退出时会自动停止由它启动的 Arthas 挂载，避免残留。
- **引导式学习首页**：一键执行 JVM 快速检查，展示版本、内存、线程、Class 加载和死锁摘要，并给出下一步分析入口。
- **命令实验室**：直接输入 Arthas 命令，自动为 `version`、`jvm`、`thread`、`sysprop`、`sysenv`、`jad` 等结果生成可读视图，同时保留原始 JSON、超时控制和执行历史。
- **完整诊断入口**：提供线程、Watch、Trace、TT、Monitor、Profiler、JAD、ClassLoader、MBean、Heap Dump、VMTool、OGNL 等页面。
- **中英文切换**：默认中文，可在页面右上角切换中文 / English；选择保存在浏览器本地存储中。`class`、`ClassLoader`、`JVM`、`GC` 等术语与 `watch`、`trace`、`jad` 等命令保持原样，不强行汉化。
- **单文件运行**：`arthas-ui.jar` 内嵌 Arthas Core、Agent、Spy、Client、脚本运行库、async-profiler 和最新 Web UI，无需另外安装 Arthas。
- **兼容 Arthas**：保留原有 CLI 参数、命令模型、HTTP API 以及 Linux / macOS / Windows 支持。

## 快速开始

运行环境需要 JDK 8+。桌面进程中控需要图形桌面环境。

### 启动进程中控

不传 PID 启动自包含 JAR 时，会打开本机 Java 进程中控：

```bash
java -jar arthas-ui.jar
```

也可以显式指定 `--hub`：

```bash
java -jar arthas-ui.jar --hub
```

中控会列出当前机器上的 Java 进程及 PID。点击“连接并打开 UI”后，程序会自动附加目标进程，并在新窗口中打开对应 Arthas UI。点击“刷新进程”可以重新扫描。

关闭中控窗口或正常退出中控时，程序会自动停止所有由该中控新建的 Arthas 挂载。目标 JVM 会继续运行；复用的外部 Arthas 实例不会被停止。如果中控异常终止，下次打开中控时会自动识别并清理遗留的挂载记录。

### 直接指定 PID

```bash
java -jar arthas-ui.jar <pid>
```

默认会启动 Web UI 并打开浏览器。常用参数：

Web UI 的侧栏底部提供“停止挂载”按钮。确认后会停止当前目标 JVM 中的 Arthas 服务并断开诊断页面，但不会关闭目标 JVM。

```bash
# 只输出地址，不自动打开浏览器
java -jar arthas-ui.jar <pid> --no-browser

# 沿用 Arthas 交互式终端，不启动 Web UI
java -jar arthas-ui.jar <pid> --terminal

# 指定端口
java -jar arthas-ui.jar <pid> --http-port 8563 --telnet-port -1
```

完整参数可执行：

```bash
java -jar arthas-ui.jar --help
```

## 获取可执行 JAR

构建完成后，成品位于：

```text
ui-bundle/target/arthas-ui.jar
```

运行：

```bash
java -jar ui-bundle/target/arthas-ui.jar
```

## 从源码构建

### 1. 构建前端

```bash
cd web-ui/arthasWebConsole
npm install
npm run build:ui
cd ../../..
```

### 2. 构建自包含 JAR

Windows：

```powershell
.\mvnw.cmd -pl "!arthas-vmtool,ui-bundle" -am clean package -DskipTests "-Dweb.ui.frontend.skip=true"
```

Linux / macOS：

```bash
./mvnw -pl '!arthas-vmtool,ui-bundle' -am clean package -DskipTests -Dweb.ui.frontend.skip=true
```

`-Dweb.ui.frontend.skip=true` 会复用上一步生成的 `web-ui/arthasWebConsole/dist/ui`，避免 Maven 再次下载 Node/Yarn 和重复构建前端。

### 3. 验证

```bash
# 前端类型检查与生产构建
cd web-ui/arthasWebConsole && npm run build:ui && cd ../../..

# 启动、嵌入包和进程中控测试
./mvnw -pl boot -am test

# JAR 启动检查
java -jar ui-bundle/target/arthas-ui.jar --help
```

## 项目结构

| 路径 | 说明 |
| --- | --- |
| `boot/` | Arthas 启动器；新增 `ProcessHub`（进程中控）和 `EmbeddedBundle`（内嵌运行时解压） |
| `ui-bundle/` | 将运行时与 Web UI 组装为单文件 `arthas-ui.jar` |
| `web-ui/arthasWebConsole/` | Vue 3 + TypeScript 的 Web 控制台 |
| `web-ui/.../src/views/Home.vue` | 学习型首页与快速体检 |
| `web-ui/.../src/views/CommandLab.vue` | 命令实验室 |
| `web-ui/.../src/i18n.ts` | 中英文切换与本地持久化 |
| `core/`、`agent/`、`spy/` 等 | Arthas 原有诊断内核与运行时 |
| `site/docs/` | 中英文文档站 |

## 语言策略

Web 控制台默认中文，右上角提供“中文 / EN”切换。语言选择保存在 `localStorage` 的 `arthas.ui.locale.v1` 中。

翻译遵循“界面自然、术语保留”的原则：操作按钮、提示和说明文字使用自然中文或英文；`class`、`ClassLoader`、`JVM`、`GC`、`Thread` 等专业术语以及 Arthas 命令名保持原样。

## 项目描述

Arthas UI 是基于 Alibaba Arthas 的桌面化、学习型 JVM 诊断工作台，提供本地 Java 进程中控、命令实验室、结构化结果展示与中英文界面，让 JVM 诊断和 Arthas 学习更直观。

## 安全说明

Arthas 会附加并诊断本机 JVM。默认仅监听 `127.0.0.1`，请勿将 Web Console 或管理端口直接暴露到不可信网络。远程连接和生产环境使用前，请先阅读上游安全说明。

## 上游与许可

本项目基于 [Alibaba Arthas](https://github.com/alibaba/arthas) 二次开发，遵循 Apache License 2.0，详见 [LICENSE](LICENSE)。

- 上游英文 README：[README_UPSTREAM.md](README_UPSTREAM.md)
- 上游中文 README：[README_UPSTREAM_CN.md](README_UPSTREAM_CN.md)
- Arthas 官方文档：https://arthas.aliyun.com/doc/
- Web Console 文档：[中文](site/docs/doc/web-console.md) / [English](site/docs/en/doc/web-console.md)

上游 Arthas 的速度、稳定性和类加载隔离能力属于原项目及其贡献者；本项目仅扩展 UI、桌面启动体验与自包含分发方式。

## English Overview

Arthas UI is a desktop-oriented, learning-focused workbench built on Alibaba Arthas. It adds a local Java process hub, a guided diagnostic home page, a structured Command Lab, and a persistent Chinese/English interface while preserving Arthas commands, terminology, and runtime isolation.

```bash
java -jar arthas-ui.jar          # open the desktop process hub
java -jar arthas-ui.jar --hub    # explicitly open the process hub
java -jar arthas-ui.jar <pid>    # attach and open the Web UI
```

The standalone jar is produced at `ui-bundle/target/arthas-ui.jar`.
