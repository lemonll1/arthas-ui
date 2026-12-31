package com.taobao.arthas.boot;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.net.URI;
import java.security.CodeSource;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Set;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.UIManager;

import com.taobao.arthas.common.SocketUtils;

/**
 * Desktop launcher that lists local Java processes and connects to a selected
 * process by opening its Arthas UI.
 */
final class ProcessHub {
    private static final int DEFAULT_HTTP_PORT = 8563;
    private static final int DYNAMIC_PORT_MIN = 12000;
    private static final int DEFAULT_MAX_PROCESS_OUTPUT = 16 * 1024;

    private ProcessHub() {
    }

    static boolean isDesktopSupported() {
        try {
            return !GraphicsEnvironment.isHeadless();
        } catch (Throwable e) {
            return false;
        }
    }

    static boolean shouldOpenHub(int argumentCount, boolean embeddedBundle, boolean desktopSupported) {
        return argumentCount == 0 && embeddedBundle && desktopSupported;
    }

    static boolean open() {
        if (!isDesktopSupported()) {
            return false;
        }
        final Throwable[] failure = new Throwable[1];
        try {
            Runnable show = new Runnable() {
                @Override
                public void run() {
                    try {
                        try {
                            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
                        } catch (Throwable ignored) {
                            // Keep the default Swing look and feel.
                        }
                        new HubFrame().setVisible(true);
                    } catch (Throwable e) {
                        failure[0] = e;
                    }
                }
            };
            if (SwingUtilities.isEventDispatchThread()) {
                show.run();
            } else {
                SwingUtilities.invokeAndWait(show);
            }
            return failure[0] == null;
        } catch (Throwable e) {
            failure[0] = e;
            return false;
        }
    }

    static List<String> buildConnectionCommand(String javaExecutable, File applicationLocation, long pid,
                    int httpPort) {
        List<String> command = new ArrayList<String>();
        command.add(javaExecutable);
        if (applicationLocation != null && applicationLocation.isFile()
                        && applicationLocation.getName().endsWith(".jar")) {
            command.add("-jar");
            command.add(applicationLocation.getAbsolutePath());
        } else {
            command.add("-cp");
            command.add(System.getProperty("java.class.path"));
            command.add(Bootstrap.class.getName());
        }
        command.add(Long.toString(pid));
        command.add("--ui");
        command.add("--http-port");
        command.add(Integer.toString(httpPort));
        command.add("--telnet-port");
        command.add("-1");
        return command;
    }

    static int deterministicHttpPort(long pid) {
        int slotCount = Short.MAX_VALUE - DYNAMIC_PORT_MIN + 1;
        int slot = (int) Math.floorMod(pid, slotCount);
        return DYNAMIC_PORT_MIN + slot;
    }

    static String extractUiUrl(String output) {
        String marker = "Arthas UI: ";
        int index = output.lastIndexOf(marker);
        if (index < 0) {
            return null;
        }
        int start = index + marker.length();
        int end = output.indexOf('\n', start);
        if (end < 0) {
            end = output.length();
        }
        String url = output.substring(start, end).trim();
        return url.isEmpty() ? null : url;
    }

    static boolean shouldOwnMount(boolean portAvailableBefore, int exitCode, long listeningPid, long targetPid) {
        return portAvailableBefore && exitCode == 0 && targetPid > 0 && listeningPid == targetPid;
    }

    private static File applicationLocation() {
        try {
            CodeSource codeSource = Bootstrap.class.getProtectionDomain().getCodeSource();
            if (codeSource == null || codeSource.getLocation() == null) {
                return null;
            }
            URI uri = codeSource.getLocation().toURI();
            return new File(uri);
        } catch (Throwable e) {
            return null;
        }
    }

    private static String desktopJavaExecutable() {
        String javaExecutable = ProcessUtils.findJavaExecutable();
        String osName = System.getProperty("os.name", "").toLowerCase();
        if (osName.contains("win")) {
            File javaw = new File(new File(javaExecutable).getParentFile(), "javaw.exe");
            if (javaw.isFile()) {
                return javaw.getAbsolutePath();
            }
        }
        return javaExecutable;
    }

