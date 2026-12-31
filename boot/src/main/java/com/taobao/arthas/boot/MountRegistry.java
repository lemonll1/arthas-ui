package com.taobao.arthas.boot;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.taobao.arthas.common.SocketUtils;

/**
 * Tracks Arthas mounts created by this process hub so they can be stopped when
 * the hub exits. A file lock keeps separately running hubs isolated, while a
 * stale registry left by an abruptly terminated hub is cleaned up on the next
 * hub start.
 */
final class MountRegistry {
    private static final String STOP_REQUEST = "{\"action\":\"exec\",\"command\":\"stop\"}";

    private final File directory;
    private final Map<Long, Integer> mounts = new LinkedHashMap<Long, Integer>();
    private File registryFile;
    private RandomAccessFile storage;
    private FileChannel channel;
    private FileLock lock;
    private boolean closed;

    MountRegistry() {
        this(defaultDirectory());
    }

    MountRegistry(File directory) {
        this.directory = directory;
        initialize();
    }

    synchronized void record(long targetPid, int httpPort) {
        mounts.put(targetPid, httpPort);
        persist();
    }

    synchronized boolean owns(long targetPid, int httpPort) {
        Integer ownedPort = mounts.get(targetPid);
        return ownedPort != null && ownedPort.intValue() == httpPort;
    }

    synchronized void remove(long targetPid) {
        if (mounts.remove(targetPid) != null) {
            persist();
        }
    }

    synchronized void close() {
        if (closed) {
            return;
        }
        stopMounts(mounts);
        mounts.clear();
        persist();
        closed = true;

        releaseQuietly(lock);
        closeQuietly(channel);
        closeQuietly(storage);
        if (registryFile != null) {
            try {
                Files.deleteIfExists(registryFile.toPath());
            } catch (IOException ignored) {
                // The stale registry is safe and will be retried next time.
            }
        }
    }

    private void initialize() {
        if (!directory.mkdirs() && !directory.isDirectory()) {
            return;
        }
        cleanupStaleRegistries();

        File candidate = new File(directory, "hub-" + UUID.randomUUID().toString() + ".mounts");
        RandomAccessFile candidateStorage = null;
        FileChannel candidateChannel = null;
        FileLock candidateLock = null;
        try {
            candidateStorage = new RandomAccessFile(candidate, "rw");
            candidateChannel = candidateStorage.getChannel();
            candidateLock = candidateChannel.tryLock();
            if (candidateLock == null) {
                closeQuietly(candidateChannel);
                closeQuietly(candidateStorage);
                return;
            }
            registryFile = candidate;
            storage = candidateStorage;
            channel = candidateChannel;
            lock = candidateLock;
        } catch (IOException e) {
            releaseQuietly(candidateLock);
            closeQuietly(candidateChannel);
            closeQuietly(candidateStorage);
            deleteQuietly(candidate);
        } catch (OverlappingFileLockException e) {
            closeQuietly(candidateChannel);
            closeQuietly(candidateStorage);
            deleteQuietly(candidate);
        }
    }

    private void cleanupStaleRegistries() {
        File[] files = directory.listFiles();
        if (files == null) {
            return;
        }
        for (File file : files) {
            if (!file.isFile() || !file.getName().endsWith(".mounts")) {
                continue;
            }
            cleanupStaleRegistry(file);
        }
    }

    private static void cleanupStaleRegistry(File file) {
        RandomAccessFile candidateStorage = null;
        FileChannel candidateChannel = null;
        FileLock candidateLock = null;
        boolean locked = false;
        try {
            candidateStorage = new RandomAccessFile(file, "rw");
            candidateChannel = candidateStorage.getChannel();
            candidateLock = candidateChannel.tryLock();
            if (candidateLock == null) {
                return;
            }
            locked = true;
            stopMounts(readRegistrations(candidateStorage));
        } catch (IOException ignored) {
            // Ignore registries that disappeared or cannot be read.
        } catch (OverlappingFileLockException ignored) {
            // Another hub in this JVM owns the registry.
        } finally {
            releaseQuietly(candidateLock);
            closeQuietly(candidateChannel);
            closeQuietly(candidateStorage);
            if (locked) {
                deleteQuietly(file);
            }
        }
    }

