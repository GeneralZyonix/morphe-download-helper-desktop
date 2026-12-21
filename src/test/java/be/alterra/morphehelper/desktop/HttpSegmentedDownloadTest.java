package be.alterra.morphehelper.desktop;

import com.sun.net.httpserver.HttpServer;
import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class HttpSegmentedDownloadTest {

    @Test
    public void downloadsLargeFileWithParallelRanges() throws Exception {
        int size = 6 * 1024 * 1024 + 123;
        byte[] data = new byte[size];
        for (int i = 0; i < data.length; i++) {
            data[i] = (byte) (i * 31 + 7);
        }
        AtomicInteger requests = new AtomicInteger();
        AtomicInteger rangeRequests = new AtomicInteger();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/file.apk", exchange -> {
            requests.incrementAndGet();
            String range = exchange.getRequestHeaders().getFirst("Range");
            int start = 0;
            int end = size - 1;
            int code = 200;
            if (range != null && range.startsWith("bytes=")) {
                rangeRequests.incrementAndGet();
                String[] parts = range.substring("bytes=".length()).split("-", 2);
                start = Integer.parseInt(parts[0]);
                end = parts.length > 1 && !parts[1].isEmpty()
                        ? Math.min(size - 1, Integer.parseInt(parts[1])) : size - 1;
                code = 206;
                exchange.getResponseHeaders().set("Content-Range",
                        "bytes " + start + "-" + end + "/" + size);
            }
            exchange.getResponseHeaders().set("Content-Type", "application/octet-stream");
            exchange.getResponseHeaders().set("Accept-Ranges", "bytes");
            int length = end - start + 1;
            exchange.sendResponseHeaders(code, length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(data, start, length);
            }
        });
        server.start();
        try {
            Http http = new Http();
            http.configureDownloads(true, 4);
            File part = File.createTempFile("morphe-segmented-", ".part");
            part.deleteOnExit();
            AtomicLong lastDone = new AtomicLong();
            AtomicLong lastTotal = new AtomicLong();
            long written = http.download(part,
                    "http://127.0.0.1:" + server.getAddress().getPort() + "/file.apk",
                    null, (done, total) -> {
                        lastDone.set(done);
                        lastTotal.set(total);
                    });
            assertEquals((long) size, written);
            assertEquals((long) size, part.length());
            assertArrayEquals(data, Files.readAllBytes(part.toPath()));
            assertEquals(size, lastDone.get());
            assertEquals(size, lastTotal.get());
            assertTrue("Expected probe plus multiple range requests, got "
                    + rangeRequests.get(), rangeRequests.get() >= 5);
            assertTrue(requests.get() >= 5);
        } finally {
            server.stop(0);
        }
    }

    @Test
    public void fallsBackToSingleStreamWithoutRangeSupport() throws Exception {
        int size = 5 * 1024 * 1024 + 17;
        byte[] data = new byte[size];
        for (int i = 0; i < size; i++) {
            data[i] = (byte) (i * 13);
        }
        AtomicInteger requests = new AtomicInteger();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/file.apk", exchange -> {
            requests.incrementAndGet();
            exchange.getResponseHeaders().set("Content-Type", "application/octet-stream");
            exchange.sendResponseHeaders(200, size);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(data);
            }
        });
        server.start();
        try {
            Http http = new Http();
            http.configureDownloads(true, 4);
            File part = File.createTempFile("morphe-single-", ".part");
            part.deleteOnExit();
            long written = http.download(part,
                    "http://127.0.0.1:" + server.getAddress().getPort() + "/file.apk",
                    null, null);
            assertEquals((long) size, written);
            assertArrayEquals(data, Files.readAllBytes(part.toPath()));
            assertEquals(2, requests.get());
        } finally {
            server.stop(0);
        }
    }
}