    private static int selectHttpPort(long pid, Set<Integer> reservedPorts) {
        if (!reservedPorts.contains(DEFAULT_HTTP_PORT)) {
            boolean defaultHttpAvailable = SocketUtils.isTcpPortAvailable(DEFAULT_HTTP_PORT);
            if (!defaultHttpAvailable
                            && SocketUtils.findTcpListenProcess(DEFAULT_HTTP_PORT) == pid) {
                return DEFAULT_HTTP_PORT;
            }
            if (defaultHttpAvailable) {
                return DEFAULT_HTTP_PORT;
            }
        }

        int startSlot = deterministicHttpPort(pid) - DYNAMIC_PORT_MIN;
        int slotCount = Short.MAX_VALUE - DYNAMIC_PORT_MIN + 1;
        for (int i = 0; i < slotCount; i++) {
            int httpPort = DYNAMIC_PORT_MIN + ((startSlot + i) % slotCount);
            if (reservedPorts.contains(httpPort)) {
                continue;
            }
            boolean httpAvailable = SocketUtils.isTcpPortAvailable(httpPort);
            if (!httpAvailable) {
                if (SocketUtils.findTcpListenProcess(httpPort) == pid) {
                    return httpPort;
                }
                continue;
            }
            return httpPort;
        }
        throw new IllegalStateException("No available HTTP port found for target process " + pid);
    }

    private static final class ConnectionResult {
        private final int exitCode;
        private final String output;
        private final boolean ownedMount;

        private ConnectionResult(int exitCode, String output, boolean ownedMount) {
            this.exitCode = exitCode;
            this.output = output;
            this.ownedMount = ownedMount;
        }
    }

    private static final class HubFrame extends JFrame {
        private static final long serialVersionUID = 1L;

        private final JPanel processList = new JPanel();
        private final JLabel status = new JLabel(" ");
        private final JButton refreshButton = new JButton("刷新进程");
        private final Map<Long, Integer> assignedPorts = new HashMap<Long, Integer>();
        private final Set<Integer> reservedPorts = new HashSet<Integer>();
        private final MountRegistry mountRegistry = new MountRegistry();

        private HubFrame() {
            super("Arthas 中控");
            setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            Runtime.getRuntime().addShutdownHook(new Thread(new Runnable() {
                @Override
                public void run() {
                    mountRegistry.close();
                }
            }, "arthas-ui-mount-cleanup"));
            setMinimumSize(new Dimension(760, 460));
            setPreferredSize(new Dimension(860, 580));

            JLabel title = new JLabel("Arthas 中控");
            title.setFont(title.getFont().deriveFont(Font.BOLD, 22f));
            JLabel subtitle = new JLabel("选择任意 Java 进程，自动连接并为该进程打开独立的 Arthas UI。");
            JPanel heading = new JPanel();
            heading.setLayout(new BoxLayout(heading, BoxLayout.Y_AXIS));
            title.setAlignmentX(LEFT_ALIGNMENT);
            subtitle.setAlignmentX(LEFT_ALIGNMENT);
            heading.add(title);
            heading.add(Box.createVerticalStrut(6));
            heading.add(subtitle);

            JPanel header = new JPanel(new BorderLayout(16, 0));
            header.add(heading, BorderLayout.CENTER);
            header.add(refreshButton, BorderLayout.EAST);
            refreshButton.addActionListener(e -> refreshProcesses());

            processList.setLayout(new BoxLayout(processList, BoxLayout.Y_AXIS));
            processList.setBorder(BorderFactory.createEmptyBorder(4, 0, 4, 0));
            JScrollPane scrollPane = new JScrollPane(processList);
            scrollPane.setBorder(BorderFactory.createEmptyBorder());

            JPanel root = new JPanel(new BorderLayout(0, 14));
            root.setBorder(BorderFactory.createEmptyBorder(18, 18, 12, 18));
            root.add(header, BorderLayout.NORTH);
            root.add(scrollPane, BorderLayout.CENTER);
            root.add(status, BorderLayout.SOUTH);
            setContentPane(root);
            pack();
            setLocationRelativeTo(null);
            refreshProcesses();
        }

