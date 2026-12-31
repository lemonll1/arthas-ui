# Web Console

## 桌面进程中控

使用自包含的 `arthas-ui.jar` 时，可以不传 PID 启动桌面进程中控：

```bash
java -jar arthas-ui.jar
```

也可以显式指定 `--hub`：

```bash
java -jar arthas-ui.jar --hub
```

中控会显示当前机器上的 Java 进程及 PID。点击“连接并打开 UI”后，程序会自动附加目标进程，复用已有的 Arthas 端口，或为不同进程分配空闲端口，然后打开该进程对应的 Arthas UI。点击“刷新进程”可以重新扫描进程列表。

关闭中控窗口或正常退出时，中控会自动停止由它新建的 Arthas 挂载，目标 JVM 会继续运行。中控不会停止复用的外部 Arthas 实例。若中控异常终止，下次启动时会自动清理其遗留的挂载记录。

## 停止 Arthas 挂载

Web UI 侧栏底部提供“停止挂载”按钮。确认后，当前目标 JVM 中的 Arthas 服务会被停止，所有诊断页面和服务连接都会断开，但目标 JVM 本身不会被关闭。操作完成后可以安全关闭页面。

## 语言切换

Web 控制台默认使用中文，可在页面右上角切换中文和 English。选择会保存在浏览器本地存储中，刷新页面后继续生效。

界面文案采用面向开发者的自然表达：操作说明和提示会翻译，`class`、`ClassLoader`、`JVM`、`GC` 等术语以及 `watch`、`trace`、`jad` 等命令名保持原样。

## 通过浏览器连接 arthas

Arthas 目前支持 Web Console，用户在 attach 成功之后，可以直接访问：[http://127.0.0.1:8563/](http://127.0.0.1:8563/)。

可以填入 IP，远程连接其它机器上的 arthas。

![](/images/web-console-local.png)

::: warning
默认情况下，arthas 只 listen 127.0.0.1，所以如果想从远程连接，则可以使用 `--target-ip`参数指定 listen 的 IP，更多参考`-h`的帮助说明。
注意会有安全风险，考虑下面的 tunnel server 的方案。
:::

- 在 Web Console 复制粘贴快捷键参考： [https://github.com/alibaba/arthas/issues/1056](https://github.com/alibaba/arthas/issues/1056)

::: tip
3.5.4 版本后，在 Web Console 可以鼠标右键复制粘贴。
:::

## scrollback URL 参数

::: tip
3.5.5 版本后支持
:::

默认 Web Console 支持向上回滚的行数是 1000。可以在 URL 里用`scrollback`指定。比如

[http://127.0.0.1:8563/?scrollback=3000](http://127.0.0.1:8563/?scrollback=3000)

## 使用 arthas tunnel server 连接远程 arthas

参考：[Arthas Tunnel](tunnel.md)
