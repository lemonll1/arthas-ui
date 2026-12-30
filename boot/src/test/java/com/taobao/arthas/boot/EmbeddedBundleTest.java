package com.taobao.arthas.boot;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class EmbeddedBundleTest {

    @Rule
    public TemporaryFolder temporaryFolder = new TemporaryFolder();

    @Test
    public void regularBootJarHasNoEmbeddedBundle() throws Exception {
        assertFalse(EmbeddedBundle.hasEmbeddedBundle());
        assertNull(EmbeddedBundle.materialize(temporaryFolder.newFolder("cache")));
    }

    @Test
    public void extractsBundleAndReusesCompleteHome() throws Exception {
        File cache = temporaryFolder.newFolder("cache");
        byte[] archive = archive("0123456789abcdef", false);

        File home = EmbeddedBundle.extract(cache, "0123456789abcdef", new ByteArrayInputStream(archive));

        assertTrue(new File(home, "arthas-core.jar").isFile());
        assertTrue(new File(home, "arthas-agent.jar").isFile());
        assertEquals("core", new String(Files.readAllBytes(new File(home, "arthas-core.jar").toPath()),
                        StandardCharsets.UTF_8));

        File reused = EmbeddedBundle.extract(cache, "0123456789abcdef", new ByteArrayInputStream(new byte[0]));
        assertEquals(home.getCanonicalPath(), reused.getCanonicalPath());
    }

    @Test
    public void rejectsIncompleteBundleWithoutPublishingHome() throws Exception {
        File cache = temporaryFolder.newFolder("cache");
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ZipOutputStream zip = new ZipOutputStream(bytes, StandardCharsets.UTF_8);
        zip.putNextEntry(new ZipEntry("arthas-core.jar"));
        zip.write(1);
        zip.closeEntry();
        zip.close();

        try {
            EmbeddedBundle.extract(cache, "aaaaaaaaaaaaaaaa", new ByteArrayInputStream(bytes.toByteArray()));
            throw new AssertionError("incomplete bundle should fail");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("incomplete"));
        }
        assertFalse(new File(cache, ".embedded/aaaaaaaaaaaaaaaa/arthas").exists());
    }

    @Test
    public void rejectsZipSlipEntry() throws Exception {
        File cache = temporaryFolder.newFolder("cache");
        byte[] archive = archive("bbbbbbbbbbbbbbbb", true);

        try {
            EmbeddedBundle.extract(cache, "bbbbbbbbbbbbbbbb", new ByteArrayInputStream(archive));
            throw new AssertionError("zip slip should fail");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("Unsafe path"));
        }
        assertFalse(new File(cache, ".embedded/bbbbbbbbbbbbbbbb/arthas").exists());
    }

    private byte[] archive(String suffix, boolean addTraversal) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ZipOutputStream zip = new ZipOutputStream(bytes, StandardCharsets.UTF_8);
        try {
            add(zip, "arthas-core.jar", "core");
            add(zip, "arthas-agent.jar", "agent");
            add(zip, "arthas-spy.jar", "spy");
            add(zip, "arthas-client.jar", "client");
            add(zip, "arthas.properties", "properties");
            add(zip, "logback.xml", "logback");
            add(zip, "lib/libArthasJniLibrary-x64.dll", "native");
            add(zip, "async-profiler/libasyncProfiler-" + suffix + ".so", "profiler");
            if (addTraversal) {
                add(zip, "../outside.txt", "outside");
            }
        } finally {
            zip.close();
        }
        return bytes.toByteArray();
    }

    private void add(ZipOutputStream zip, String name, String content) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }
}