        private void refreshProcesses() {
            refreshButton.setEnabled(false);
            status.setText("正在扫描本机 Java 进程...");
            new SwingWorker<Map<Long, String>, Void>() {
                @Override
                protected Map<Long, String> doInBackground() {
                    return ProcessUtils.listJavaProcesses(false);
                }

                @Override
                protected void done() {
                    refreshButton.setEnabled(true);
                    try {
                        setProcesses(get());
                    } catch (Throwable e) {
                        Throwable cause = e.getCause() == null ? e : e.getCause();
                        status.setText("进程扫描失败：" + cause.getMessage());
                        JOptionPane.showMessageDialog(HubFrame.this, "无法获取 Java 进程列表：\n" + cause.getMessage(),
                                        "Arthas 中控", JOptionPane.ERROR_MESSAGE);
                    }
                }
            }.execute();
        }

        private void setProcesses(Map<Long, String> processMap) {
            Map<Long, String> sorted = new java.util.TreeMap<Long, String>(processMap);
            prunePortAssignments(sorted.keySet());

            processList.removeAll();
            if (sorted.isEmpty()) {
                JLabel empty = new JLabel("未发现可连接的 Java 进程，请点击“刷新进程”重试。");
                empty.setBorder(BorderFactory.createEmptyBorder(30, 8, 0, 0));
                processList.add(empty);
                status.setText("未发现 Java 进程");
            } else {
                for (Entry<Long, String> entry : sorted.entrySet()) {
                    processList.add(createProcessRow(entry.getKey(), entry.getValue()));
                    processList.add(Box.createVerticalStrut(10));
                }
                status.setText("发现 " + sorted.size() + " 个 Java 进程");
            }
            processList.revalidate();
            processList.repaint();
        }

        private void prunePortAssignments(Set<Long> livePids) {
            Set<Long> stalePids = new HashSet<Long>(assignedPorts.keySet());
            stalePids.removeAll(livePids);
            assignedPorts.keySet().retainAll(livePids);
            for (Long stalePid : stalePids) {
                mountRegistry.remove(stalePid.longValue());
            }
            reservedPorts.clear();
            for (Integer port : assignedPorts.values()) {
                reservedPorts.add(port);
            }
        }

