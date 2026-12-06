package com.simpleandroid.streambrowser.proxy;

import android.content.ContentResolver;
import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.net.Uri;
import android.util.Base64;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.Map;

import com.simpleandroid.streambrowser.utils.AppUtils;
import com.simpleandroid.streambrowser.utils.UrlUtils;

/**
 * Serves streams to the Chromecast with the headers (Referer, Cookie, ...) the website requires,
 * and serves local files. Every URL contains a random token that is created when the server object is created:
 * other devices on the network cannot use the proxy to read local files or to fetch arbitrary addresses.
 */
public class ProxyServer extends HttpServer {

    private final Context context;

    private final String ip;

    private final String token;

    public ProxyServer(Context context, int port) {
        super(port);
        this.context = context.getApplicationContext();
        this.ip = loadLocalIp();

        byte[] random = new byte[18];
        new SecureRandom().nextBytes(random);
        this.token = Base64.encodeToString(random, Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);
    }

    private String loadLocalIp() {
        String wifiIp = null;
        String otherIp = null;

        try {
            Enumeration<NetworkInterface> networkInterfaces = NetworkInterface.getNetworkInterfaces();
            while (networkInterfaces != null && networkInterfaces.hasMoreElements()) {
                NetworkInterface networkInterface = networkInterfaces.nextElement();
                if (!networkInterface.isUp() || networkInterface.isLoopback()) continue;

                String name = networkInterface.getName().toLowerCase();
                boolean mobileOrVpn = name.startsWith("rmnet") || name.startsWith("ccmni") || name.startsWith("tun")
                        || name.startsWith("ppp") || name.startsWith("v4-") || name.startsWith("dummy");

                for (InetAddress address : Collections.list(networkInterface.getInetAddresses())) {
                    if (!(address instanceof Inet4Address) || !address.isSiteLocalAddress()) continue;
                    String hostAddress = address.getHostAddress();
                    AppUtils.log("local ip: " + hostAddress + " (" + name + ")");
                    boolean wifi = name.startsWith("wlan") || name.startsWith("eth") || name.startsWith("ap");
                    if (wifi && wifiIp == null) wifiIp = hostAddress;
                    else if (!mobileOrVpn && otherIp == null) otherIp = hostAddress;
                }
            }
        } catch (SocketException e) {
            AppUtils.log("NetworkInterface.getNetworkInterfaces", e);
        }

        if (wifiIp != null) return wifiIp;
        if (otherIp != null) return otherIp;
        AppUtils.log("no local ip found: using localhost address (casting won't work)");
        return "127.0.0.1";
    }

    public String getHttpAddress() {
        return "http://" + ip + ":" + getPort() + "/";
    }

    @Override
    public HttpResponse handleRequest(String path, Map<String, String> requestHeaders, int id) throws Exception {

        int queryStart = path.indexOf("?q=");
        if (queryStart < 0) {
            return new HttpResponse(HttpStatus.OK, "proxy server is running", new HashMap<>());
        }

        JSONObject query;
        try {
            String decoded = new String(Base64.decode(path.substring(queryStart + 3), Base64.URL_SAFE), StandardCharsets.UTF_8);
            query = new JSONObject(decoded);
        } catch (Exception e) {
            AppUtils.log(id + " query decode error: " + e);
            return new HttpResponse(HttpStatus.BAD_REQUEST, "bad query", new HashMap<>());
        }

        //constant time: the time the comparison takes must not tell how much of a guessed token was right
        byte[] expected = token.getBytes(StandardCharsets.UTF_8);
        byte[] given = query.optString("t").getBytes(StandardCharsets.UTF_8);
        if (!MessageDigest.isEqual(expected, given)) {
            return new HttpResponse(HttpStatus.FORBIDDEN, "forbidden", new HashMap<>());
        }

        String remoteUrl = query.getString("u");
        Map<String, String> remoteRequestHeaders = AppUtils.jsonToMap(query.optJSONObject("h"));
        String range = requestHeaders.get("range");

        if (remoteUrl.startsWith("content://")) {
            return serveLocalFile(Uri.parse(remoteUrl), range);
        }
        if (!UrlUtils.isWebUrl(remoteUrl)) {
            return new HttpResponse(HttpStatus.BAD_REQUEST, "unsupported address", new HashMap<>());
        }
        return serveRemote(remoteUrl, remoteRequestHeaders, range);
    }

