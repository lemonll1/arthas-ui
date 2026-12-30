package com.taobao.arthas.boot;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;

import org.junit.Test;

import com.taobao.middleware.cli.CLI;
import com.taobao.middleware.cli.CommandLine;
import com.taobao.middleware.cli.annotations.CLIConfigurator;

public class BootstrapTest {

    @Test
    public void testCommandLocationsOption() {
        CLI cli = CLIConfigurator.define(Bootstrap.class);
        CommandLine commandLine = cli.parse(Arrays.asList("--command-locations",
                        "/tmp/ext-command.jar,/tmp/ext-commands"));

        Bootstrap bootstrap = new Bootstrap();
        CLIConfigurator.inject(commandLine, bootstrap);

        assertEquals("/tmp/ext-command.jar,/tmp/ext-commands", bootstrap.getCommandLocations());
    }

    @Test
    public void testUseHttpOptionRemovedFromUsage() {
        CLI cli = CLIConfigurator.define(Bootstrap.class);
        StringBuilder usage = new StringBuilder();
        cli.usage(usage);

        assertFalse(usage.toString().contains("use" + "-http"));
    }

    @Test
    public void testUiOptions() {
        CLI cli = CLIConfigurator.define(Bootstrap.class);
        CommandLine commandLine = cli.parse(Arrays.asList("--ui", "--no-browser", "--terminal"));

        Bootstrap bootstrap = new Bootstrap();
        CLIConfigurator.inject(commandLine, bootstrap);

        assertTrue(bootstrap.isUi());
        assertTrue(bootstrap.isNoBrowser());
        assertTrue(bootstrap.isTerminal());
    }

    @Test
    public void testHubOption() {
        CLI cli = CLIConfigurator.define(Bootstrap.class);
        CommandLine commandLine = cli.parse(Arrays.asList("--hub"));

        Bootstrap bootstrap = new Bootstrap();
        CLIConfigurator.inject(commandLine, bootstrap);

        assertTrue(bootstrap.isHub());
    }

    @Test
    public void testBuildUiUrl() {
        assertEquals("http://127.0.0.1:8563/ui/", Bootstrap.buildUiUrl("0.0.0.0", 8563));
        assertEquals("http://[::1]:8563/ui/", Bootstrap.buildUiUrl("::", 8563));
        assertEquals("http://192.168.1.10:9000/ui/", Bootstrap.buildUiUrl("192.168.1.10", 9000));
    }
}
