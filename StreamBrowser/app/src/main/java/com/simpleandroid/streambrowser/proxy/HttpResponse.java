package com.simpleandroid.streambrowser.proxy;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

public class HttpResponse {

    final HttpStatus status;

    /** The body, null for responses without one. */
    final InputStream content;

    final Map<String, String> headers;

    /** Length of the body in bytes, null if unknown (the connection is closed to end the body then). */
    final Long length;

    public HttpResponse(HttpStatus status, InputStream content, Map<String, String> headers, Long length) {
        this.status = status;
        this.content = content;
        this.headers = headers != null ? headers : new HashMap<>();
        this.length = length;
    }

    public HttpResponse(HttpStatus status, byte[] content, Map<String, String> headers) {
        this(status, new ByteArrayInputStream(content), headers, (long) content.length);
    }

    public HttpResponse(HttpStatus status, String content, Map<String, String> headers) {
        this(status, content.getBytes(StandardCharsets.UTF_8), headers);
    }

}