    //remote

    private HttpResponse serveRemote(String remoteUrl, Map<String, String> headers, String range) throws Exception {
        Map<String, String> remoteHeaders = new HashMap<>(headers);
        if (range != null) remoteHeaders.put("Range", range);

        HttpURLConnection connection = UrlUtils.connectToUrl(remoteUrl, remoteHeaders);
        int code = connection.getResponseCode();
        if (code < 200 || code >= 300) {
            connection.disconnect();
            return new HttpResponse(HttpStatus.fromRemoteCode(code), "remote error " + code, new HashMap<>());
        }

        String fileName = UrlUtils.getFileNameFromUrl(remoteUrl).toLowerCase();
        Map<String, String> responseHeaders = new HashMap<>();

        if (fileName.endsWith(".m3u8")) {
            String playlist = convertHlsPlaylist(connection.getInputStream(), headers, remoteUrl);
            connection.disconnect();
            responseHeaders.put("Content-Type", "application/vnd.apple.mpegurl");
            return new HttpResponse(HttpStatus.OK, playlist, responseHeaders);
        }

        for (String name : new String[]{"Content-Type", "Content-Range", "Accept-Ranges"}) {
            String value = connection.getHeaderField(name);
            if (value != null) responseHeaders.put(name, value);
        }
        long length = connection.getContentLengthLong();
        return new HttpResponse(
                HttpStatus.fromRemoteCode(code),
                connection.getInputStream(),
                responseHeaders,
                length >= 0 ? length : null
        );
    }

    //local file

    private HttpResponse serveLocalFile(Uri uri, String rangeHeader) throws IOException {
        ContentResolver resolver = context.getContentResolver();
        AssetFileDescriptor descriptor = resolver.openAssetFileDescriptor(uri, "r");
        if (descriptor == null) {
            return new HttpResponse(HttpStatus.NOT_FOUND, "file not found", new HashMap<>());
        }

        Map<String, String> headers = new HashMap<>();
        String type = resolver.getType(uri);
        headers.put("Content-Type", type != null ? type : "video/mp4");
        headers.put("Accept-Ranges", "bytes");

        long total = descriptor.getLength();
        FileInputStream stream = descriptor.createInputStream();

        if (total < 0) { //unknown size: no range support
            return new HttpResponse(HttpStatus.OK, new FileSlice(descriptor, stream, Long.MAX_VALUE), headers, null);
        }

        long start = 0;
        long end = total - 1;
        boolean partial = false;
        if (rangeHeader != null && rangeHeader.startsWith("bytes=")) {
            String[] parts = rangeHeader.substring(6).split(",")[0].trim().split("-", -1);
            try {
                if (parts[0].isEmpty()) { //suffix range: the last n bytes
                    long suffix = Long.parseLong(parts[1]);
                    start = Math.max(0, total - suffix);
                } else {
                    start = Long.parseLong(parts[0]);
                    if (parts.length > 1 && !parts[1].isEmpty()) end = Math.min(end, Long.parseLong(parts[1]));
                }
                partial = true;
            } catch (NumberFormatException | ArrayIndexOutOfBoundsException e) {
                partial = false;
                start = 0;
                end = total - 1;
            }
        }

        if (start > end || start >= total) {
            descriptor.close();
            headers.put("Content-Range", "bytes */" + total);
            return new HttpResponse(HttpStatus.RANGE_NOT_SATISFIABLE, new ByteArrayInputStream(new byte[0]), headers, 0L);
        }

        long skipped = 0;
        while (skipped < start) {
            long n = stream.skip(start - skipped);
            if (n <= 0) break;
            skipped += n;
        }

        long length = end - start + 1;
        if (partial) headers.put("Content-Range", "bytes " + start + "-" + end + "/" + total);
        return new HttpResponse(partial ? HttpStatus.PARTIAL_CONTENT : HttpStatus.OK, new FileSlice(descriptor, stream, length), headers, length);
    }

    /** Reads at most {@code remaining} bytes and closes the file descriptor together with the stream. */
    private static class FileSlice extends InputStream {

        private final AssetFileDescriptor descriptor;

        private final FileInputStream stream;

        private long remaining;

