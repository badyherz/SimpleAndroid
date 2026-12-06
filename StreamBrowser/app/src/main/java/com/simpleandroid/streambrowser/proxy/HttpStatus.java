package com.simpleandroid.streambrowser.proxy;

public enum HttpStatus {

    OK(200, "OK"),
    PARTIAL_CONTENT(206, "Partial Content"),
    BAD_REQUEST(400, "Bad Request"),
    FORBIDDEN(403, "Forbidden"),
    NOT_FOUND(404, "Not Found"),
    RANGE_NOT_SATISFIABLE(416, "Range Not Satisfiable"),
    INTERNAL_SERVER_ERROR(500, "Internal Server Error"),
    BAD_GATEWAY(502, "Bad Gateway");

    final int code;

    final String message;

    HttpStatus(int code, String message) {
        this.code = code;
        this.message = message;
    }

    public String getResponseLine() {
        return "HTTP/1.1 " + code + " " + message;
    }

    /** The status for a response code of the remote server (anything unexpected becomes 502). */
    public static HttpStatus fromRemoteCode(int code) {
        if (code == 200) return OK;
        if (code == 206) return PARTIAL_CONTENT;
        if (code == 416) return RANGE_NOT_SATISFIABLE;
        if (code == 404) return NOT_FOUND;
        return BAD_GATEWAY;
    }

}
