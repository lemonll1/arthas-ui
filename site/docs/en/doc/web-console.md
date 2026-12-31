# Web Console

## Desktop process hub

When using the self-contained `arthas-ui.jar`, launch the desktop process hub without a PID:

```bash
java -jar arthas-ui.jar
```

You can also open it explicitly with `--hub`:

```bash
java -jar arthas-ui.jar --hub
```

The hub lists the Java processes and PIDs on the local machine. Clicking "Connect and open UI" attaches to that process, reuses an existing Arthas port or allocates a free port for another process, and opens the corresponding Arthas UI. Use "Refresh processes" to scan the process list again.

Closing or normally exiting the hub stops every Arthas mount that it created while leaving the target JVM running. Existing Arthas instances reused by the hub are not stopped. If the hub terminates abnormally, its leftover mount records are cleaned up the next time the hub starts.

## Stop an Arthas mount

The bottom of the Web UI sidebar includes a "Stop mount" action. After confirmation, Arthas is stopped in the current target JVM and all diagnostic pages and service connections are disconnected. The target JVM itself keeps running, and the page can then be closed safely.

## Language switching

The Web Console uses Chinese by default. Use the language control in the upper-right corner to switch between Chinese and English. The selection is stored in browser local storage and is restored after a refresh.

Interface text is translated naturally for developers: instructions and prompts are localized, while terms such as `class`, `ClassLoader`, `JVM`, and `GC`, as well as commands such as `watch`, `trace`, and `jad`, remain unchanged.

## Connect arthas through the browser

Arthas supports the Web Console. After attach success, the user can access: [http://127.0.0.1:8563/](http://127.0.0.1:8563/).

The user can fill in the IP and connect the remote arthas on other machines.

![](/images/web-console-local.png)

::: warning
By default, arthas only listens to `127.0.0.1`, so if you want to connect from a remote, you can use the `--target-ip` parameter to specify the IP. See the help description for `-h` for more information.
:::

If you have suggestions for the Web Console, please leave a message here: [https://github.com/alibaba/arthas/issues/15](https://github.com/alibaba/arthas/issues/15)

- Copy and paste shortcut keys in Web Console: [https://github.com/alibaba/arthas/issues/1056](https://github.com/alibaba/arthas/issues/1056)

::: tip
Since 3.5.4, you can right-click to copy and paste in the Web Console.
:::

## scrollback URL parameters

::: tip
Since 3.5.5
:::

By default, the number of rows that the Web Console supports to roll back upwards is 1000. It can be specified with `scrollback` in the URL. for example

[http://127.0.0.1:8563/?scrollback=3000](http://127.0.0.1:8563/?scrollback=3000)

## Connect remote arthas through arthas tunnel server

Reference: [Arthas Tunnel](tunnel.md)
