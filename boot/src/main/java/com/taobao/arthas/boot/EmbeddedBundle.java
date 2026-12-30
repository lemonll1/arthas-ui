package com.taobao.arthas.boot;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import com.taobao.arthas.common.AnsiLog;
import com.taobao.arthas.common.PidUtils;

/**
 * Materializes the runtime embedded in {@code arthas-ui.jar}.
 *
 * <p>The outer jar is only a distribution shell. Arthas still runs from separate
 * core, agent and spy jars so Java Instrumentation and class-loader isolation are
 * kept intact.</p>
 */
final class EmbeddedBundle {
    static final String RESOURCE = "embedded/arthas-home.zip";

    private static final String[] REQUIRED_FILES = new String[] { "arthas-core.jar", "arthas-agent.jar",
                    "arthas-spy.jar", "arthas-client.jar", "arthas.properties", "logback.xml" };

    private EmbeddedBundle() {
    }

    static boolean hasEmbeddedBundle() {
        return EmbeddedBundle.class.getClassLoader().getResource(RESOURCE) != null;
    }

    static File materialize(File cacheRoot) throws IOException {
        URL resource = EmbeddedBundle.class.getClassLoader().getResource(RESOURCE);
        if (resource == null) {
            return null;
        }
        if (cacheRoot == null) {
            throw new IOException("Embedded Arthas cache directory is not available");
        }

        String digest = digest(resource);
        File home = home(cacheRoot, digest);
        if (isComplete(home)) {
            return home;
        }

        InputStream archive = resource.openStream();
        try {
            return extract(cacheRoot, digest, archive);
        } finally {
            archive.close();
        }
    }

    static File extract(File cacheRoot, String digest, InputStream archive) throws IOException {
        File stateDir = new File(new File(cacheRoot, ".embedded"), digest);
        File home = new File(stateDir, "arthas");
        if (isComplete(home)) {
            return home;
        }
        if (!stateDir.mkdirs() && !stateDir.isDirectory()) {
            throw new IOException("Cannot create embedded Arthas cache directory: " + stateDir.getAbsolutePath());
        }

        File lockFile = new File(stateDir, ".extract.lock");
        FileOutputStream lockStream = new FileOutputStream(lockFile, true);
        try {
            FileChannel channel = lockStream.getChannel();
            FileLock lock = channel.lock();
            try {
                if (isComplete(home)) {
                    return home;
                }

                File temporaryHome = new File(stateDir,
                                "arthas.tmp-" + PidUtils.currentPid() + "-" + System.nanoTime());
                deleteRecursively(temporaryHome);
                if (!temporaryHome.mkdirs()) {
                    throw new IOException("Cannot create temporary extraction directory: "
                                    + temporaryHome.getAbsolutePath());
                }

                AnsiLog.info("Extracting embedded Arthas runtime to {}", home.getAbsolutePath());
                try {
                    unzip(archive, temporaryHome);
                    if (!isComplete(temporaryHome)) {
                        throw new IOException("Embedded Arthas archive is incomplete");
                    }

                    deleteRecursively(home);
                    try {
                        Files.move(temporaryHome.toPath(), home.toPath(), StandardCopyOption.ATOMIC_MOVE);
                    } catch (java.nio.file.AtomicMoveNotSupportedException e) {
                        Files.move(temporaryHome.toPath(), home.toPath());
                    }
                } finally {
                    deleteRecursively(temporaryHome);
                }
                return home;
            } finally {
                lock.release();
            }
        } finally {
            lockStream.close();
        }
    }

    private static File home(File cacheRoot, String digest) {
        return new File(new File(new File(cacheRoot, ".embedded"), digest), "arthas");
    }

    private static String digest(URL resource) throws IOException {
        InputStream input = resource.openStream();
        try {
            MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) {
                sha256.update(buffer, 0, count);
            }
            byte[] value = sha256.digest();
            StringBuilder result = new StringBuilder(value.length * 2);
            for (byte item : value) {
                result.append(String.format("%02x", item & 0xff));
            }
            return result.toString().substring(0, 16);
        } catch (NoSuchAlgorithmException e) {
            throw new IOException("SHA-256 is not available", e);
        } finally {
            input.close();
        }
    }

    private static void unzip(InputStream input, File destination) throws IOException {
        String destinationPrefix = destination.getCanonicalPath() + File.separator;
        ZipInputStream zip = new ZipInputStream(input, StandardCharsets.UTF_8);
        byte[] buffer = new byte[8192];
        try {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                File target = new File(destination, entry.getName());
                String targetPath = target.getCanonicalPath();
                if (!targetPath.equals(destination.getCanonicalPath()) && !targetPath.startsWith(destinationPrefix)) {
                    throw new IOException("Unsafe path in embedded Arthas archive: " + entry.getName());
                }
                if (entry.isDirectory()) {
                    if (!target.mkdirs() && !target.isDirectory()) {
                        throw new IOException("Cannot create directory: " + target.getAbsolutePath());
                    }
                } else {
                    File parent = target.getParentFile();
                    if (parent != null && !parent.mkdirs() && !parent.isDirectory()) {
                        throw new IOException("Cannot create directory: " + parent.getAbsolutePath());
                    }
                    FileOutputStream output = new FileOutputStream(target);
                    try {
                        int count;
                        while ((count = zip.read(buffer)) != -1) {
                            output.write(buffer, 0, count);
                        }
                    } finally {
                        output.close();
                    }
                }
                zip.closeEntry();
            }
        } finally {
            zip.close();
        }
    }

    private static boolean isComplete(File home) {
        if (!home.isDirectory()) {
            return false;
        }
        for (String requiredFile : REQUIRED_FILES) {
            File file = new File(home, requiredFile);
            if (!file.isFile() || file.length() == 0) {
                return false;
            }
        }
        return true;
    }

    private static void deleteRecursively(File file) throws IOException {
        if (!file.exists()) {
            return;
        }
        Path root = file.toPath();
        Files.walkFileTree(root, new SimpleFileVisitor<Path>() {
            @Override
            public FileVisitResult visitFile(Path path, BasicFileAttributes attributes) throws IOException {
                Files.deleteIfExists(path);
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult postVisitDirectory(Path directory, IOException exception) throws IOException {
                if (exception != null) {
                    throw exception;
                }
                Files.deleteIfExists(directory);
                return FileVisitResult.CONTINUE;
            }
        });
    }
}
