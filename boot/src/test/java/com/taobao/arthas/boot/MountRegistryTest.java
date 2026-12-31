package com.taobao.arthas.boot;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.Test;

import com.sun.net.httpserver.HttpServer;

public class MountRegistryTest {

    @Test
    public void sendsStopCommandToLocalHttpApi() throws Exception {
        final AtomicReference<String> method = new AtomicReference<String>();
        final AtomicReference<String> path = new AtomicReference<String>();
        final AtomicReference<String> body = new AtomicReference<String>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api", exchange -> {
            method.set(exchange.getRequestMethod());
            path.set(exchange.getRequestURI().getPath());
            InputStream input = exchange.getRequestBody();
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[256];
            int count;
            while ((count = input.read(buffer)) != -1) {
                output.write(buffer, 0, count);
            }
            body.set(new String(output.toByteArray(), StandardCharsets.UTF_8));
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        server.start();
        try {
            assertTrue(MountRegistry.requestStop(server.getAddress().getPort()));
            assertEquals("POST", method.get());
            assertEquals("/api", path.get());
            assertEquals("{\"action\":\"exec\",\"command\":\"stop\"}", body.get());
        } finally {
            server.stop(0);
        }
    }
}
