package com.simpleandroid.streambrowser.proxy;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import com.simpleandroid.streambrowser.utils.AppUtils;
import com.simpleandroid.streambrowser.utils.async.Async;

/**
 * A tiny HTTP/1.1 server: GET and HEAD, one request per connection.
 * <p>
 * It listens on all network interfaces, so it protects itself: it only answers devices of the local network,
 * serves a limited number of connections at once and refuses header lines of unreasonable length.
 */
public abstract class HttpServer {

    private static final int TIMEOUT_CLIENT_READ = 15000;

    private static final int MAX_HEADER_LINES = 100;

    /** A request line or header line is never this long, unless someone wants to fill the memory. */
    private static final int MAX_LINE_LENGTH = 8192;

    /** The Chromecast opens a few connections at a time. More than this is a flood: it is refused. */
    private static final int MAX_CONNECTIONS = 48;

    private final AtomicInteger activeConnections = new AtomicInteger(0);

    private final int port;

    private volatile ServerSocket serverSocket;

    public HttpServer(int port) {
        this.port = port;
    }

    public int getPort() {
        return port;
    }

    public boolean isStarted() {
        return serverSocket != null;
    }

    public synchronized void start() {
        if (isStarted()) {
            startListener.run();
            return;
        }
        AppUtils.log("starting server at port " + port);
        Async.execute(this::handleServer);
    }

    public synchronized void stop() {
        ServerSocket socket = serverSocket;
        if (socket == null) return;
        AppUtils.log("stopping server");
        try {
            socket.close();
        } catch (IOException e) {
            AppUtils.log("stop()", e);
        }
    }

    private int idCounter = 0;

    private void handleServer() {
        try (ServerSocket server = new ServerSocket()) {
            server.setReuseAddress(true);
            server.bind(new InetSocketAddress(port));
            serverSocket = server;

            startListener.run();

            while (true) {
                Socket client = server.accept();

                if (!LocalNetwork.isLocalAddress(client.getInetAddress())) {
                    AppUtils.log("connection from outside the local network refused: " + client.getInetAddress());
                    closeQuietly(client);
                    continue;
                }
                if (activeConnections.incrementAndGet() > MAX_CONNECTIONS) {
                    activeConnections.decrementAndGet();
                    AppUtils.log("too many connections: refused");
                    closeQuietly(client);
                    continue;
                }
                client.setSoTimeout(TIMEOUT_CLIENT_READ);

                int id = idCounter++;
                Async.execute(() -> {
                    try {
                        handleClient(client, id);
                    } finally {
                        activeConnections.decrementAndGet();
                    }
                });
            }

        } catch (Exception e) {
            AppUtils.log("handleServer()", e);
        } finally {
            serverSocket = null;
            stopListener.run();
        }
    }

    private static void closeQuietly(Socket socket) {
        try {
            socket.close();
        } catch (IOException ignored) {
        }
    }

    /**
     * Reads one line (up to the line break, which is not part of the result). Returns null at the end of the
     * stream. A line longer than {@link #MAX_LINE_LENGTH} is an error.
     */
    private static String readLine(InputStream in) throws IOException {
        StringBuilder line = new StringBuilder();
        int c;
        while ((c = in.read()) != -1) {
            if (c == '\n') {
                int length = line.length();
                if (length > 0 && line.charAt(length - 1) == '\r') line.setLength(length - 1);
                return line.toString();
            }
            if (line.length() >= MAX_LINE_LENGTH) throw new IOException("line too long");
            line.append((char) c); //ISO-8859-1: one byte is one character
        }
        return line.length() == 0 ? null : line.toString();
    }

    private void handleClient(Socket client, int id) {
        try (client;
             InputStream in = client.getInputStream();
             OutputStream out = client.getOutputStream()) {

            BufferedInputStream reader = new BufferedInputStream(in, 4096);

            String firstLine = readLine(reader);
            if (firstLine == null) return;

            Map<String, String> requestHeaders = new HashMap<>();
            String line;
            int lines = 0;
            while ((line = readLine(reader)) != null && !line.isEmpty() && lines++ < MAX_HEADER_LINES) {
                int colon = line.indexOf(':');
                if (colon > 0) {
                    requestHeaders.put(line.substring(0, colon).trim().toLowerCase(Locale.ROOT), line.substring(colon + 1).trim());
                }
            }

            String[] requestLine = firstLine.split(" ", 3);
            if (requestLine.length < 2 || !requestLine[1].startsWith("/")) {
                writeResponse(out, new HttpResponse(HttpStatus.BAD_REQUEST, "bad request", new HashMap<>()), false);
                return;
            }
            String method = requestLine[0].toUpperCase(Locale.ROOT);
            if (!method.equals("GET") && !method.equals("HEAD")) {
                writeResponse(out, new HttpResponse(HttpStatus.BAD_REQUEST, "unsupported method", new HashMap<>()), false);
                return;
            }
            String path = requestLine[1].substring(1);

            HttpResponse response;
            try {
                response = handleRequest(path, requestHeaders, id);
            } catch (Exception e) {
                AppUtils.log("handleRequest (" + id + ")", e);
                response = new HttpResponse(HttpStatus.BAD_GATEWAY, "request failed", new HashMap<>());
            }

            try {
                writeResponse(out, response, method.equals("HEAD"));
            } finally {
                if (response.content != null) {
                    try {
                        response.content.close();
                    } catch (IOException ignored) {
                    }
                }
            }

            updateListener.run();

        } catch (Exception e) {
            //clients (the Chromecast) often close the connection early, e.g. when seeking
            AppUtils.log("handleClient (" + id + "): " + e);
        }
    }

    /**
     * @param path           the request target without the leading slash
     * @param requestHeaders the request headers, names in lower case
     */
    public abstract HttpResponse handleRequest(String path, Map<String, String> requestHeaders, int id) throws Exception;

    private void writeResponse(OutputStream outputStream, HttpResponse response, boolean headOnly) throws IOException {
        Map<String, String> headers = new HashMap<>(response.headers);
        if (response.length != null) {
            headers.put("Content-Length", String.valueOf(response.length));
        }
        headers.put("Access-Control-Allow-Origin", "*");
        headers.put("Connection", "close");

        StringBuilder headersBuilder = new StringBuilder();
        headersBuilder.append(response.status.getResponseLine()).append("\r\n");
        for (Map.Entry<String, String> header : headers.entrySet()) {
            headersBuilder.append(header.getKey()).append(": ").append(header.getValue()).append("\r\n");
        }
        headersBuilder.append("\r\n");

        outputStream.write(headersBuilder.toString().getBytes(StandardCharsets.ISO_8859_1));
        if (!headOnly && response.content != null) {
            AppUtils.copyTo(response.content, outputStream);
        }
        outputStream.flush();
    }

    //listeners

    private Runnable startListener = () -> {};

    private Runnable updateListener = () -> {};

    private Runnable stopListener = () -> {};

    public void setStartListener(Runnable startListener) {
        this.startListener = startListener;
    }

    public void setUpdateListener(Runnable updateListener) {
        this.updateListener = updateListener;
    }

    public void setStopListener(Runnable stopListener) {
        this.stopListener = stopListener;
    }

}
