package com.taobao.arthas.boot;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class ProcessHubTest {

    @Rule
    public TemporaryFolder temporaryFolder = new TemporaryFolder();

    @Test
    public void opensHubOnlyForNoArgumentEmbeddedDesktopLaunch() {
        assertTrue(ProcessHub.shouldOpenHub(0, true, true));
        assertFalse(ProcessHub.shouldOpenHub(1, true, true));
        assertFalse(ProcessHub.shouldOpenHub(0, false, true));
        assertFalse(ProcessHub.shouldOpenHub(0, true, false));
    }

    @Test
    public void buildsStandaloneJarConnectionCommand() throws Exception {
        File jar = temporaryFolder.newFile("arthas-ui.jar");

        List<String> command = ProcessHub.buildConnectionCommand("/jdk/bin/java", jar, 1234L, 18563);

        assertEquals(Arrays.asList("/jdk/bin/java", "-jar", jar.getAbsolutePath(), "1234", "--ui", "--http-port",
                        "18563", "--telnet-port", "-1"), command);
    }

    @Test
    public void buildsClasspathConnectionCommandWhenRunningFromClasses() throws Exception {
        File classes = temporaryFolder.newFolder("classes");

        List<String> command = ProcessHub.buildConnectionCommand("/jdk/bin/java", classes, 1234L, 18563);

        assertEquals("/jdk/bin/java", command.get(0));
        assertEquals("-cp", command.get(1));
        assertEquals(Bootstrap.class.getName(), command.get(3));
        assertEquals("1234", command.get(4));
    }

    @Test
    public void deterministicPortIsStableAndWithinRange() {
        int port = ProcessHub.deterministicHttpPort(1234L);

        assertEquals(port, ProcessHub.deterministicHttpPort(1234L));
        assertTrue(port >= 12000 && port <= Short.MAX_VALUE);
    }

    @Test
    public void extractsUiUrlFromCommandOutput() {
        String output = "[INFO] Ready\n[INFO] Arthas UI: http://127.0.0.1:18563/ui/\n";

        assertEquals("http://127.0.0.1:18563/ui/", ProcessHub.extractUiUrl(output));
        assertNull(ProcessHub.extractUiUrl("[INFO] Ready"));
    }

    @Test
    public void claimsOnlyPortsStartedForTheTargetProcess() {
        assertTrue(ProcessHub.shouldOwnMount(true, 0, 1234L, 1234L));
        assertFalse(ProcessHub.shouldOwnMount(false, 0, 1234L, 1234L));
        assertFalse(ProcessHub.shouldOwnMount(true, 1, 1234L, 1234L));
        assertFalse(ProcessHub.shouldOwnMount(true, 0, 5678L, 1234L));
        assertFalse(ProcessHub.shouldOwnMount(true, 0, 1234L, -1L));
    }

    @Test
    public void staleRegistryIsRemovedWhenItsHubLockIsFree() throws Exception {
        File directory = temporaryFolder.newFolder("mount-registry");
        File stale = new File(directory, "hub-stale.mounts");
        Files.write(stale.toPath(), "123456=1\n".getBytes(StandardCharsets.UTF_8));

        MountRegistry registry = new MountRegistry(directory);
        registry.close();

        assertFalse(stale.exists());
    }

}