        FileSlice(AssetFileDescriptor descriptor, FileInputStream stream, long remaining) {
            this.descriptor = descriptor;
            this.stream = stream;
            this.remaining = remaining;
        }

        @Override
        public int read() throws IOException {
            byte[] one = new byte[1];
            int read = read(one, 0, 1);
            return read < 0 ? -1 : (one[0] & 0xff);
        }

        @Override
        public int read(byte[] buffer, int offset, int length) throws IOException {
            if (remaining <= 0) return -1;
            int read = stream.read(buffer, offset, (int) Math.min(length, remaining));
            if (read > 0) remaining -= read;
            return read;
        }

        @Override
        public void close() throws IOException {
            try {
                stream.close();
            } finally {
                descriptor.close();
            }
        }
    }

    //convert

    public String convertToProxyUrl(String url, Map<String, String> headers) {
        return getHttpAddress() + proxyPath(url, headers);
    }

    private String proxyPath(String url, Map<String, String> headers) {
        String name = UrlUtils.getFileNameFromUrl(url);
        if (name.isEmpty() || url.startsWith("content://")) name = "stream";
        return android.net.Uri.encode(name) + getEncodedQuery(url, headers);
    }

    /** Rewrites all addresses in a playlist so they point to this proxy. */
    private String convertHlsPlaylist(InputStream inputStream, Map<String, String> requestHeaders, String playlistUrl) throws Exception {
        try (InputStreamReader inputStreamReader = new InputStreamReader(inputStream, StandardCharsets.UTF_8);
             BufferedReader bufferedReader = new BufferedReader(inputStreamReader)) {

            StringBuilder stringBuilder = new StringBuilder();

            String line = bufferedReader.readLine();
            if (line == null || !line.trim().startsWith("#EXTM3U")) {
                throw new Exception("hls playlist not valid");
            }
            stringBuilder.append(line).append("\r\n");

            while ((line = bufferedReader.readLine()) != null) {
                String trimmed = line.trim();
                if (trimmed.isEmpty()) {
                    stringBuilder.append("\r\n");
                } else if (trimmed.startsWith("#")) {
                    stringBuilder.append(rewriteTagUri(line, requestHeaders, playlistUrl)).append("\r\n");
                } else {
                    String remoteUrl = UrlUtils.resolve(playlistUrl, trimmed);
                    //only web addresses are proxied. A playlist of a website must not be able to make the proxy
                    //read local files (content://) of the phone and hand them to the TV
                    if (UrlUtils.isWebUrl(remoteUrl)) {
                        stringBuilder.append(proxyPath(remoteUrl, requestHeaders)).append("\r\n");
                    } else {
                        AppUtils.log("playlist entry with an address that is not a web address: skipped");
                        stringBuilder.append("\r\n");
                    }
                }
            }

            return stringBuilder.toString();
        }
    }

    /** Tags like #EXT-X-MEDIA or #EXT-X-KEY hold addresses in a URI="..." attribute. */
    private String rewriteTagUri(String line, Map<String, String> requestHeaders, String playlistUrl) {
        int start = line.indexOf("URI=\"");
        if (start < 0) return line;
        int valueStart = start + 5;
        int valueEnd = line.indexOf('"', valueStart);
        if (valueEnd < 0) return line;
        String uri = line.substring(valueStart, valueEnd);
        if (uri.isEmpty() || uri.startsWith("data:")) return line;
        String remoteUrl = UrlUtils.resolve(playlistUrl, uri);
        if (!UrlUtils.isWebUrl(remoteUrl)) return line; //not proxied, see convertHlsPlaylist
        String proxied = getHttpAddress() + proxyPath(remoteUrl, requestHeaders);
        return line.substring(0, valueStart) + proxied + line.substring(valueEnd);
    }

    //encode

    private String getEncodedQuery(String url, Map<String, String> headers) {
        try {
            JSONObject json = new JSONObject();
            json.put("u", url);
            json.put("h", AppUtils.mapToJson(headers));
            json.put("t", token);
            String encoded = Base64.encodeToString(json.toString().getBytes(StandardCharsets.UTF_8), Base64.URL_SAFE | Base64.NO_WRAP);
            return "?q=" + encoded;
        } catch (Exception e) {
            AppUtils.log("getEncodedQuery()", e);
            return "";
        }
    }

}