    private static Map<Long, Integer> readRegistrations(RandomAccessFile file) {
        Map<Long, Integer> result = new LinkedHashMap<Long, Integer>();
        try {
            file.seek(0);
            String line;
            while ((line = file.readLine()) != null) {
                int separator = line.indexOf('=');
                if (separator <= 0 || separator == line.length() - 1) {
                    continue;
                }
                try {
                    long pid = Long.parseLong(line.substring(0, separator).trim());
                    int port = Integer.parseInt(line.substring(separator + 1).trim());
                    result.put(pid, port);
                } catch (NumberFormatException ignored) {
                    // Ignore malformed entries while preserving valid ones.
                }
            }
        } catch (IOException ignored) {
            // An unreadable stale registry has no actionable entries.
        }
        return result;
    }

    private void persist() {
        if (channel == null || !channel.isOpen()) {
            return;
        }
        StringBuilder content = new StringBuilder();
        for (Map.Entry<Long, Integer> entry : mounts.entrySet()) {
            content.append(entry.getKey()).append('=').append(entry.getValue()).append('\n');
        }
        try {
            channel.position(0);
            channel.truncate(0);
            ByteBuffer buffer = ByteBuffer.wrap(content.toString().getBytes(StandardCharsets.UTF_8));
            while (buffer.hasRemaining()) {
                channel.write(buffer);
            }
            channel.force(false);
        } catch (IOException ignored) {
            // In-memory tracking still powers graceful cleanup in this JVM.
        }
    }

    private static void stopMounts(Map<Long, Integer> registrations) {
        List<Thread> workers = new ArrayList<Thread>();
        for (final Map.Entry<Long, Integer> registration : registrations.entrySet()) {
            final long targetPid = registration.getKey().longValue();
            final int httpPort = registration.getValue().intValue();
            if (SocketUtils.findTcpListenProcess(httpPort) != targetPid) {
                continue;
            }
            Thread worker = new Thread(new Runnable() {
                @Override
                public void run() {
                    requestStop(httpPort);
                }
            }, "arthas-ui-stop-" + httpPort);
            worker.setDaemon(true);
            worker.start();
            workers.add(worker);
        }

        long deadline = System.nanoTime() + 2500000000L;
        for (Thread worker : workers) {
            long remainingNanos = deadline - System.nanoTime();
            if (remainingNanos <= 0) {
                return;
            }
            try {
                worker.join(Math.max(1L, remainingNanos / 1000000L));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    static boolean requestStop(int httpPort) {
        HttpURLConnection connection = null;
        boolean sent = false;
        try {
            byte[] body = STOP_REQUEST.getBytes(StandardCharsets.UTF_8);
            connection = (HttpURLConnection) new URL("http://127.0.0.1:" + httpPort + "/api").openConnection();
            connection.setConnectTimeout(750);
            connection.setReadTimeout(1500);
            connection.setRequestMethod("POST");
            connection.setDoOutput(true);
            connection.setFixedLengthStreamingMode(body.length);
            connection.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            connection.setRequestProperty("Connection", "close");

            OutputStream output = connection.getOutputStream();
            try {
                output.write(body);
                output.flush();
                sent = true;
            } finally {
                output.close();
            }
            int status = connection.getResponseCode();
            return status >= 200 && status < 300;
        } catch (IOException e) {
            // The stop command normally closes the HTTP connection before it responds.
            return sent;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private static File defaultDirectory() {
        String userHome = System.getProperty("user.home");
        File arthasDirectory = userHome == null || userHome.trim().isEmpty()
                        ? new File(System.getProperty("java.io.tmpdir"), ".arthas")
                        : new File(userHome, ".arthas");
        return new File(arthasDirectory, "arthas-ui-mounts");
    }

    private static void releaseQuietly(FileLock fileLock) {
        if (fileLock != null) {
            try {
                fileLock.release();
            } catch (IOException ignored) {
                // Nothing else to release.
            }
        }
    }

    private static void closeQuietly(FileChannel fileChannel) {
        if (fileChannel != null) {
            try {
                fileChannel.close();
            } catch (IOException ignored) {
                // Nothing else to close.
            }
        }
    }

    private static void closeQuietly(RandomAccessFile file) {
        if (file != null) {
            try {
                file.close();
            } catch (IOException ignored) {
                // Nothing else to close.
            }
        }
    }

    private static void deleteQuietly(File file) {
        try {
            Files.deleteIfExists(file.toPath());
        } catch (IOException ignored) {
            // A stale registry will be retried next time.
        }
    }
}