        private JPanel createProcessRow(final long pid, String processLine) {
            String description = processLine == null ? "" : processLine.trim();
            String pidText = Long.toString(pid);
            if (description.startsWith(pidText)) {
                description = description.substring(pidText.length()).trim();
            }
            if (description.isEmpty()) {
                description = "(未提供主类信息)";
            }

            JLabel pidLabel = new JLabel("PID " + pidText);
            pidLabel.setFont(pidLabel.getFont().deriveFont(Font.BOLD, 16f));
            JLabel descriptionLabel = new JLabel(description);
            descriptionLabel.setToolTipText(description);
            JPanel labels = new JPanel(new BorderLayout(0, 4));
            labels.add(pidLabel, BorderLayout.NORTH);
            labels.add(descriptionLabel, BorderLayout.CENTER);

            final JButton connectButton = new JButton(assignedPorts.containsKey(pid) ? "再次打开 UI" : "连接并打开 UI");
            connectButton.addActionListener(e -> connectToProcess(pid, connectButton));

            JPanel row = new JPanel(new BorderLayout(16, 0));
            row.setBorder(BorderFactory.createCompoundBorder(
                            BorderFactory.createTitledBorder("Java 进程"),
                            BorderFactory.createEmptyBorder(8, 10, 10, 10)));
            row.add(labels, BorderLayout.CENTER);
            row.add(connectButton, BorderLayout.EAST);
            row.setAlignmentX(LEFT_ALIGNMENT);
            row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 82));
            return row;
        }

        private void connectToProcess(final long pid, final JButton button) {
            final int httpPort;
            try {
                httpPort = allocateHttpPort(pid);
            } catch (Throwable e) {
                showConnectError(pid, e.getMessage());
                return;
            }
            final boolean portAvailableBefore = SocketUtils.isTcpPortAvailable(httpPort);

            button.setEnabled(false);
            button.setText("正在连接...");
            status.setText("正在连接 PID " + pid + "，请稍候...");
            new SwingWorker<ConnectionResult, Void>() {
                @Override
                protected ConnectionResult doInBackground() throws Exception {
                    File application = applicationLocation();
                    List<String> command = buildConnectionCommand(desktopJavaExecutable(), application, pid,
                                    httpPort);
                    ProcessBuilder builder = new ProcessBuilder(command);
                    builder.redirectErrorStream(true);
                    Process process = builder.start();
                    StringBuilder output = new StringBuilder();
                    BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()));
                    try {
                        String line;
                        while ((line = reader.readLine()) != null) {
                            if (output.length() < DEFAULT_MAX_PROCESS_OUTPUT) {
                                output.append(line).append('\n');
                            }
                        }
                    } finally {
                        reader.close();
                    }
                    int exitCode = process.waitFor();
                    long listeningPid = SocketUtils.findTcpListenProcess(httpPort);
                    boolean ownedMount = shouldOwnMount(portAvailableBefore, exitCode, listeningPid, pid);
                    return new ConnectionResult(exitCode, output.toString(), ownedMount);
                }

                @Override
                protected void done() {
                    button.setEnabled(true);
                    try {
                        ConnectionResult result = get();
                        if (result.exitCode != 0) {
                            button.setText(assignedPorts.containsKey(pid) ? "再次打开 UI" : "连接并打开 UI");
                            showConnectError(pid, tail(result.output));
                            return;
                        }
                        if (result.ownedMount) {
                            mountRegistry.record(pid, httpPort);
                        }
                        boolean ownedMount = mountRegistry.owns(pid, httpPort);
                        String url = extractUiUrl(result.output);
                        button.setText("再次打开 UI");
                        if (url == null) {
                            status.setText("PID " + pid + " 连接完成");
                        } else if (ownedMount) {
                            status.setText("PID " + pid + " 已连接（关闭中控时将自动停止挂载）：" + url);
                        } else {
                            status.setText("PID " + pid + " 已连接（复用已有 Arthas 服务）：" + url);
                        }
                    } catch (Throwable e) {
                        button.setText("连接并打开 UI");
                        Throwable cause = e.getCause() == null ? e : e.getCause();
                        showConnectError(pid, cause.getMessage());
                    }
                }
            }.execute();
        }

        private int allocateHttpPort(long pid) {
            Integer assigned = assignedPorts.get(pid);
            if (assigned != null) {
                boolean httpAvailable = SocketUtils.isTcpPortAvailable(assigned);
                if (httpAvailable || SocketUtils.findTcpListenProcess(assigned) == pid) {
                    return assigned;
                }
                assignedPorts.remove(pid);
            }
            int httpPort = selectHttpPort(pid, reservedPorts);
            assignedPorts.put(pid, httpPort);
            reservedPorts.add(httpPort);
            return httpPort;
        }

        private void showConnectError(long pid, String detail) {
            String message = detail == null || detail.trim().isEmpty() ? "未知错误" : detail.trim();
            status.setText("PID " + pid + " 连接失败");
            JOptionPane.showMessageDialog(this, "连接 PID " + pid + " 失败：\n" + message,
                            "Arthas 中控", JOptionPane.ERROR_MESSAGE);
        }

        private String tail(String output) {
            if (output == null || output.trim().isEmpty()) {
                return "未能读取连接输出，请检查目标进程权限和 JDK 版本。";
            }
            String[] lines = output.trim().split("\\r?\\n");
            int start = Math.max(0, lines.length - 8);
            StringBuilder result = new StringBuilder();
            for (int i = start; i < lines.length; i++) {
                if (result.length() > 0) {
                    result.append('\n');
                }
                result.append(lines[i]);
            }
            return result.toString();
        }
    }
}
